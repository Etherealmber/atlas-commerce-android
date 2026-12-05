package ma.etherealmber.atlascommerce.ui.screens.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ma.etherealmber.atlascommerce.core.net.ApiResult
import ma.etherealmber.atlascommerce.core.net.safeDiagnosticApiErrorCode
import ma.etherealmber.atlascommerce.core.net.ServerUrl
import ma.etherealmber.atlascommerce.data.model.DemoConfigDto
import ma.etherealmber.atlascommerce.data.repo.AuthRepository
import ma.etherealmber.atlascommerce.core.persist.AtlasPreferences
import ma.etherealmber.atlascommerce.core.diagnostics.AtlasLogBuffer
import ma.etherealmber.atlascommerce.core.persist.SavedAccountEntry
import ma.etherealmber.atlascommerce.core.security.DeviceUnlockAuthenticator
import ma.etherealmber.atlascommerce.core.security.DeviceUnlockSetupPrompt
import ma.etherealmber.atlascommerce.core.server.ServerConfig
import ma.etherealmber.atlascommerce.core.session.LoginOutcome
import ma.etherealmber.atlascommerce.core.session.SessionState
import ma.etherealmber.atlascommerce.core.session.SessionManager
import javax.inject.Inject

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val sessionManager: SessionManager,
    private val authRepository: AuthRepository,
    private val serverConfig: ServerConfig,
    private val preferences: AtlasPreferences,
    private val deviceUnlockSetupPrompt: DeviceUnlockSetupPrompt,
) : ViewModel() {

    enum class Step { CREDENTIALS, OTP }

    data class UiState(
        val username: String = "",
        val password: String = "",
        val otp: String = "",
        val rememberAccount: Boolean = true,
        val step: Step = Step.CREDENTIALS,
        val loading: Boolean = false,
        val error: String? = null,
        val info: String? = null,
        val demoConfig: DemoConfigDto? = null,
        val demoConfigChecked: Boolean = false,
        val demoConfigRequestFailed: Boolean = false,
    ) {
        val canSubmit: Boolean
            get() = !loading && username.isNotBlank() && when (step) {
                Step.CREDENTIALS -> password.isNotBlank()
                Step.OTP -> isValidOneTimeCode(otp)
            }
    }

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()
    private var authenticationJob: Job? = null
    private var observedServerUrl = ServerUrl.normalize(serverConfig.selection.value?.baseUrl)

    val server = serverConfig.selection

    /** Saved accounts strictly scoped ONLY to the currently selected server URL. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val savedAccounts: StateFlow<List<SavedAccountEntry>> = serverConfig.selection
        .flatMapLatest { sel -> preferences.savedAccountsForServer(sel?.baseUrl) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch {
            // The server selection is restored asynchronously. Do not fetch demo config from
            // ApiProvider's temporary localhost fallback, and reload it whenever the server changes.
            serverConfig.loaded.first { it }
            serverConfig.selection.collectLatest { selection ->
                val selectedUrl = ServerUrl.normalize(selection?.baseUrl)
                _state.update {
                    it.copy(demoConfig = null, demoConfigChecked = false, demoConfigRequestFailed = false)
                }
                if (selectedUrl == null) return@collectLatest

                when (val result = authRepository.demoConfig()) {
                    is ApiResult.Success -> {
                        if (ServerUrl.normalize(serverConfig.selection.value?.baseUrl) == selectedUrl) {
                            _state.update {
                                it.copy(
                                    demoConfig = result.data.takeIf { config -> config.enabled },
                                    demoConfigChecked = true,
                                    demoConfigRequestFailed = false,
                                )
                            }
                        }
                    }
                    is ApiResult.Failure -> {
                        if (ServerUrl.normalize(serverConfig.selection.value?.baseUrl) == selectedUrl) {
                            _state.update { it.copy(demoConfigChecked = true, demoConfigRequestFailed = true) }
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            sessionManager.state.collect { session ->
                if (session is SessionState.SignedOut) {
                    sessionManager.consumePendingLoginMessage()?.let { message ->
                        _state.update { it.copy(step = Step.CREDENTIALS, loading = false, error = message, info = null) }
                    }
                }
            }
        }
        viewModelScope.launch {
            serverConfig.selection.collect { selection ->
                val nextServerUrl = ServerUrl.normalize(selection?.baseUrl)
                val serverChanged = observedServerUrl != nextServerUrl
                observedServerUrl = nextServerUrl
                if (serverChanged) {
                    authenticationJob?.cancel()
                    authenticationJob = null
                    _state.update { it.afterServerSwitch() }
                }
            }
        }
        viewModelScope.launch {
            sessionManager.state.collect { session ->
                if (session is SessionState.Active) _state.update { it.afterAuthentication() }
            }
        }
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    fun onUsernameChange(value: String) {
        _state.update { it.copy(username = value, error = null) }
    }

    fun onPasswordChange(value: String) {
        _state.update { it.copy(password = value, error = null) }
    }

    fun fillDemoCredentials() {
        val config = _state.value.demoConfig?.takeIf { it.enabled } ?: return
        _state.update {
            it.copy(
                username = config.username,
                password = config.password,
                error = null,
                info = null,
            )
        }
    }

    fun onOtpChange(value: String) {
        val previous = _state.value
        val digits = value.filter { it.isDigit() }.take(6)
        _state.update { it.copy(otp = digits, error = null) }
        if (previous.step == Step.OTP && !previous.loading && digits != previous.otp && isValidOneTimeCode(digits)) {
            verifyOtp()
        }
    }

    fun signInWithSavedAccount(entry: SavedAccountEntry, authenticatedToken: String) {
        if (_state.value.loading || !entry.canUseDeviceUnlock || authenticatedToken.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            when (val res = sessionManager.switchToSavedAccount(entry, authenticatedToken)) {
                is ApiResult.Success -> {
                    _state.update { it.copy(loading = false, error = null) }

                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        loading = false,
                        username = entry.username,
                        error = safeAuthFailure(
                            res.code,
                            res.httpStatus,
                            isOtp = false,
                            retryAfterSeconds = res.retryAfterSeconds,
                        ),
                    )
                }
            }
        }
    }

    fun forgetSavedAccount(entry: SavedAccountEntry) {
        viewModelScope.launch {
            sessionManager.forgetSavedAccount(entry.serverUrl, entry.username)
        }
    }

    private fun offerDeviceUnlockIfNeeded() {
        if (!DeviceUnlockAuthenticator.isPlatformSupported()) return
        viewModelScope.launch {
            val user = (sessionManager.state.value as? SessionState.Active)?.user ?: return@launch
            val saved = preferences.savedAccountsForServer(user.serverUrl).first()
                .firstOrNull { it.username.equals(user.username, ignoreCase = true) }
            if (saved != null && !saved.deviceUnlockChoiceMade) {
                deviceUnlockSetupPrompt.request(user.serverUrl, user.username)
            }
        }
    }

    private fun safeAuthFailure(
        code: String,
        httpStatus: Int?,
        isOtp: Boolean,
        retryAfterSeconds: Long? = null,
        serverMessage: String? = null,
    ): String {
        AtlasLogBuffer.log("AUTH", "Authentication rejected: code=${safeDiagnosticApiErrorCode(code) ?: "missing"}; http=${httpStatus ?: "none"}", "WARN")
        if (code.startsWith("DEMO_")) {
            serverMessage?.takeIf(String::isNotBlank)?.let { return it }
            return when (code) {
                "DEMO_QUOTA" -> "Trop d’essais de démo depuis ce réseau aujourd’hui. Réessayez demain."
                "DEMO_EXPIRED" -> "Vos 20 minutes de démo sont terminées : la base fictive a été réinitialisée. Nouvel essai possible dans 24 h."
                "DEMO_UNAVAILABLE" -> "Le mode démo est momentanément indisponible. Réessayez plus tard."
                "DEMO_DISABLED" -> "Indisponible en mode démo : les sauvegardes et restaurations ne concernent que votre vraie base."
                else -> authFailureMessage(code, httpStatus, isOtp, retryAfterSeconds)
            }
        }
        return authFailureMessage(code, httpStatus, isOtp, retryAfterSeconds)
    }

    fun submit() {
        when (_state.value.step) {
            Step.CREDENTIALS -> signIn()
            Step.OTP -> verifyOtp()
        }
    }

    fun resendCode() {
        if (_state.value.loading) return
        _state.update { it.copy(otp = "", error = null, info = null) }
        signIn(isResend = true)
    }

    fun backToCredentials() {
        _state.update {
            it.copy(step = Step.CREDENTIALS, otp = "", error = null, info = null)
        }
    }

    private fun signIn(isResend: Boolean = false) {
        val current = _state.value
        if (current.loading) return
        if (!isResend && (current.username.isBlank() || current.password.isBlank())) {
            _state.update { it.copy(error = "Saisissez votre identifiant et votre mot de passe.") }
            return
        }
        if (!_state.compareAndSet(current, current.copy(loading = true, error = null))) return
        authenticationJob = viewModelScope.launch {
            when (
                val result = sessionManager.signIn(
                    username = current.username,
                    password = current.password,
                    rememberAccount = current.rememberAccount,
                    client = if (
                        current.username.trim().equals(current.demoConfig?.username.orEmpty().trim(), ignoreCase = true) &&
                        current.password == current.demoConfig?.password
                    ) "native" else "android",
                )
            ) {
                is ApiResult.Failure -> {
                    AtlasLogBuffer.log("AUTH", "Sign-in rejected: code=${safeDiagnosticApiErrorCode(result.code) ?: "missing"}; http=${result.httpStatus ?: "none"}", "WARN")
                    _state.update {
                        it.copy(
                            loading = false,
                            error = safeAuthFailure(
                                result.code,
                                result.httpStatus,
                                isOtp = false,
                                retryAfterSeconds = result.retryAfterSeconds,
                                serverMessage = result.message,
                            ),
                        )
                    }
                }

                is ApiResult.Success -> when (val outcome = result.data) {
                    is LoginOutcome.SignedIn -> {
                        _state.update { it.afterAuthentication() }
                        if (current.rememberAccount && !outcome.isDemo) offerDeviceUnlockIfNeeded()
                    }
                    is LoginOutcome.OtpRequired -> _state.update {
                        it.copy(
                            loading = false,
                            step = Step.OTP,
                            otp = "",
                            info = outcome.message,
                            error = null,
                        )
                    }
                }
            }
        }
    }

    private fun verifyOtp() {
        val current = _state.value
        if (current.loading) return
        if (!isValidOneTimeCode(current.otp)) {
            _state.update { it.copy(error = "Saisissez les 6 chiffres du code reçu par e-mail.") }
            return
        }
        if (!_state.compareAndSet(current, current.copy(loading = true, error = null))) return
        authenticationJob = viewModelScope.launch {
            when (
                val result = sessionManager.verifyOtp(
                    username = current.username,
                    password = current.password,
                    otp = current.otp,
                    rememberAccount = current.rememberAccount,
                )
            ) {
                is ApiResult.Failure -> {
                    AtlasLogBuffer.log("AUTH", "OTP verification rejected: code=${safeDiagnosticApiErrorCode(result.code) ?: "missing"}; http=${result.httpStatus ?: "none"}", "WARN")
                    _state.update {
                        it.copy(
                            loading = false,
                            error = safeAuthFailure(
                                result.code,
                                result.httpStatus,
                                isOtp = true,
                                retryAfterSeconds = result.retryAfterSeconds,
                            ),
                        )
                    }
                }

                is ApiResult.Success -> when (val outcome = result.data) {
                    is LoginOutcome.SignedIn -> {
                        _state.update { it.afterAuthentication() }
                        if (current.rememberAccount) offerDeviceUnlockIfNeeded()
                    }
                    is LoginOutcome.OtpRequired -> _state.update {
                        it.copy(loading = false, info = outcome.message)
                    }
                }
            }
        }
    }
}

internal fun isValidOneTimeCode(code: String): Boolean =
    code.length == 6 && code.all(Char::isDigit)

/** Clear the one-time verification flow whenever a session becomes active. */
internal fun LoginViewModel.UiState.afterAuthentication(): LoginViewModel.UiState = copy(
    step = LoginViewModel.Step.CREDENTIALS, password = "", otp = "", loading = false,
    error = null, info = null,
)

/** Drop password and OTP whenever the selected server origin changes. */
internal fun LoginViewModel.UiState.afterServerSwitch(): LoginViewModel.UiState = copy(
    step = LoginViewModel.Step.CREDENTIALS,
    password = "",
    otp = "",
    loading = false,
    error = null,
    info = null,
    demoConfig = null,
    demoConfigChecked = false,
    demoConfigRequestFailed = false,
)

internal const val AUTH_NETWORK_ERROR =
    "La requête de connexion n'a pas abouti au serveur configuré. Réessayez; si le problème persiste, testez son adresse et vérifiez le réseau de l'appareil."

internal fun authFailureMessage(
    code: String,
    httpStatus: Int?,
    isOtp: Boolean,
    retryAfterSeconds: Long? = null,
): String = when {
    code == "RATE_LIMITED" || httpStatus == 429 -> retryAfterSeconds
        ?.takeIf { it > 0 }
        ?.let { seconds -> "Trop de tentatives de connexion. Réessayez dans $seconds s." }
        ?: "Trop de tentatives de connexion. Réessayez plus tard."
    code == "AUTH_LIMIT_UNAVAILABLE" ->
        "Le contrôle de connexion est temporairement indisponible. Réessayez plus tard."
    code == ma.etherealmber.atlascommerce.core.net.ApiRunner.CODE_NETWORK -> AUTH_NETWORK_ERROR
    code == ma.etherealmber.atlascommerce.core.net.ApiRunner.CODE_TLS ->
        "Impossible de vérifier le certificat HTTPS du serveur. Vérifiez sa configuration HTTPS puis réessayez."
    code == "SAVED_SERVER_CONFIG" ->
        "Le serveur enregistré ne peut pas être utilisé dans cette version. Vérifiez son adresse HTTPS puis réessayez."
    code == "APP_UPDATE_REQUIRED" -> "Une mise à jour est nécessaire pour continuer."
    code == "PASSWORD_REHASH_REQUIRED" -> "Un administrateur doit réinitialiser votre mot de passe."
    code == "SAVED_SESSION_EXPIRED" -> "Session expirée — reconnectez-vous avec votre mot de passe."
    isOtp && (httpStatus == 401 || code == "BAD_OTP" || code == "OTP_EXPIRED") ->
        "Code invalide ou expiré. Vérifiez-le ou demandez-en un nouveau."
    !isOtp && (httpStatus == 401 || code == "BAD_PASSWORD") ->
        "Identifiant ou mot de passe incorrect. Vérifiez votre saisie."
    isOtp -> "Vérification impossible. Vérifiez le code et réessayez."
    else -> "Connexion impossible. Vérifiez vos informations et réessayez."
}

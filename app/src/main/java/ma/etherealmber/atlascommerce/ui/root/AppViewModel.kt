package ma.etherealmber.atlascommerce.ui.root

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.os.StatFs
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ma.etherealmber.atlascommerce.core.AppLanguage
import ma.etherealmber.atlascommerce.core.DensityMode
import ma.etherealmber.atlascommerce.core.ThemeMode
import ma.etherealmber.atlascommerce.core.diagnostics.AtlasLogBuffer
import ma.etherealmber.atlascommerce.core.diagnostics.CrashReportConsent
import ma.etherealmber.atlascommerce.core.net.ApiProvider
import ma.etherealmber.atlascommerce.core.net.ApiResult
import ma.etherealmber.atlascommerce.core.net.safeDiagnosticApiErrorCode
import ma.etherealmber.atlascommerce.core.net.ProbeReport
import ma.etherealmber.atlascommerce.core.net.ServerProbe
import ma.etherealmber.atlascommerce.core.net.SessionEvents
import ma.etherealmber.atlascommerce.core.net.VerifyLink
import ma.etherealmber.atlascommerce.core.persist.AtlasPreferences
import ma.etherealmber.atlascommerce.core.persist.SavedAccountEntry
import ma.etherealmber.atlascommerce.core.persist.SavedServerEntry
import ma.etherealmber.atlascommerce.core.security.DeviceIdentity
import ma.etherealmber.atlascommerce.core.security.DeviceIdentityUnavailableException
import ma.etherealmber.atlascommerce.core.security.DeviceUnlockAuthenticator
import ma.etherealmber.atlascommerce.core.security.DeviceUnlockSetupPrompt
import ma.etherealmber.atlascommerce.core.server.ServerConfig
import ma.etherealmber.atlascommerce.core.server.ServerSelection
import ma.etherealmber.atlascommerce.core.sync.MobilePreferenceSyncState
import ma.etherealmber.atlascommerce.core.sync.MobilePreferencesSyncRepository
import ma.etherealmber.atlascommerce.core.sync.encodeMobilePreferenceBackup
import ma.etherealmber.atlascommerce.core.sync.decodeMobilePreferenceBackup
import ma.etherealmber.atlascommerce.core.sync.mergeMobilePreferenceBackup
import ma.etherealmber.atlascommerce.core.session.SessionManager
import ma.etherealmber.atlascommerce.core.session.SessionState
import ma.etherealmber.atlascommerce.core.update.AppUpdateManager
import ma.etherealmber.atlascommerce.core.update.UpdateInfo
import ma.etherealmber.atlascommerce.core.update.MirrorPingResult
import ma.etherealmber.atlascommerce.core.update.ReleaseChangelogEntry
import ma.etherealmber.atlascommerce.core.update.UpdateDownloadSource
import ma.etherealmber.atlascommerce.core.update.UpdateState
import ma.etherealmber.atlascommerce.data.OfflineCache
import ma.etherealmber.atlascommerce.data.model.AgentPolicyDto
import ma.etherealmber.atlascommerce.data.model.TrustedDeviceDto
import ma.etherealmber.atlascommerce.data.model.UserReportRequest
import ma.etherealmber.atlascommerce.data.model.UserReportReceiptDto
import ma.etherealmber.atlascommerce.data.repo.AuthRepository
import ma.etherealmber.atlascommerce.data.repo.CommerceRepository
import ma.etherealmber.atlascommerce.ui.components.AvatarBitmapCache
import javax.inject.Inject

/** Byte-level inventory of app-private storage and device space relevant to normal operation. */
data class LocalStorageSummary(
    val totalAppBytes: Long = 0L,
    val cacheBytes: Long = 0L,
    val offlineCatalogBytes: Long = 0L,
    val financeReportBytes: Long = 0L,
    val financeReportCount: Int = 0,
    val diagnosticsBytes: Long = 0L,
    val updateDownloadBytes: Long = 0L,
    val deviceFreeBytes: Long? = null,
    val deviceTotalBytes: Long? = null,
    val recommendedFreeBytes: Long = 69L * 1024L * 1024L,
)

/** Round up (never down) to the next 50 MiB boundary for a readable storage recommendation. */
internal fun roundUpTo50MiB(bytes: Long): Long {
    if (bytes <= 0L) return 0L
    val step = 50L * 1024L * 1024L
    return ((bytes - 1L) / step + 1L) * step
}

private fun File.directorySizeBytes(): Long =
    runCatching { walkTopDown().filter { it.isFile }.sumOf { it.length() } }.getOrDefault(0L)

data class DeviceIdentityDiagnostics(val shortId: String, val fingerprint: String)

data class MobilePreferenceImportPreview(
    val changedKeys: List<String>,
    val mergedSettings: Map<String, Any?>,
)

/**
 * Root view model: appearance, motion & isolated per-user preferences, server choice,
 * saved accounts/servers, live AI quota policy, profile photo & details, connected devices,
 * offline cache, self-updates and notices.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AppViewModel @Inject constructor(
    @ApplicationContext private val applicationContext: Context,
    private val preferences: AtlasPreferences,
    private val serverConfig: ServerConfig,
    private val sessionManager: SessionManager,
    private val authRepository: AuthRepository,
    private val commerceRepository: CommerceRepository,
    private val sessionEvents: SessionEvents,
    private val apiProvider: ApiProvider,
    private val mobilePreferencesSyncRepository: MobilePreferencesSyncRepository,
    private val serverProbe: ServerProbe,
    private val updateManager: AppUpdateManager,
    private val offlineCache: OfflineCache,
    private val deviceIdentity: DeviceIdentity,
    private val deviceUnlockSetupPrompt: DeviceUnlockSetupPrompt,
) : ViewModel() {

    private var lastForegroundRefreshMs = 0L
    private val foregroundRefreshMinimumIntervalMs = 45_000L

    private val _automaticCrashReportsEnabled = MutableStateFlow(false)
    val automaticCrashReportsEnabled: StateFlow<Boolean> = _automaticCrashReportsEnabled.asStateFlow()

    private val _automaticCrashReportsAvailable = MutableStateFlow(false)
    val automaticCrashReportsAvailable: StateFlow<Boolean> = _automaticCrashReportsAvailable.asStateFlow()
    private val _crashReportsAvailabilityChecked = MutableStateFlow(false)
    val crashReportsAvailabilityChecked: StateFlow<Boolean> = _crashReportsAvailabilityChecked.asStateFlow()
    val mobilePreferenceSyncState: StateFlow<MobilePreferenceSyncState> = mobilePreferencesSyncRepository.state
    val mobilePreferenceLastSuccessfulSyncAt: StateFlow<String?> = mobilePreferencesSyncRepository.lastSuccessfulSyncAt
    private val _mobilePreferenceFrequency = MutableStateFlow("daily")
    val mobilePreferenceFrequency: StateFlow<String> = _mobilePreferenceFrequency.asStateFlow()

    init {
        viewModelScope.launch {
            sessionEvents.expired.collect { event ->
                // An in-flight response from a previous account must not sign out the newly
                // selected account after the token has changed.
                if (event.authorizationHeader == "Bearer ${sessionManager.authToken.orEmpty()}") {
                    val wasActive = sessionManager.state.value is SessionState.Active
                    sessionManager.signOut(if (wasActive) event.message else null)
                }
            }
        }
        viewModelScope.launch {
            // Resolve Firebase components on the main thread after FirebaseInitProvider has
            // created the default app. Looking them up from the background startup coroutine
            // can race Firebase's UI-executor component discovery and report a false NPE.
            val available = CrashReportConsent.isConfigured(applicationContext)
            CrashReportConsent.applyStoredConsent(applicationContext)
            _automaticCrashReportsEnabled.value = available && CrashReportConsent.isEnabled(applicationContext)
            _automaticCrashReportsAvailable.value = available
            _crashReportsAvailabilityChecked.value = true
        }
    }

    /** Safe, optional identity for diagnostics; unavailable Keystore state must not crash UI. */
    fun deviceIdentityDiagnostics(): DeviceIdentityDiagnostics? = try {
        val fingerprint = deviceIdentity.fingerprint
        DeviceIdentityDiagnostics(shortId = fingerprint.take(8), fingerprint = fingerprint)
    } catch (_: DeviceIdentityUnavailableException) {
        null
    }

    val themeMode: StateFlow<ThemeMode> = preferences.themeMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    val densityMode: StateFlow<DensityMode> = preferences.densityMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, DensityMode.COMPACT)

    val appLanguage: StateFlow<AppLanguage> = (applicationContext as ma.etherealmber.atlascommerce.AtlasApp).activeLanguage
    val appLanguageFollowsSystem: StateFlow<Boolean> = preferences.appLanguageFollowsSystem
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val appLanguageFollowsSystemLoaded: StateFlow<Boolean> = preferences.appLanguageFollowsSystem
        .map { true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    private val _languageRestartNotice = MutableStateFlow<AppLanguage?>(null)
    val languageRestartNotice = _languageRestartNotice.asStateFlow()
    private val _languageSaveFailed = MutableStateFlow(false)
    val languageSaveFailed = _languageSaveFailed.asStateFlow()
    fun dismissLanguageSaveFailed() { _languageSaveFailed.value = false }
    fun dismissLanguageRestartNotice() { _languageRestartNotice.value = null }

    fun applySavedLanguageAndRestart(restartActivity: () -> Unit) {
        val pendingLanguage = _languageRestartNotice.value ?: return
        viewModelScope.launch {
            val savedLanguage = preferences.appLanguage.first()
            if (savedLanguage != pendingLanguage) {
                _languageSaveFailed.value = true
                return@launch
            }
            (applicationContext as ma.etherealmber.atlascommerce.AtlasApp).activateSavedLanguage(savedLanguage)
            _languageRestartNotice.value = null
            restartActivity()
        }
    }

    val appearanceLoaded: StateFlow<Boolean> = kotlinx.coroutines.flow.combine(
        preferences.appearanceLoaded, (applicationContext as ma.etherealmber.atlascommerce.AtlasApp).languageLoaded,
    ) { ready, languageReady -> ready && languageReady }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val animationsEnabled: StateFlow<Boolean> = preferences.animationsEnabled
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val developerModeEnabled: StateFlow<Boolean> = preferences.developerModeEnabled
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val autoOpenCamera: StateFlow<Boolean> = preferences.autoOpenCamera
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val shakeToReportEnabled: StateFlow<Boolean> = preferences.shakeToReportEnabled
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val scanHapticEnabled: StateFlow<Boolean> = preferences.scanHapticEnabled
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val scanSoundEnabled: StateFlow<Boolean> = preferences.scanSoundEnabled
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val autoAddCartOnScan: StateFlow<Boolean> = preferences.autoAddCartOnScan
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val defaultStartTab: StateFlow<String> = preferences.defaultStartTab
        .stateIn(viewModelScope, SharingStarted.Eagerly, "HOME")

    val defaultClientName: StateFlow<String> = preferences.defaultClientName
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val confirmBeforeSale: StateFlow<Boolean> = preferences.confirmBeforeSale
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val autoCheckUpdates: StateFlow<Boolean> = preferences.autoCheckUpdates
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    init {
        checkUpdatesOnceServerReady()
        viewModelScope.launch {
            sessionManager.state.collect { state ->
                if (state is SessionState.Active) {
                    _mobilePreferenceFrequency.value = preferences.mobilePreferenceFrequency()
                }
            }
        }
        viewModelScope.launch {
            val atlasApp = applicationContext as ma.etherealmber.atlascommerce.AtlasApp
            atlasApp.languageLoaded.first { it }
            preferences.appLanguage.collect { savedLanguage ->
                _languageRestartNotice.value = savedLanguage.takeIf { it != atlasApp.activeLanguage.value }
            }
        }
        viewModelScope.launch {
            mobilePreferencesSyncRepository.state.collect { syncState ->
                if (syncState is MobilePreferenceSyncState.Synced &&
                    !preferences.mobilePreferenceFrequencyDirty()
                ) {
                    _mobilePreferenceFrequency.value = preferences.mobilePreferenceFrequency()
                }
            }
        }
    }

    val parallelUpdateDownload: StateFlow<Boolean> = preferences.parallelUpdateDownload
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val followLatestRelease: StateFlow<Boolean> = preferences.followLatestRelease
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val roleNotificationsEnabled: StateFlow<Boolean> = preferences.roleNotificationsEnabled
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val onboardingDone: StateFlow<Boolean> = preferences.onboardingDone
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val mobileWelcomeCompleted: StateFlow<Boolean> = preferences.mobileWelcomeCompleted
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val mobileWelcomeStep: StateFlow<Int> = preferences.mobileWelcomeStep
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val mobileOnboardingPending: StateFlow<Boolean> = preferences.mobileOnboardingPending
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val mobileOnboardingState: StateFlow<ma.etherealmber.atlascommerce.core.persist.MobileOnboardingProgress> =
        preferences.mobileOnboardingState.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            ma.etherealmber.atlascommerce.core.persist.MobileOnboardingProgress(),
        )

    val server: StateFlow<ServerSelection?> = serverConfig.selection
    val serverLoaded: StateFlow<Boolean> = serverConfig.loaded
    val session: StateFlow<SessionState> = sessionManager.state
    val notices: SharedFlow<String> = sessionManager.notices

    fun retrySavedSessionRestore() = sessionManager.retrySavedSessionRestore()

    fun continueToSignInAfterRestoreFailure() = sessionManager.continueToSignInAfterRestoreFailure()
    val updateState: StateFlow<UpdateState> = updateManager.state
    val mirrorPing: StateFlow<MirrorPingResult> = updateManager.mirrorPing
    val releaseChangelog: StateFlow<List<ReleaseChangelogEntry>> = updateManager.changelog
    val releaseChangelogLoading: StateFlow<Boolean> = updateManager.changelogLoading
    val githubLimitNotice = updateManager.githubLimitNotice
    val updateDownloadSource: StateFlow<UpdateDownloadSource> = preferences.updateDownloadSource
        .map { UpdateDownloadSource.fromKey(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UpdateDownloadSource.AUTO)

    val savedServers: StateFlow<List<SavedServerEntry>> = serverConfig.savedServers
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val savedAccounts: StateFlow<List<SavedAccountEntry>> = serverConfig.selection
        .flatMapLatest { sel -> preferences.savedAccountsForServer(sel?.baseUrl) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val allSavedAccounts: StateFlow<List<SavedAccountEntry>> = preferences.savedAccounts
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val deviceUnlockSetupRequests = deviceUnlockSetupPrompt.events

    /** Open the existing secure opt-in prompt without navigating away from the current screen. */
    fun requestDeviceUnlockSetupForCurrentAccount() {
        val user = (sessionManager.state.value as? SessionState.Active)?.user ?: return
        deviceUnlockSetupPrompt.request(user.serverUrl, user.username)
    }

    fun setSavedAccountDeviceUnlock(
        serverUrl: String,
        username: String,
        enabled: Boolean,
        protectedTokenCipher: String? = null,
    ) {
        viewModelScope.launch {
            preferences.setSavedAccountDeviceUnlock(serverUrl, username, enabled, protectedTokenCipher)
        }
    }

    private val _agentPolicy = MutableStateFlow<AgentPolicyDto?>(null)
    val agentPolicy: StateFlow<AgentPolicyDto?> = _agentPolicy.asStateFlow()
    private var agentPolicyLoadGeneration = 0L

    private val _devices = MutableStateFlow<List<TrustedDeviceDto>>(emptyList())
    val devices: StateFlow<List<TrustedDeviceDto>> = _devices.asStateFlow()
    private var devicesLoadGeneration = 0L

    private val _devicesLoading = MutableStateFlow(false)
    val devicesLoading: StateFlow<Boolean> = _devicesLoading.asStateFlow()

    private val _uploadingAvatar = MutableStateFlow(false)
    val uploadingAvatar: StateFlow<Boolean> = _uploadingAvatar.asStateFlow()

    private val _savingProfile = MutableStateFlow(false)
    val savingProfile: StateFlow<Boolean> = _savingProfile.asStateFlow()

    private val _cachedProductCount = MutableStateFlow(0)
    val cachedProductCount: StateFlow<Int> = _cachedProductCount.asStateFlow()

    private val _localStorageSummary = MutableStateFlow(LocalStorageSummary())
    val localStorageSummary: StateFlow<LocalStorageSummary> = _localStorageSummary.asStateFlow()

    private val _developerProbeReport = MutableStateFlow<ProbeReport?>(null)
    val developerProbeReport: StateFlow<ProbeReport?> = _developerProbeReport.asStateFlow()
    private val _developerProbeLoading = MutableStateFlow(false)
    val developerProbeLoading: StateFlow<Boolean> = _developerProbeLoading.asStateFlow()
    private var developerProbeGeneration = 0L

    fun runDeveloperApiProbe() {
        if (_developerProbeLoading.value) return
        val generation = ++developerProbeGeneration
        val target = serverConfig.normalizedSelection()
        if (target == null) {
            _developerProbeReport.value = ProbeReport(
                ok = false,
                baseUrl = "",
                message = "Aucune adresse de serveur n'est configurée.",
            )
            return
        }
        _developerProbeReport.value = null
        viewModelScope.launch {
            if (generation != developerProbeGeneration || serverConfig.normalizedSelection() != target) return@launch
            _developerProbeLoading.value = true
            try {
                val report = serverProbe.probe(target)
                if (generation == developerProbeGeneration && serverConfig.normalizedSelection() == target) {
                    _developerProbeReport.value = report
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (generation == developerProbeGeneration && serverConfig.normalizedSelection() == target) {
                    _developerProbeReport.value = ProbeReport(
                        ok = false,
                        baseUrl = target,
                        message = "Vérification impossible — vérifiez votre saisie.",
                    )
                }
            } finally {
                if (generation == developerProbeGeneration) _developerProbeLoading.value = false
            }
        }
    }

    fun clearDeveloperApiProbe() {
        developerProbeGeneration += 1
        _developerProbeReport.value = null
        _developerProbeLoading.value = false
    }

    fun refreshLocalStorageSummary() {
        viewModelScope.launch {
            _localStorageSummary.value = withContext(Dispatchers.IO) {
                val cache = applicationContext.cacheDir
                val files = applicationContext.filesDir
                val finance = File(cache, "finance")
                val diagnostics = File(cache, "diagnostics")
                val persistentDiagnostics = File(files, "diagnostics")
                val updates = File(cache, "updates")
                val updateBytes = updates.directorySizeBytes()
                val deviceStats = StatFs(applicationContext.dataDir.absolutePath)
                val mib = 1024L * 1024L
                LocalStorageSummary(
                    totalAppBytes = applicationContext.dataDir.directorySizeBytes(),
                    cacheBytes = cache.directorySizeBytes(),
                    offlineCatalogBytes = File(files, "atlas-cache").directorySizeBytes(),
                    financeReportBytes = finance.walkTopDown()
                        .filter { it.isFile && it.extension.equals("pdf", ignoreCase = true) }
                        .sumOf { it.length() },
                    financeReportCount = finance.walkTopDown().count { it.isFile && it.extension.equals("pdf", ignoreCase = true) },
                    diagnosticsBytes = diagnostics.directorySizeBytes() + persistentDiagnostics.directorySizeBytes(),
                    updateDownloadBytes = updateBytes,
                    deviceFreeBytes = deviceStats.availableBytes,
                    deviceTotalBytes = deviceStats.totalBytes,
                    // Keep a 69 MiB working reserve, expanding it for an in-progress update's
                    // staged download and install overhead. The UI rounds this recommendation up.
                    recommendedFreeBytes = maxOf(69L * mib, updateBytes * 2L + 32L * mib),
                )
            }
        }
    }

    private fun observeActiveSessionDevices() {
        viewModelScope.launch {
            sessionManager.state
                .map { st -> (st as? SessionState.Active)?.user?.scopeIdentity }
                .distinctUntilChanged()
                .collect { identity ->
                    devicesLoadGeneration += 1
                    _devices.value = emptyList()
                    _devicesLoading.value = false
                    agentPolicyLoadGeneration += 1
                    _agentPolicy.value = null
                    _cachedProductCount.value = 0
                    if (identity != null) {
                        loadDevices()
                        refreshAgentPolicy()
                        refreshCachedProductCount()
                    }
                }
        }
    }

    private fun checkUpdatesOnceServerReady() {
        viewModelScope.launch {
            serverConfig.loaded.filter { it }.first()
            updateManager.checkForUpdate(
                manual = false,
                mandatoryOnly = !autoCheckUpdates.value,
            )
        }
    }

    fun checkForUpdate(manual: Boolean = true) {
        updateManager.checkForUpdate(manual = manual)
    }

    fun startUpdateDownload(fromSettings: Boolean = false, overrideInfo: UpdateInfo? = null) {
        updateManager.startDownload(overrideInfo = overrideInfo, fromSettings = fromSettings)
    }

    fun restoreDownloadedUpdate(info: UpdateInfo): Boolean = updateManager.restoreDownloadedUpdate(info)

    fun setUpdateDownloadSource(source: UpdateDownloadSource) {
        viewModelScope.launch {
            preferences.setUpdateDownloadSource(source.key)
        }
    }

    fun pingUpdateMirrors() {
        updateManager.pingMirrors()
    }

    fun dismissUpdateBanner() {
        updateManager.dismissBanner()
    }

    fun hideUpdateDownloadBanner() {
        updateManager.hideDownloadBanner()
    }

    fun showUpdateDownloadBanner() {
        updateManager.showDownloadBanner()
    }

    fun toggleUpdateDownloadBanner() {
        updateManager.toggleDownloadBanner()
    }

    fun repostUpdateNotification() {
        updateManager.repostActiveNotification()
    }

    fun verifyEmailLink(
        link: VerifyLink,
        fallbackServerOrigin: String? = null,
        onDone: (String) -> Unit,
    ) {
        viewModelScope.launch {
            when (
                val res = sessionManager.signInViaEmailLink(
                    username = link.username,
                    otp = link.otp,
                    sig = link.sig,
                    exp = link.exp,
                    fallbackServerOrigin = fallbackServerOrigin,
                )
            ) {
                is ApiResult.Success -> onDone("Connexion vérifiée par e-mail — bienvenue !")
                is ApiResult.Failure -> onDone(res.message)
            }
        }
    }

    fun installDownloadedUpdate(context: Context): Boolean =
        updateManager.installApk(context)

    fun clearCachedUpdateFiles(onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val cleared = withContext(Dispatchers.IO) { updateManager.clearCachedUpdateFiles() }
            refreshLocalStorageSummary()
            onDone(cleared)
        }
    }

    fun onAppResumed(context: Context) {
        updateManager.onAppResumed(context, autoCheck = autoCheckUpdates.value)
        if (sessionManager.state.value is SessionState.Active) {
            val now = SystemClock.elapsedRealtime()
            if (shouldRefreshForegroundData(lastForegroundRefreshMs, now, foregroundRefreshMinimumIntervalMs)) {
                lastForegroundRefreshMs = now
                viewModelScope.launch {
                    sessionManager.refreshProfile()
                    refreshAgentPolicy()
                }
            }
        }
    }

    fun onAppStopped() {
        updateManager.onAppStopped()
        // Keep the encrypted server session alive across app switches and process death.
        // MainActivity's FLAG_SECURE prevents OS recents/screen capture from exposing it.
    }

    fun refreshAgentPolicy() {
        val requestedScope = (sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity ?: return
        val generation = ++agentPolicyLoadGeneration
        viewModelScope.launch {
            val result = commerceRepository.agentPolicy()
            val currentScope = (sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity
            if (generation != agentPolicyLoadGeneration || currentScope != requestedScope) return@launch
            if (result is ApiResult.Success) _agentPolicy.value = result.data
        }
    }

    fun switchSavedAccount(entry: SavedAccountEntry, authenticatedToken: String, onDone: (String) -> Unit) {
        if (!entry.canUseDeviceUnlock || authenticatedToken.isBlank()) {
            onDone("Sign in with the account password to switch to this account.")
            return
        }
        viewModelScope.launch {
            when (val res = sessionManager.switchToSavedAccount(entry, authenticatedToken)) {
                is ApiResult.Success -> onDone(
                    "Connecté en tant que ${entry.displayName.ifBlank { entry.username }}.",
                )
                is ApiResult.Failure -> {
                    if (res.code == "SAVED_SESSION_EXPIRED") {
                        // The stored token is dead: keep its account tile, clear the active
                        // identity, and return to login without an alarming snackbar.
                        sessionManager.signOut()
                    } else {
                        onDone(res.message)
                    }
                }
            }
        }
    }

    fun forgetSavedAccount(entry: SavedAccountEntry, onDone: (String) -> Unit) {
        viewModelScope.launch {
            sessionManager.forgetSavedAccount(entry.serverUrl, entry.username)
            onDone("Compte @${entry.username} oublié.")
        }
    }

    fun switchSavedServer(entry: SavedServerEntry, onDone: (String) -> Unit) {
        viewModelScope.launch {
            val current = serverConfig.selection.value?.baseUrl
            if (current != null && !current.equals(entry.url, ignoreCase = true)) {
                sessionManager.signOut()
            }
            serverConfig.select(entry.url, entry.label, rememberServer = true)
            onDone("Serveur sélectionné : ${entry.label.ifBlank { entry.url }}")
        }
    }

    fun forgetSavedServer(entry: SavedServerEntry, onDone: (String) -> Unit) {
        viewModelScope.launch {
            serverConfig.forgetSavedServer(entry.url)
            onDone("Serveur supprimé de cet appareil.")
        }
    }

    fun isCurrentDevice(device: TrustedDeviceDto): Boolean {
        val fingerprint = try {
            sessionManager.fingerprint
        } catch (_: DeviceIdentityUnavailableException) {
            return device.current
        }
        val shortFingerprint = device.fingerprint.removeSuffix("…").removeSuffix("...")
        return device.current || device.full.equals(fingerprint, ignoreCase = true) ||
            (shortFingerprint.isNotBlank() && fingerprint.startsWith(shortFingerprint, ignoreCase = true))
    }

    fun loadDevices() {
        val activeUser = (sessionManager.state.value as? SessionState.Active)?.user
        val requestedScope = activeUser?.scopeIdentity
        if (requestedScope == null) {
            devicesLoadGeneration += 1
            _devices.value = emptyList()
            _devicesLoading.value = false
            return
        }
        val requestGeneration = ++devicesLoadGeneration
        viewModelScope.launch {
            val startingScope = (sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity
            if (requestGeneration != devicesLoadGeneration || startingScope != requestedScope) return@launch
            _devicesLoading.value = true
            val result = authRepository.devices()
            val currentScope = (sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity
            if (requestGeneration != devicesLoadGeneration || currentScope != requestedScope) return@launch
            when (result) {
                is ApiResult.Failure -> _devicesLoading.value = false
                is ApiResult.Success -> {
                    _devices.value = result.data
                    _devicesLoading.value = false
                }
            }
        }
    }

    fun refreshCachedProductCount() {
        viewModelScope.launch {
            _cachedProductCount.value = offlineCache.readProducts().size
        }
    }

    fun clearOfflineCache(onDone: (String) -> Unit) {
        val requestedUser = (sessionManager.state.value as? SessionState.Active)?.user
        if (requestedUser == null) {
            onDone("Aucune session active; aucun cache n'a été supprimé.")
            return
        }
        if (requestedUser.serverUrl.isBlank() || requestedUser.username.isBlank()) {
            onDone("Le compte actif ne peut pas être identifié; aucun cache n'a été supprimé.")
            return
        }
        val requestedScope = requestedUser.scopeIdentity
        viewModelScope.launch {
            val currentUser = (sessionManager.state.value as? SessionState.Active)?.user
            if (currentUser?.scopeIdentity != requestedScope) {
                onDone("Le compte actif a changé; aucun cache n'a été supprimé.")
                return@launch
            }
            offlineCache.clearAccountScope(requestedUser.serverUrl, requestedUser.username)
            refreshLocalStorageSummary()
            if ((sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity == requestedScope) {
                _cachedProductCount.value = 0
            }
            onDone("Nettoyage du cache hors ligne du compte actuel terminé.")
        }
    }

    fun revokeDevice(device: TrustedDeviceDto, onDone: (String) -> Unit) {
        val targetId = device.revokeId
        val requestedScope = (sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity
        if (targetId.isBlank() || requestedScope == null) return
        viewModelScope.launch {
            val startingScope = (sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity
            if (startingScope != requestedScope) return@launch
            when (val res = authRepository.revokeDevice(targetId)) {
                is ApiResult.Failure -> {
                    if ((sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity == requestedScope) {
                        onDone(res.message)
                    }
                }
                is ApiResult.Success -> {
                    if ((sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity != requestedScope) return@launch
                    onDone("${device.friendlyLabel} révoqué.")
                    if (device.current) {
                        sessionManager.signOut("Session révoquée sur cet appareil.")
                    } else {
                        loadDevices()
                    }
                }
            }
        }
    }

    fun uploadAvatarFromUri(context: Context, uri: Uri, onDone: (String) -> Unit) {
        viewModelScope.launch {
            _uploadingAvatar.value = true
            val encoded = AvatarBitmapCache.encodeGalleryAvatarDataUri(context, uri)
            if (encoded == null) {
                _uploadingAvatar.value = false
                onDone("Impossible de lire cette image.")
                return@launch
            }
            when (val res = sessionManager.updateProfile(avatarUrl = encoded)) {
                is ApiResult.Failure -> {
                    _uploadingAvatar.value = false
                    onDone(res.message)
                }

                is ApiResult.Success -> {
                    _uploadingAvatar.value = false
                    onDone("Photo de profil mise à jour.")
                }
            }
        }
    }

    fun updateProfileDetails(
        displayName: String,
        email: String,
        phone: String,
        jobTitle: String? = null,
        workingHours: String? = null,
        timezone: String? = null,
        onDone: (String, Boolean) -> Unit,
    ) {
        val cleanName = displayName.trim()
        if (cleanName.isEmpty()) {
            onDone("Le nom affiché ne peut pas être vide.", false)
            return
        }
        viewModelScope.launch {
            _savingProfile.value = true
            when (
                val res = sessionManager.updateProfile(
                    displayName = cleanName,
                    email = email.trim(),
                    phone = phone.trim(),
                    jobTitle = jobTitle?.trim()?.take(60),
                    workingHours = workingHours?.trim()?.take(40),
                    timezone = timezone?.trim(),
                )
            ) {
                is ApiResult.Failure -> {
                    _savingProfile.value = false
                    onDone(res.message, false)
                }

                is ApiResult.Success -> {
                    _savingProfile.value = false
                    onDone("Profil mis à jour.", true)
                }
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferences.setAppLanguage(language)
            if (preferences.appLanguage.first() != language) {
                _languageSaveFailed.value = true
            } else {
                _languageRestartNotice.value = language.takeIf { it != appLanguage.value }
            }
        }
    }

    fun refreshSystemAppLanguage(language: AppLanguage) {
        // StateFlow's initial `true` is only a placeholder; wait for persisted appearance and
        // language preferences before interpreting it as an actual system-language choice.
        if (appearanceLoaded.value && appLanguageFollowsSystemLoaded.value && appLanguageFollowsSystem.value) {
            (applicationContext as ma.etherealmber.atlascommerce.AtlasApp).activateSavedLanguage(language)
        }
    }

    fun followSystemAppLanguage() {
        viewModelScope.launch {
            val current = appLanguage.value
            preferences.useSystemAppLanguage()
            if (!preferences.appLanguageFollowsSystem.first()) {
                _languageSaveFailed.value = true
                return@launch
            }
            val resolved = preferences.appLanguage.first()
            _languageRestartNotice.value = resolved.takeIf { it != current }
        }
    }

    fun setDensityMode(mode: DensityMode) {
        viewModelScope.launch { preferences.setDensityMode(mode) }
    }

    fun setAnimationsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setAnimationsEnabled(enabled) }
    }

    fun refreshMobilePreferenceSyncStatus() {
        viewModelScope.launch { mobilePreferencesSyncRepository.refreshStatus() }
    }

    fun syncMobilePreferences() {
        viewModelScope.launch { mobilePreferencesSyncRepository.syncNow() }
    }

    fun setMobilePreferenceFrequency(frequency: String) {
        viewModelScope.launch {
            if (preferences.setMobilePreferenceFrequency(frequency)) {
                _mobilePreferenceFrequency.value = frequency
                mobilePreferencesSyncRepository.cancelScheduledWork()
            }
        }
    }

    suspend fun exportMobilePreferenceBackup(): String =
        encodeMobilePreferenceBackup(preferences.mobilePreferenceSettings())

    suspend fun previewMobilePreferenceBackup(json: String): MobilePreferenceImportPreview? {
        val backup = decodeMobilePreferenceBackup(json) ?: return null
        val current = preferences.mobilePreferenceSettings()
        val merged = mergeMobilePreferenceBackup(current, backup.settings) ?: return null
        return MobilePreferenceImportPreview(
            changedKeys = merged.keys.filter { merged[it] != current[it] },
            mergedSettings = merged,
        )
    }

    fun applyImportedMobilePreferences(settings: Map<String, Any?>, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            // Import is merge-only: the allowlisted keys are applied transactionally, and
            // passwords, accounts, servers, diagnostics, consent, and caches are never touched.
            onResult(preferences.applyMobilePreferenceSettings(settings))
        }
    }

    fun setDeveloperModeEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setDeveloperModeEnabled(enabled) }
    }

    fun setAutomaticCrashReportsEnabled(enabled: Boolean, onDone: (Boolean) -> Unit) {
        if (!CrashReportConsent.setEnabled(applicationContext, enabled)) {
            onDone(false)
            return
        }
        _automaticCrashReportsEnabled.value = enabled
        onDone(true)
    }

    fun clearDiagnosticLogs(onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val cleared = withContext(Dispatchers.IO) {
                val diagnosticDirectories = listOf(
                    File(applicationContext.cacheDir, "diagnostics"),
                    File(applicationContext.filesDir, "diagnostics"),
                )
                AtlasLogBuffer.clearRecentEntries()
                diagnosticDirectories
                    .map { directory -> !directory.exists() || directory.deleteRecursively() }
                    .all { it }
            }
            refreshLocalStorageSummary()
            onDone(cleared)
        }
    }

    private fun deleteTemporaryFinancePdfs(): Pair<Int, Boolean> {
        val directory = File(applicationContext.cacheDir, "finance")
        // The directory also stores finance snapshots; only temporary report PDFs are removable.
        val reports = directory.walkTopDown()
            .filter { it.isFile && it.extension.equals("pdf", ignoreCase = true) }
            .toList()
        var allDeleted = true
        reports.forEach { report ->
            if (!runCatching { !report.exists() || report.delete() }.getOrDefault(false)) {
                allDeleted = false
            }
        }
        directory.walkBottomUp()
            .filter { it.isDirectory && it != directory && it.listFiles().isNullOrEmpty() }
            .forEach { emptyDirectory -> runCatching { emptyDirectory.delete() } }
        return reports.size to allDeleted
    }

    fun clearFinanceReportCache(onDone: (String) -> Unit) {
        viewModelScope.launch {
            val (removed, cleared) = withContext(Dispatchers.IO) {
                deleteTemporaryFinancePdfs()
            }
            refreshLocalStorageSummary()
            onDone(
                when {
                    !cleared -> "Impossible de supprimer les rapports PDF temporaires."
                    removed == 0 -> "Aucun rapport PDF temporaire à supprimer."
                    else -> "Rapports PDF temporaires supprimés."
                },
            )
        }
    }

    /** Clears local app data only; this does not delete company records from the server. */
    fun clearAllLocalAppData(onDone: (String) -> Unit) {
        viewModelScope.launch {
            val updateFilesCleared = withContext(Dispatchers.IO) { updateManager.clearCachedUpdateFiles() }
            sessionManager.signOut()
            preferences.savedAccounts.first().forEach { account ->
                DeviceUnlockAuthenticator.forgetSavedAccountKey(account.serverUrl, account.username)
            }
            serverConfig.clear()
            preferences.clearAllLocalPreferences()
            offlineCache.clearAll()
            val (financeReportsCleared, diagnosticsCleared) = withContext(Dispatchers.IO) {
                val financeCleared = deleteTemporaryFinancePdfs().second
                val cacheDiagnostics = File(applicationContext.cacheDir, "diagnostics")
                val persistentDiagnostics = File(applicationContext.filesDir, "diagnostics")
                val cacheDiagnosticsCleared = !cacheDiagnostics.exists() || cacheDiagnostics.deleteRecursively()
                val persistentDiagnosticsCleared = !persistentDiagnostics.exists() || persistentDiagnostics.deleteRecursively()
                File(applicationContext.filesDir, "atlas-cache").deleteRecursively()
                financeCleared to (cacheDiagnosticsCleared && persistentDiagnosticsCleared)
            }
            AtlasLogBuffer.clearRecentEntries()
            val updateNote = if (updateFilesCleared) "" else " Le téléchargement de mise à jour actif est conservé jusqu'à sa fin."
            val financeNote = if (financeReportsCleared) " Les instantanés financiers non-PDF ont été conservés." else " Certains rapports PDF temporaires n'ont pas pu être supprimés. Les instantanés financiers non-PDF ont été conservés."
            val diagnosticsNote = if (diagnosticsCleared) "" else " Certains journaux de diagnostic n'ont pas pu être supprimés."
            refreshLocalStorageSummary()
            onDone("Données locales supprimées.$updateNote$financeNote$diagnosticsNote Les données de l'entreprise sur le serveur n'ont pas été modifiées.")
        }
    }

    fun setAutoOpenCamera(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoOpenCamera(enabled) }
    }

    fun setShakeToReportEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setShakeToReportEnabled(enabled) }
    }

    fun setScanHapticEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setScanHapticEnabled(enabled) }
    }

    fun setScanSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setScanSoundEnabled(enabled) }
    }

    fun setAutoAddCartOnScan(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoAddCartOnScan(enabled) }
    }

    fun setDefaultStartTab(tabName: String) {
        viewModelScope.launch { preferences.setDefaultStartTab(tabName) }
    }

    fun setDefaultClientName(clientName: String) {
        viewModelScope.launch { preferences.setDefaultClientName(clientName) }
    }

    fun setConfirmBeforeSale(enabled: Boolean) {
        viewModelScope.launch { preferences.setConfirmBeforeSale(enabled) }
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoCheckUpdates(enabled) }
    }

    fun setParallelUpdateDownload(enabled: Boolean) {
        viewModelScope.launch { preferences.setParallelUpdateDownload(enabled) }
    }

    fun setFollowLatestRelease(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setFollowLatestRelease(enabled)
            updateManager.checkForUpdate(manual = false)
        }
    }

    fun refreshReleaseChangelog(force: Boolean = false) {
        updateManager.refreshChangelog(force)
    }

    suspend fun submitDiagnosticReport(
        kind: String,
        message: String,
        page: String,
        version: String,
    ): ApiResult<UserReportReceiptDto> {
        AtlasLogBuffer.log("REPORT", "Submitting authenticated user report: kind=$kind page=$page")
        val result = authRepository.submitUserReport(
            UserReportRequest(
                kind = kind,
                message = message,
                page = page.take(200),
                version = version.take(80),
                platform = "android",
            ),
        )
        when (result) {
            is ApiResult.Success -> AtlasLogBuffer.log(
                "REPORT",
                "Report accepted by Worker: reference=${result.data.reference ?: "none"} githubIssueCreated=${!result.data.issueUrl.isNullOrBlank()}",
            )
            is ApiResult.Failure -> AtlasLogBuffer.log(
                "REPORT",
                "Report submission failed: code=${safeDiagnosticApiErrorCode(result.code) ?: "missing"} http=${result.httpStatus ?: "none"} message=${result.message}",
                "ERROR",
            )
        }
        return result
    }

    fun setRoleNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setRoleNotificationsEnabled(enabled) }
    }

    fun completeOnboarding() {
        viewModelScope.launch { preferences.markOnboardingDone() }
    }

    fun completeWelcomeSetup(themeMode: ThemeMode, densityMode: DensityMode, crashReportsEnabled: Boolean?) {
        viewModelScope.launch {
            preferences.setThemeMode(themeMode)
            preferences.setDensityMode(densityMode)
            crashReportsEnabled?.let { enabled ->
                val consentSaved = CrashReportConsent.setEnabled(applicationContext, enabled)
                _automaticCrashReportsEnabled.value = consentSaved && enabled
            }
            preferences.markOnboardingDone()
        }
    }

    fun replayOnboarding() {
        viewModelScope.launch { preferences.setOnboardingDone(false) }
    }

    fun saveMobileWelcomeStep(step: Int) {
        viewModelScope.launch { preferences.setMobileWelcomeStep(step) }
    }

    fun completeMobileWelcome(withTour: Boolean) {
        viewModelScope.launch { preferences.finishMobileWelcome(withTour) }
    }

    fun restartMobileOnboarding() {
        viewModelScope.launch { preferences.restartMobileOnboarding() }
    }

    fun setMobileOnboardingStep(step: Int) {
        viewModelScope.launch { preferences.setMobileOnboardingStep(step) }
    }

    fun finishMobileOnboarding() {
        viewModelScope.launch { preferences.finishMobileOnboarding() }
    }

    fun resetMobileWelcome() {
        viewModelScope.launch { preferences.resetMobileWelcome() }
    }

    fun signOut() {
        viewModelScope.launch { sessionManager.signOut(notifyServer = true) }
    }

    fun markDemoIntroSeen() {
        viewModelScope.launch { sessionManager.markDemoIntroSeen() }
    }

    fun leaveDemoSession() {
        viewModelScope.launch { sessionManager.endDemoSession() }
    }
}

internal fun shouldRefreshForegroundData(lastRefreshMs: Long, nowMs: Long, minimumIntervalMs: Long): Boolean =
    lastRefreshMs <= 0L || nowMs < lastRefreshMs || nowMs - lastRefreshMs >= minimumIntervalMs

package ma.etherealmber.atlascommerce.ui.root

import ma.etherealmber.atlascommerce.ui.i18n.atlasNotice
import ma.etherealmber.atlascommerce.ui.i18n.atlasText
import ma.etherealmber.atlascommerce.ui.i18n.localizedUpdateCheckCooldown
import android.Manifest
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.os.Build
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.fragment.app.FragmentActivity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import ma.etherealmber.atlascommerce.core.AppLanguage
import ma.etherealmber.atlascommerce.core.shouldRefreshSystemAppLanguage
import ma.etherealmber.atlascommerce.core.net.VerifyLink
import ma.etherealmber.atlascommerce.core.session.SessionState
import ma.etherealmber.atlascommerce.core.security.DeviceUnlockAuthenticator
import ma.etherealmber.atlascommerce.core.security.DeviceUnlockSetupPrompt
import ma.etherealmber.atlascommerce.core.update.UpdateInfo
import ma.etherealmber.atlascommerce.core.update.UpdateState
import ma.etherealmber.atlascommerce.ui.components.AppUpdateBanner
import ma.etherealmber.atlascommerce.ui.components.AtlasSplash
import ma.etherealmber.atlascommerce.ui.components.AtlasPageTransition
import ma.etherealmber.atlascommerce.ui.components.TabletNavigationLayout
import ma.etherealmber.atlascommerce.ui.components.AtlasWelcomeOnboardingScreen
import ma.etherealmber.atlascommerce.ui.components.AtlasMobileWelcomeScreen
import ma.etherealmber.atlascommerce.ui.components.AtlasMobileTourOverlay
import ma.etherealmber.atlascommerce.ui.components.LocalAtlasAnimationsEnabled
import ma.etherealmber.atlascommerce.ui.components.rememberSystemAnimatorEnabled
import ma.etherealmber.atlascommerce.ui.components.LocalSystemAnimatorEnabled
import ma.etherealmber.atlascommerce.ui.components.MandatoryUpdateScreen
import ma.etherealmber.atlascommerce.ui.components.UpdateMiniProgressBall
import ma.etherealmber.atlascommerce.ui.i18n.LocalAtlasLanguage
import ma.etherealmber.atlascommerce.ui.i18n.LocalSetAtlasLanguage
import ma.etherealmber.atlascommerce.ui.i18n.LocalAtlasUsesSystemLanguage
import ma.etherealmber.atlascommerce.ui.i18n.LocalUseSystemAtlasLanguage
import ma.etherealmber.atlascommerce.ui.screens.devices.QrDeviceMode
import ma.etherealmber.atlascommerce.ui.screens.devices.QrDeviceScreen
import ma.etherealmber.atlascommerce.ui.screens.settings.DeveloperDiagnosticsScreen
import ma.etherealmber.atlascommerce.ui.screens.legal.AboutScreen
import ma.etherealmber.atlascommerce.ui.screens.legal.LicenseScreen
import ma.etherealmber.atlascommerce.ui.screens.legal.SecurityScreen
import ma.etherealmber.atlascommerce.ui.screens.login.LoginScreen
import ma.etherealmber.atlascommerce.ui.screens.snake.SnakeScreen
import ma.etherealmber.atlascommerce.ui.screens.snake.rememberInternetAvailable
import ma.etherealmber.atlascommerce.ui.screens.server.ServerSetupScreen
import ma.etherealmber.atlascommerce.ui.shell.MainShell
import ma.etherealmber.atlascommerce.ui.shell.MainTab
import ma.etherealmber.atlascommerce.ui.theme.AtlasTheme
import ma.etherealmber.atlascommerce.ui.theme.LocalAtlasDarkTheme
import ma.etherealmber.atlascommerce.ui.theme.LocalAtlasThemeMode
import ma.etherealmber.atlascommerce.ui.theme.LocalSetAtlasThemeMode
import ma.etherealmber.atlascommerce.ui.util.findActivity

private object Overlay {
    const val SNAKE = "snake"
    const val SERVER = "server"
    const val QR_DEVICE = "qr_device"
    const val LICENSE = "license"
    const val SECURITY = "security"
    const val ABOUT = "about"
    const val DEVELOPER = "developer"
}

private fun mobileTourDestination(step: Int): String = when (step.coerceIn(0, 5)) {
    1 -> MainTab.PRODUCTS.name
    2 -> MainTab.SCAN.name
    3 -> MainTab.NOTIFICATIONS.name
    4 -> MainTab.AGENT.name
    5 -> MainTab.PROFILE.name
    else -> MainTab.HOME.name
}

private enum class RootStage(val rank: Int) {
    SPLASH(0),
    RESTORE_SESSION(1),
    SERVER_SETUP(2),
    ONBOARDING(3),
    MANDATORY_UPDATE(4),
    LOGIN(5),
    MOBILE_WELCOME(6),
    SHELL(7),
}

/**
 * Composition root of the app.
 */
@Composable
fun AtlasRoot(
    deepLinkQrToken: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
    deepLinkVerify: VerifyLink? = null,
    onVerifyLinkConsumed: () -> Unit = {},
    deepLinkServerOrigin: String? = null,
    openNotificationsRequested: Boolean = false,
    onOpenNotificationsConsumed: () -> Unit = {},
    openSettingsRequested: Boolean = false,
    onOpenSettingsConsumed: () -> Unit = {},
    notificationDownloadInfo: UpdateInfo? = null,
    onNotificationDownloadConsumed: () -> Unit = {},
    notificationInstallInfo: UpdateInfo? = null,
    notificationInstallRequested: Boolean = false,
    onNotificationInstallConsumed: () -> Unit = {},
    viewModel: AppViewModel = hiltViewModel(),
) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val densityMode by viewModel.densityMode.collectAsStateWithLifecycle()
    val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
    val appLanguageFollowsSystem by viewModel.appLanguageFollowsSystem.collectAsStateWithLifecycle()
    val appLanguageFollowsSystemLoaded by viewModel.appLanguageFollowsSystemLoaded.collectAsStateWithLifecycle()
    val languageRestartNotice by viewModel.languageRestartNotice.collectAsStateWithLifecycle()
    val languageSaveFailed by viewModel.languageSaveFailed.collectAsStateWithLifecycle()
    val updateServer by viewModel.server.collectAsStateWithLifecycle()
    val appearanceLoaded by viewModel.appearanceLoaded.collectAsStateWithLifecycle()
    val animationsEnabled by viewModel.animationsEnabled.collectAsStateWithLifecycle()
    val systemAnimatorEnabled = rememberSystemAnimatorEnabled()
    var appearanceTimedOut by remember { mutableStateOf(false) }

    LaunchedEffect(appearanceLoaded) {
        if (!appearanceLoaded) {
            kotlinx.coroutines.delay(2_000L)
            appearanceTimedOut = true
        }
    }

    val baseConfiguration = LocalConfiguration.current
    val systemLanguage = remember(baseConfiguration) {
        AppLanguage.fromSystemLocale(baseConfiguration.locales[0] ?: Locale.getDefault())
    }
    LaunchedEffect(appLanguageFollowsSystem, appLanguageFollowsSystemLoaded, systemLanguage, appearanceLoaded) {
        // collectAsStateWithLifecycle starts with a placeholder value. Do not treat that
        // temporary `true` as a real System-language preference before DataStore has loaded,
        // or a saved English choice can be overwritten by the phone's French locale at launch.
        if (shouldRefreshSystemAppLanguage(
                appearanceLoaded,
                appLanguageFollowsSystemLoaded,
                appLanguageFollowsSystem,
            )
        ) {
            viewModel.refreshSystemAppLanguage(systemLanguage)
        }
    }
    val localizedConfiguration = remember(baseConfiguration, appLanguage) {
        Configuration(baseConfiguration).apply {
            setLocale(Locale.forLanguageTag(appLanguage.tag))
        }
    }

    CompositionLocalProvider(
        LocalAtlasAnimationsEnabled provides (animationsEnabled && systemAnimatorEnabled),
        LocalSystemAnimatorEnabled provides systemAnimatorEnabled,
        LocalAtlasLanguage provides appLanguage,
        LocalSetAtlasLanguage provides viewModel::setAppLanguage,
        LocalAtlasUsesSystemLanguage provides appLanguageFollowsSystem,
        LocalUseSystemAtlasLanguage provides viewModel::followSystemAppLanguage,
        LocalAtlasThemeMode provides themeMode,
        LocalSetAtlasThemeMode provides viewModel::setThemeMode,
    ) {
        CompositionLocalProvider(
            LocalConfiguration provides localizedConfiguration,
            LocalLayoutDirection provides if (appLanguage.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
        ) {
            AtlasTheme(themeMode = themeMode, densityMode = densityMode) {
                val activity = LocalContext.current.findActivity()
                val dark = LocalAtlasDarkTheme.current
                val rootView = LocalView.current
                SideEffect {
                    val window = activity?.window ?: return@SideEffect
                    WindowCompat.getInsetsController(window, rootView).apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
                }
                if (languageSaveFailed) {
                    AlertDialog(
                        onDismissRequest = viewModel::dismissLanguageSaveFailed,
                        title = { Text(atlasText("Enregistrement impossible", "Could not save", "تعذّر الحفظ")) },
                        text = { Text(atlasText("La langue n’a pas été enregistrée. Réessayez.", "The language was not saved. Try again.", "لم تُحفظ اللغة. حاول مجدداً.")) },
                        confirmButton = { TextButton(onClick = viewModel::dismissLanguageSaveFailed) { Text(atlasText("Fermer", "Close", "إغلاق")) } },
                    )
                }
                languageRestartNotice?.let { pending ->
                    AlertDialog(
                        onDismissRequest = viewModel::dismissLanguageRestartNotice,
                        title = { Text(atlasText("Redémarrage nécessaire", "Restart required", "يلزم إعادة التشغيل")) },
                        text = { Text(atlasText("Langue enregistrée : ${pending.nativeLabel}. Fermez complètement l’application, puis rouvrez-la pour appliquer le changement.", "Language saved: ${pending.nativeLabel}. Close the app completely, then reopen it to apply the change.", "تم حفظ اللغة: ${pending.nativeLabel}. أغلق التطبيق تماماً ثم أعد فتحه لتطبيق التغيير.")) },
                        confirmButton = {
                            TextButton(
                                onClick = { viewModel.applySavedLanguageAndRestart { activity?.recreate() } },
                                colors = ButtonDefaults.textButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Text(atlasText("Redémarrer maintenant", "Restart now", "أعد التشغيل الآن"))
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = viewModel::dismissLanguageRestartNotice) {
                                Text(atlasText("Plus tard", "Later", "لاحقاً"))
                            }
                        },
                    )
                }
                if (!appearanceLoaded && !appearanceTimedOut) {
                    AtlasSplash(holdUntilReady = true)
                } else {
                    AtlasGate(
                        deepLinkQrToken = deepLinkQrToken,
                        onDeepLinkConsumed = onDeepLinkConsumed,
                        deepLinkVerify = deepLinkVerify,
                        onVerifyLinkConsumed = onVerifyLinkConsumed,
                        deepLinkServerOrigin = deepLinkServerOrigin,
                        openNotificationsRequested = openNotificationsRequested,
                        onOpenNotificationsConsumed = onOpenNotificationsConsumed,
                        openSettingsRequested = openSettingsRequested,
                        onOpenSettingsConsumed = onOpenSettingsConsumed,
                        notificationDownloadInfo = notificationDownloadInfo,
                        onNotificationDownloadConsumed = onNotificationDownloadConsumed,
                        notificationInstallInfo = notificationInstallInfo,
                        notificationInstallRequested = notificationInstallRequested,
                        onNotificationInstallConsumed = onNotificationInstallConsumed,
                        viewModel = viewModel,
                    )
                }
            }
        }
    }
}

@Composable
private fun AtlasGate(
    deepLinkQrToken: String?,
    onDeepLinkConsumed: () -> Unit,
    deepLinkVerify: VerifyLink?,
    onVerifyLinkConsumed: () -> Unit,
    deepLinkServerOrigin: String?,
    openNotificationsRequested: Boolean,
    onOpenNotificationsConsumed: () -> Unit,
    openSettingsRequested: Boolean,
    onOpenSettingsConsumed: () -> Unit,
    notificationDownloadInfo: UpdateInfo?,
    onNotificationDownloadConsumed: () -> Unit,
    notificationInstallInfo: UpdateInfo?,
    notificationInstallRequested: Boolean,
    onNotificationInstallConsumed: () -> Unit,
    viewModel: AppViewModel,
) {
    val context = LocalContext.current
    val atlasLanguage = LocalAtlasLanguage.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val session by viewModel.session.collectAsStateWithLifecycle()
    val server by viewModel.server.collectAsStateWithLifecycle()
    val serverLoaded by viewModel.serverLoaded.collectAsStateWithLifecycle()
    val onboardingDone by viewModel.onboardingDone.collectAsStateWithLifecycle()
    val mobileWelcomeCompleted by viewModel.mobileWelcomeCompleted.collectAsStateWithLifecycle()
    val mobileWelcomeStep by viewModel.mobileWelcomeStep.collectAsStateWithLifecycle()
    val mobileOnboarding by viewModel.mobileOnboardingState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val densityMode by viewModel.densityMode.collectAsStateWithLifecycle()
    val crashReportsAvailable by viewModel.automaticCrashReportsAvailable.collectAsStateWithLifecycle()
    val crashReportsAvailabilityChecked by viewModel.crashReportsAvailabilityChecked.collectAsStateWithLifecycle()
    val crashReportsEnabled by viewModel.automaticCrashReportsEnabled.collectAsStateWithLifecycle()
    val defaultStartTab by viewModel.defaultStartTab.collectAsStateWithLifecycle()
    val autoCheckUpdates by viewModel.autoCheckUpdates.collectAsStateWithLifecycle()
    val allSavedAccounts by viewModel.allSavedAccounts.collectAsStateWithLifecycle()

    var bootSplashFinished by rememberSaveable { mutableStateOf(false) }
    var overlay by rememberSaveable { mutableStateOf<String?>(null) }
    val internetAvailable = rememberInternetAvailable()
    var offlineOfferShown by remember { mutableStateOf(false) }
    var showOfflineOffer by remember { mutableStateOf(false) }
    var showReconnectPrompt by remember { mutableStateOf(false) }
    var wasOffline by remember { mutableStateOf(false) }
    LaunchedEffect(internetAvailable) {
        when (internetAvailable) {
            false -> wasOffline = true
            true -> {
                if (wasOffline && overlay == Overlay.SNAKE) showReconnectPrompt = true
                wasOffline = false
                offlineOfferShown = false
                showOfflineOffer = false
            }
            null -> Unit
        }
    }
    var pendingQrToken by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingQrMode by rememberSaveable { mutableStateOf(QrDeviceMode.SIGN_IN_PHONE) }
    var requestedTab by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingNotificationInstallInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var deviceUnlockSetupRequest by remember { mutableStateOf<DeviceUnlockSetupPrompt.Request?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.repostUpdateNotification()
        }
    }

    val requestNotificationPermissionIfNeeded: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            runCatching {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val startDownloadWithNotificationPermission: () -> Unit = {
        requestNotificationPermissionIfNeeded()
        viewModel.startUpdateDownload()
    }
    val startSettingsDownloadWithNotificationPermission: () -> Unit = {
        requestNotificationPermissionIfNeeded()
        viewModel.startUpdateDownload(fromSettings = true)
    }

    LaunchedEffect(autoCheckUpdates, server?.baseUrl) {
        ma.etherealmber.atlascommerce.core.update.UpdateCheckWorkScheduler.setEnabled(
            context,
            autoCheckUpdates,
            server?.baseUrl,
        )
    }

    val triggerInstall: () -> Unit = {
        viewModel.installDownloadedUpdate(context)
    }

    DisposableEffect(lifecycleOwner, context, session) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onAppResumed(context)
                Lifecycle.Event.ON_STOP -> {
                    if (session is SessionState.Active) {
                        overlay = null
                        pendingQrToken = null
                    }
                    viewModel.onAppStopped()
                }
                Lifecycle.Event.ON_DESTROY -> Unit
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(deepLinkQrToken) {
        if (!deepLinkQrToken.isNullOrBlank()) {
            pendingQrToken = deepLinkQrToken
            pendingQrMode = if (session is SessionState.Active) QrDeviceMode.AUTHORIZE_PC else QrDeviceMode.SIGN_IN_PHONE
            overlay = Overlay.QR_DEVICE
            onDeepLinkConsumed()
        }
    }

    LaunchedEffect(openNotificationsRequested, session) {
        if (openNotificationsRequested && session is SessionState.Active) {
            overlay = null
            requestedTab = MainTab.NOTIFICATIONS.name
            onOpenNotificationsConsumed()
        }
    }

    LaunchedEffect(openSettingsRequested, session) {
        if (openSettingsRequested && session is SessionState.Active) {
            overlay = null
            requestedTab = MainTab.SETTINGS.name
            onOpenSettingsConsumed()
        }
    }

    val showToast: (String) -> Unit = { message ->
        android.widget.Toast.makeText(context, atlasNotice(message, atlasLanguage), android.widget.Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(updateState) {
        val error = updateState as? UpdateState.Error ?: return@LaunchedEffect
        val message = error.retryAfterSeconds?.let { seconds ->
            localizedUpdateCheckCooldown(seconds, atlasLanguage)
        } ?: error.message
        showToast(message)
    }

    LaunchedEffect(notificationDownloadInfo) {
        val info = notificationDownloadInfo ?: return@LaunchedEffect
        requestNotificationPermissionIfNeeded()
        viewModel.startUpdateDownload(overrideInfo = info)
        onNotificationDownloadConsumed()
    }

    LaunchedEffect(notificationInstallRequested, notificationInstallInfo) {
        if (!notificationInstallRequested) return@LaunchedEffect
        val info = notificationInstallInfo
        if (info != null && viewModel.restoreDownloadedUpdate(info)) {
            triggerInstall()
        } else {
            pendingNotificationInstallInfo = info
            viewModel.checkForUpdate(manual = true)
        }
        onNotificationInstallConsumed()
    }

    val missingUpdateMessage = atlasText(
        "Le fichier de mise à jour n'est plus disponible. Téléchargez-le à nouveau.",
        "The update file is no longer available. Download it again.",
        "ملف التحديث لم يعد متاحاً. قم بتنزيله مرة أخرى.",
    )

    LaunchedEffect(updateState, pendingNotificationInstallInfo) {
        val pending = pendingNotificationInstallInfo ?: return@LaunchedEffect
        val currentUpdateState = updateState
        if (currentUpdateState is UpdateState.ReadyToInstall &&
            currentUpdateState.info.versionCode == pending.versionCode
        ) {
            pendingNotificationInstallInfo = null
            triggerInstall()
        } else if (
            currentUpdateState is UpdateState.Available &&
            currentUpdateState.info.versionCode == pending.versionCode
        ) {
            pendingNotificationInstallInfo = null
            showToast(missingUpdateMessage)
        } else if (currentUpdateState is UpdateState.Error) {
            pendingNotificationInstallInfo = null
            showToast(missingUpdateMessage)
        }
    }

    LaunchedEffect(deepLinkVerify) {
        deepLinkVerify?.let { link ->
            val originHint = deepLinkServerOrigin
            onVerifyLinkConsumed()
            viewModel.verifyEmailLink(link, originHint) { msg -> showToast(msg) }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.notices.collect { message -> showToast(message) }
    }
    LaunchedEffect(viewModel) {
        viewModel.deviceUnlockSetupRequests.collect { request -> deviceUnlockSetupRequest = request }
    }
    LaunchedEffect(session) {
        if (session is SessionState.SignedOut) {
            deviceUnlockSetupRequest = null
        }
    }

    val mandatoryBlocking = when (val u = updateState) {
        is UpdateState.Available -> u.info.mandatory
        is UpdateState.Downloading -> u.info.mandatory
        is UpdateState.ReadyToInstall -> u.info.mandatory
        is UpdateState.Error -> u.info?.mandatory == true
        else -> false
    }

    val loadingBackend = !serverLoaded
    val activeUser = (session as? SessionState.Active)?.user
    val windowWidthDp = LocalConfiguration.current.screenWidthDp
    var savedShellTab by rememberSaveable(activeUser?.scopeIdentity) { mutableStateOf<String?>(null) }
    var savedLastBottomTab by rememberSaveable(activeUser?.scopeIdentity) { mutableStateOf<String?>(null) }
    var sidebarCollapsed by rememberSaveable(activeUser?.scopeIdentity) {
        mutableStateOf(windowWidthDp >= 600)
    }

    val baseStage = when {
        !bootSplashFinished || loadingBackend -> RootStage.SPLASH
        session is SessionState.Loading || session is SessionState.Restoring ||
            session is SessionState.RestoreUnavailable -> RootStage.RESTORE_SESSION
        // Fresh installs select the backend before onboarding or login; a saved
        // selection is reused for every later sign-in unless the user switches it.
        server == null && session !is SessionState.Active -> RootStage.SERVER_SETUP
        mandatoryBlocking -> RootStage.MANDATORY_UPDATE
        !onboardingDone -> RootStage.ONBOARDING
        session is SessionState.SignedOut -> RootStage.LOGIN
        activeUser != null && !mobileWelcomeCompleted -> RootStage.MOBILE_WELCOME
        activeUser != null -> RootStage.SHELL
        else -> RootStage.SPLASH
    }
    LaunchedEffect(baseStage, mobileOnboarding.status, mobileOnboarding.step) {
        if (baseStage == RootStage.SHELL && mobileOnboarding.status == "pending") {
            requestedTab = mobileTourDestination(mobileOnboarding.step)
        }
    }
    val darkTheme = LocalAtlasDarkTheme.current
    val rootView = LocalView.current
    SideEffect {
        val window = context.findActivity()?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, rootView).apply {
            isAppearanceLightStatusBars = !darkTheme
            isAppearanceLightNavigationBars = !darkTheme
        }
    }
    val loginDeviceUnlockUnavailableMessage = atlasText(
        "La connexion biométrique rapide nécessite Android 11 ou une version ultérieure avec une biométrie forte. Utilisez le mot de passe de votre compte.",
        "Quick biometric sign-in requires Android 11 or newer and an enrolled strong biometric. Use your account password instead.",
        "يتطلب تسجيل الدخول السريع بالبصمة Android 11 أو أحدث وبصمة قوية مسجلة. استخدم كلمة مرور حسابك بدلاً من ذلك.",
    )
    val loginDeviceUnlockTitle = atlasText("Déverrouiller Atlas", "Unlock Atlas", "إلغاء قفل Atlas")
    val loginDeviceUnlockSubtitle = atlasText("Confirmez avec votre biométrie forte.", "Confirm with your strong biometric.", "أكد هويتك ببصمة قوية.")
    val loginDeviceUnlockNegativeButton = atlasText("Annuler", "Cancel", "إلغاء")

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize()) {
            AtlasPageTransition(
                targetState = baseStage,
                modifier = Modifier.fillMaxSize(),
                indexSelector = { it.rank },
            ) { currentStage ->
                when (currentStage) {
                    RootStage.SPLASH -> AtlasSplash(
                        onFinished = { bootSplashFinished = true },
                        holdUntilReady = loadingBackend,
                    )

                    RootStage.RESTORE_SESSION -> {
                        val unavailable = session is SessionState.RestoreUnavailable
                        Column(
                            modifier = Modifier.fillMaxSize().padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                        ) {
                            if (!unavailable) {
                                CircularProgressIndicator()
                                Spacer(Modifier.height(16.dp))
                                Text(atlasText("Vérification de votre session…", "Verifying your session…", "جارٍ التحقق من جلستك…"))
                            } else {
                                Text(
                                    text = atlasText("Session impossible à vérifier", "Couldn't verify your session", "تعذر التحقق من جلستك"),
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    atlasText(
                                        "Votre session chiffrée est conservée. Vérifiez votre connexion internet, puis réessayez. Vous pouvez aussi continuer vers la connexion sans effacer cette session.",
                                        "Your encrypted session is kept on this device. Check your internet connection and retry, or continue to sign in without clearing the saved session.",
                                        "تم الاحتفاظ بجلستك المشفرة على هذا الجهاز. تحقق من اتصال الإنترنت ثم أعد المحاولة، أو تابع تسجيل الدخول دون حذف الجلسة المحفوظة.",
                                    ),
                                )
                                Spacer(Modifier.height(24.dp))
                                Button(onClick = viewModel::retrySavedSessionRestore) {
                                    Text(atlasText("Réessayer", "Retry", "إعادة المحاولة"))
                                }
                                TextButton(onClick = viewModel::continueToSignInAfterRestoreFailure) {
                                    Text(atlasText("Continuer vers la connexion", "Continue to sign in", "متابعة إلى تسجيل الدخول"))
                                }
                            }
                        }
                    }

                    RootStage.ONBOARDING -> AtlasWelcomeOnboardingScreen(
                        isLoggedIn = activeUser != null,
                        themeMode = themeMode,
                        densityMode = densityMode,
                        crashReportsAvailable = crashReportsAvailable,
                        crashReportsAvailabilityChecked = crashReportsAvailabilityChecked,
                        crashReportsEnabled = crashReportsEnabled,
                        updateState = updateState,
                        onCheckUpdates = { viewModel.checkForUpdate(manual = true) },
                        onThemeSelected = viewModel::setThemeMode,
                        onApplySetup = viewModel::completeWelcomeSetup,
                        onComplete = { viewModel.completeOnboarding() },
                    )

                    RootStage.MOBILE_WELCOME -> AtlasMobileWelcomeScreen(
                        themeMode = themeMode,
                        onThemeSelected = viewModel::setThemeMode,
                        firstName = activeUser?.displayName.orEmpty(),
                        role = activeUser?.role.orEmpty(),
                        initialStep = mobileWelcomeStep,
                        onStepChanged = viewModel::saveMobileWelcomeStep,
                        onComplete = { viewModel.completeMobileWelcome(withTour = false) },
                        onCompleteWithTour = { viewModel.completeMobileWelcome(withTour = true) },
                    )

                    RootStage.SERVER_SETUP -> ServerSetupScreen()

                    RootStage.MANDATORY_UPDATE -> MandatoryUpdateScreen(
                        state = updateState,
                        onDownload = startDownloadWithNotificationPermission,
                        onInstall = triggerInstall,
                        onChangeServer = { overlay = Overlay.SERVER },
                    )

                    RootStage.LOGIN -> LoginScreen(
                        onChangeServer = { overlay = Overlay.SERVER },
                        onOpenQrDevice = {
                            pendingQrToken = null
                            pendingQrMode = QrDeviceMode.SIGN_IN_PHONE
                            overlay = Overlay.QR_DEVICE
                        },
                        onOpenAbout = { overlay = Overlay.ABOUT },
                        onToast = showToast,
                        updateState = updateState,
                        onShowUpdateProgress = viewModel::showUpdateDownloadBanner,
                        captureProtectionAllowed = overlay == null,
                        deviceUnlockAvailable = (context.findActivity() as? FragmentActivity)
                            ?.let { DeviceUnlockAuthenticator.isAvailable(it) } == true,
                        onUnlockSavedAccount = { entry, afterAuthentication ->
                            val authActivity = context.findActivity() as? FragmentActivity
                            if (authActivity == null || !DeviceUnlockAuthenticator.isAvailable(authActivity)) {
                                viewModel.setSavedAccountDeviceUnlock(entry.serverUrl, entry.username, false)
                                showToast(loginDeviceUnlockUnavailableMessage)
                            } else {
                                DeviceUnlockAuthenticator.authenticate(
                                    authActivity,
                                    entry.serverUrl,
                                    entry.username,
                                    entry.tokenCipher,
                                    loginDeviceUnlockTitle,
                                    loginDeviceUnlockSubtitle,
                                    loginDeviceUnlockNegativeButton,
                                ) { result ->
                                    when {
                                        result.outcome == DeviceUnlockAuthenticator.Outcome.AUTHENTICATED &&
                                            !result.sessionToken.isNullOrBlank() -> {
                                            result.protectedTokenCipher?.let { cipher ->
                                                viewModel.setSavedAccountDeviceUnlock(entry.serverUrl, entry.username, true, cipher)
                                            }
                                            afterAuthentication(result.sessionToken)
                                        }
                                        result.outcome == DeviceUnlockAuthenticator.Outcome.CANCELED -> Unit
                                        else -> {
                                            viewModel.setSavedAccountDeviceUnlock(entry.serverUrl, entry.username, false)
                                            showToast(loginDeviceUnlockUnavailableMessage)
                                        }
                                    }
                                }
                            }
                        },
                    )

                    RootStage.SHELL -> {
                        if (activeUser != null) {
                            MainShell(
                                user = activeUser,
                                defaultStartTab = defaultStartTab,
                                activeTabOverride = savedShellTab,
                                onActiveTabChange = { nextTab ->
                                    if (overlay != null && savedShellTab != null && savedShellTab != nextTab) {
                                        overlay = null
                                    }
                                    savedShellTab = nextTab
                                },
                                lastBottomTabOverride = savedLastBottomTab,
                                onLastBottomTabChange = { savedLastBottomTab = it },
                                sidebarCollapsed = sidebarCollapsed,
                                onSidebarCollapsedChange = { sidebarCollapsed = it },
                                isForeground = overlay == null,
                                externalTabRequest = requestedTab,
                                onExternalTabHandled = { requestedTab = null },
                                updateState = updateState,
                                onShowUpdateProgress = viewModel::showUpdateDownloadBanner,
                                onChangeServer = { overlay = Overlay.SERVER },
                                onOpenQrDevice = { token ->
                                    pendingQrToken = token
                                    pendingQrMode = QrDeviceMode.AUTHORIZE_PC
                                    overlay = Overlay.QR_DEVICE
                                },
                                onOpenLicense = { overlay = Overlay.LICENSE },
                                onOpenSecurity = { overlay = Overlay.SECURITY },
                                onOpenAbout = { overlay = Overlay.ABOUT },
                                onOpenSnake = { overlay = Overlay.SNAKE },
                                onOpenDeveloperTools = { overlay = Overlay.DEVELOPER },
                                onSignOut = {
                                    overlay = null
                                    pendingQrToken = null
                                    savedShellTab = MainTab.HOME.name
                                    savedLastBottomTab = MainTab.HOME.name
                                    viewModel.signOut()
                                },
                                onMarkDemoIntroSeen = viewModel::markDemoIntroSeen,
                                onLeaveDemo = {
                                    overlay = null
                                    savedShellTab = MainTab.HOME.name
                                    savedLastBottomTab = MainTab.HOME.name
                                    viewModel.leaveDemoSession()
                                },
                                onStartUpdateDownload = startSettingsDownloadWithNotificationPermission,
                            )
                        } else {
                            AtlasSplash(holdUntilReady = true)
                        }
                    }
                }
            }

            if (baseStage == RootStage.SHELL && activeUser != null && mobileOnboarding.status == "pending" && overlay == null) {
                AtlasMobileTourOverlay(
                    currentStep = mobileOnboarding.step,
                    onStep = viewModel::setMobileOnboardingStep,
                    onFinish = {
                        viewModel.finishMobileOnboarding()
                        requestedTab = MainTab.HOME.name
                    },
                )
            }

            // Full-screen overlay host layered above MainShell so opening License, Security,
            // About, Devices (QR), or Server Setup NEVER destroys MainShell's
            // active tab (e.g. Paramètres) or scroll position when tapping Retour / Back!
            var lastOverlay by remember { mutableStateOf<String?>(null) }
            if (overlay != null) {
                lastOverlay = overlay
            }
            val visibleOverlay = overlay ?: lastOverlay
            val overlaySidebarWidth = if (baseStage == RootStage.SHELL && activeUser != null) {
                TabletNavigationLayout.sidebarWidthDp(
                    windowWidthDp = LocalConfiguration.current.screenWidthDp,
                    collapsed = sidebarCollapsed,
                ).dp
            } else 0.dp
            AnimatedVisibility(
                visible = bootSplashFinished && onboardingDone && !loadingBackend && overlay != null,
                enter = slideInHorizontally(initialOffsetX = { it / 6 }) + fadeIn(),
                exit = slideOutHorizontally(targetOffsetX = { it / 6 }) + fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize().padding(start = overlaySidebarWidth),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    when (visibleOverlay) {
                        Overlay.SNAKE -> SnakeScreen(onClose = { showReconnectPrompt = false; overlay = null }, pausedByPrompt = showReconnectPrompt, isActive = overlay == Overlay.SNAKE)
                        Overlay.SERVER -> ServerSetupScreen(onClose = { overlay = null })

                        Overlay.QR_DEVICE -> QrDeviceScreen(
                            currentUser = activeUser,
                            mode = pendingQrMode,
                            initialToken = pendingQrToken,
                            onClose = {
                                overlay = null
                                pendingQrToken = null
                            },
                            onToast = showToast,
                        )

                        Overlay.LICENSE -> LicenseScreen(onBack = { overlay = null })

                        Overlay.SECURITY -> SecurityScreen(onBack = { overlay = null })

                        Overlay.ABOUT -> AboutScreen(onBack = { overlay = null })

                        Overlay.DEVELOPER -> DeveloperDiagnosticsScreen(
                            onBack = { overlay = null },
                            onToast = showToast,
                            appViewModel = viewModel,
                        )
                    }
                }
            }

            // Registered AFTER MainShell so system Back always dismisses any open overlay first
            // and returns directly to the exact underlying tab (such as Paramètres).
            BackHandler(enabled = overlay != null) {
                showReconnectPrompt = false
                overlay = null
                pendingQrToken = null
            }

            if (bootSplashFinished && onboardingDone && serverLoaded && !mandatoryBlocking) {
                val agentIsForeground = baseStage == RootStage.SHELL && overlay == null && savedShellTab == MainTab.AGENT.name
                val allowOptionalReleaseNotes = activeUser == null || (mobileWelcomeCompleted && mobileOnboarding.status != "pending")
                if (allowOptionalReleaseNotes && !agentIsForeground && (baseStage != RootStage.SHELL || overlay != null) &&
                    !(baseStage == RootStage.SHELL && savedShellTab == MainTab.SETTINGS.name) &&
                    !(baseStage == RootStage.LOGIN && overlay == null)
                ) {
                    UpdateMiniProgressBall(
                        state = updateState,
                        onClick = viewModel::showUpdateDownloadBanner,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(top = 12.dp, end = 14.dp),
                    )
                }
                if (allowOptionalReleaseNotes && !agentIsForeground && !(baseStage == RootStage.SHELL && savedShellTab == MainTab.SETTINGS.name)) AppUpdateBanner(
                    state = updateState,
                    onDownload = startDownloadWithNotificationPermission,
                    onInstall = triggerInstall,
                    onDismiss = viewModel::dismissUpdateBanner,
                    onHideDownload = {
                        viewModel.hideUpdateDownloadBanner()
                        showToast(
                            "Barre réduite à côté du profil — progression aussi visible dans Paramètres et Notifications.",
                        )
                    },
                    onOpenSettings = if (activeUser != null) {
                        {
                            overlay = null
                            requestedTab = MainTab.SETTINGS.name
                        }
                    } else {
                        null
                    },
                    belowTopBar = baseStage == RootStage.SHELL || overlay != null,
                    modifier = if (LocalConfiguration.current.screenWidthDp >= 600) {
                        Modifier.align(Alignment.TopEnd).widthIn(max = 420.dp)
                    } else {
                        Modifier.align(Alignment.TopCenter)
                    },
                )
            }

            LaunchedEffect(internetAvailable, baseStage, overlay) {
                if (internetAvailable == false && !offlineOfferShown && overlay == null &&
                    (baseStage == RootStage.LOGIN || baseStage == RootStage.SHELL)) {
                    offlineOfferShown = true
                    showOfflineOffer = true
                }
            }
            if (showOfflineOffer) {
                AlertDialog(
                    onDismissRequest = { showOfflineOffer = false },
                    title = { Text(atlasText("Pas de connexion Internet", "No internet connection", "لا يوجد اتصال بالإنترنت")) },
                    text = { Text(atlasText("Envie de jouer à Snake Atlas hors ligne ?", "Want to play Atlas Snake offline?", "هل تريد لعب ثعبان Atlas دون اتصال؟")) },
                    confirmButton = { TextButton(onClick = { showOfflineOffer = false; overlay = Overlay.SNAKE }) { Text(atlasText("Jouer", "Play", "العب")) } },
                    dismissButton = { TextButton(onClick = { showOfflineOffer = false }) { Text(atlasText("Pas maintenant", "Not now", "ليس الآن")) } },
                )
            }
            if (showReconnectPrompt && overlay == Overlay.SNAKE) {
                AlertDialog(
                    onDismissRequest = { showReconnectPrompt = false },
                    title = { Text(atlasText("Connexion rétablie", "Connection restored", "تم استعادة الاتصال")) },
                    text = { Text(atlasText("Voulez-vous continuer à jouer ?", "Would you like to keep playing?", "هل تريد متابعة اللعب؟")) },
                    confirmButton = { TextButton(onClick = { showReconnectPrompt = false }) { Text(atlasText("Continuer", "Keep playing", "متابعة اللعب")) } },
                    dismissButton = { TextButton(onClick = { showReconnectPrompt = false; overlay = null }) { Text(atlasText("Retour à Atlas", "Return to Atlas", "العودة إلى Atlas")) } },
                )
            }

            if (activeUser != null) deviceUnlockSetupRequest?.let { request ->
                val authActivity = context.findActivity() as? FragmentActivity
                val localAuthAvailable = authActivity?.let { DeviceUnlockAuthenticator.isAvailable(it) } == true
                val unavailableOptInMessage = atlasText("La connexion biométrique rapide nécessite Android 11 ou une version ultérieure et une biométrie forte. Utilisez votre mot de passe.", "Quick biometric sign-in requires Android 11 or newer and an enrolled strong biometric. Use your account password instead.", "يتطلب تسجيل الدخول السريع بالبصمة Android 11 أو أحدث وبصمة قوية مسجلة. استخدم كلمة مرور حسابك بدلاً من ذلك.")
                val deviceUnlockAuthTitle = atlasText("Activer la connexion biométrique Atlas", "Enable Atlas biometric sign-in", "تفعيل تسجيل الدخول ببصمة Atlas")
                val deviceUnlockAuthSubtitle = atlasText("Confirmez avec votre biométrie forte.", "Confirm with your strong biometric.", "أكد هويتك ببصمة قوية.")
                val deviceUnlockAuthNegativeButton = atlasText("Annuler", "Cancel", "إلغاء")
                val deviceUnlockEnabledMessage = atlasText("Connexion biométrique activée.", "Biometric sign-in enabled.", "تم تفعيل تسجيل الدخول بالبصمة.")
                val deviceUnlockFailureMessage = atlasText("La connexion biométrique nécessite Android 11 ou une version ultérieure et une biométrie forte. Utilisez votre mot de passe.", "Biometric sign-in requires Android 11 or newer and a strong biometric. Use your password instead.", "يتطلب تسجيل الدخول بالبصمة Android 11 أو أحدث وبصمة قوية. استخدم كلمة مرورك بدلاً من ذلك.")
                AlertDialog(
                    onDismissRequest = {
                        viewModel.setSavedAccountDeviceUnlock(request.serverUrl, request.username, false)
                        deviceUnlockSetupRequest = null
                    },
                    title = {
                        Text(atlasText(
                            "Activer la connexion biométrique pour ce compte ?",
                            "Enable biometric sign-in for this account?",
                            "هل تريد تفعيل تسجيل الدخول بالبصمة لهذا الحساب؟",
                        ))
                    },
                    text = {
                        Text(if (localAuthAvailable) {
                            atlasText(
                                "Sur Android 11 ou une version ultérieure, utilisez une biométrie forte pour ouvrir votre session Atlas enregistrée. Le serveur la vérifiera à chaque connexion.",
                                "On Android 11 or newer, use a strong biometric to unlock your saved Atlas session. Atlas will verify the session with the server each time.",
                                "على Android 11 أو أحدث، استخدم بصمة قوية لفتح جلسة Atlas المحفوظة. سيتحقق Atlas من الجلسة مع الخادم في كل مرة.",
                            )
                        } else {
                            atlasText(
                                "La connexion biométrique nécessite Android 11 ou une version ultérieure et une biométrie forte. Vous pouvez continuer avec le mot de passe de votre compte.",
                                "Biometric sign-in requires Android 11 or newer and an enrolled strong biometric. You can continue with your account password.",
                                "يتطلب تسجيل الدخول بالبصمة Android 11 أو أحدث وبصمة قوية مسجلة. يمكنك المتابعة باستخدام كلمة مرور حسابك.",
                            )
                        })
                    },
                    confirmButton = {
                        if (localAuthAvailable) {
                            Button(onClick = {
                                deviceUnlockSetupRequest = null
                                viewModel.setSavedAccountDeviceUnlock(request.serverUrl, request.username, false)
                                val activity = authActivity
                                val savedAccount = allSavedAccounts.firstOrNull {
                                    it.serverUrl.equals(request.serverUrl, ignoreCase = true) &&
                                        it.username.equals(request.username, ignoreCase = true)
                                }
                                if (activity == null || savedAccount == null) {
                                    showToast(unavailableOptInMessage)
                                } else {
                                    DeviceUnlockAuthenticator.authenticate(
                                        activity,
                                        savedAccount.serverUrl,
                                        savedAccount.username,
                                        savedAccount.tokenCipher,
                                        deviceUnlockAuthTitle,
                                        deviceUnlockAuthSubtitle,
                                        deviceUnlockAuthNegativeButton,
                                    ) { result ->
                                        when {
                                            result.outcome == DeviceUnlockAuthenticator.Outcome.AUTHENTICATED &&
                                                !result.protectedTokenCipher.isNullOrBlank() -> {
                                                viewModel.setSavedAccountDeviceUnlock(
                                                    request.serverUrl,
                                                    request.username,
                                                    true,
                                                    result.protectedTokenCipher,
                                                )
                                                showToast(deviceUnlockEnabledMessage)
                                            }
                                            result.outcome == DeviceUnlockAuthenticator.Outcome.CANCELED -> Unit
                                            else -> {
                                                viewModel.setSavedAccountDeviceUnlock(request.serverUrl, request.username, false)
                                                showToast(deviceUnlockFailureMessage)
                                            }
                                        }
                                    }
                                }
                            }) { Text(atlasText("Activer", "Enable", "تفعيل")) }
                        } else {
                            Button(onClick = {
                                viewModel.setSavedAccountDeviceUnlock(request.serverUrl, request.username, false)
                                deviceUnlockSetupRequest = null
                                runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
                            }) { Text(atlasText("Paramètres Android", "Android settings", "إعدادات Android")) }
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            viewModel.setSavedAccountDeviceUnlock(request.serverUrl, request.username, false)
                            deviceUnlockSetupRequest = null
                        }) { Text(atlasText("Plus tard", "Not now", "لاحقاً")) }
                    },
                )
            }
        }
    }

}

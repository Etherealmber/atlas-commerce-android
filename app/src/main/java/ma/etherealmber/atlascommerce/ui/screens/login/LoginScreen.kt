package ma.etherealmber.atlascommerce.ui.screens.login

import android.view.WindowManager
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import ma.etherealmber.atlascommerce.ui.icons.AtlasIcons as Icons
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import ma.etherealmber.atlascommerce.core.AppDetails
import ma.etherealmber.atlascommerce.core.AppLanguage
import ma.etherealmber.atlascommerce.core.update.UpdateState
import ma.etherealmber.atlascommerce.core.persist.SavedAccountEntry
import ma.etherealmber.atlascommerce.data.model.DemoConfigDto
import ma.etherealmber.atlascommerce.ui.components.AtlasButton
import ma.etherealmber.atlascommerce.ui.components.LocalAtlasAnimationsEnabled
import ma.etherealmber.atlascommerce.ui.components.UpdateMiniProgressBall
import ma.etherealmber.atlascommerce.ui.components.AtlasEntrance
import ma.etherealmber.atlascommerce.ui.components.AtlasErrorCard
import ma.etherealmber.atlascommerce.ui.components.AtlasAnimatedBrand
import ma.etherealmber.atlascommerce.ui.components.AtlasTextField
import ma.etherealmber.atlascommerce.ui.i18n.LocalAtlasLanguage
import ma.etherealmber.atlascommerce.ui.i18n.LocalAtlasUsesSystemLanguage
import ma.etherealmber.atlascommerce.ui.i18n.LocalSetAtlasLanguage
import ma.etherealmber.atlascommerce.ui.i18n.LocalUseSystemAtlasLanguage
import ma.etherealmber.atlascommerce.ui.i18n.atlasText
import ma.etherealmber.atlascommerce.ui.util.findActivity
import ma.etherealmber.atlascommerce.ui.theme.LocalAtlasDarkTheme

@Composable
fun LoginScreen(
    onChangeServer: () -> Unit,
    onOpenQrDevice: () -> Unit = {},
    onUnlockSavedAccount: (SavedAccountEntry, (String) -> Unit) -> Unit = { _, _ -> },
    onOpenAbout: () -> Unit = {},
    onToast: (String) -> Unit = {},
    updateState: UpdateState = UpdateState.Idle,
    onShowUpdateProgress: () -> Unit = {},
    captureProtectionAllowed: Boolean = true,
    deviceUnlockAvailable: Boolean = false,
    viewModel: LoginViewModel = hiltViewModel(),
) {
    LoginScreenContent(
        onChangeServer,
        onOpenQrDevice,
        onUnlockSavedAccount,
        onOpenAbout,
        onToast,
        updateState,
        onShowUpdateProgress,
        viewModel,
        captureProtectionAllowed,
        deviceUnlockAvailable,
    )
}

@Composable
private fun LoginScreenContent(
    onChangeServer: () -> Unit,
    onOpenQrDevice: () -> Unit,
    onUnlockSavedAccount: (SavedAccountEntry, (String) -> Unit) -> Unit,
    onOpenAbout: () -> Unit,
    onToast: (String) -> Unit,
    updateState: UpdateState,
    onShowUpdateProgress: () -> Unit,
    viewModel: LoginViewModel,
    captureProtectionAllowed: Boolean,
    deviceUnlockAvailable: Boolean,
) {
    val motionEnabled = LocalAtlasAnimationsEnabled.current
    val loginPanelProgress = remember(motionEnabled) { Animatable(if (motionEnabled) 0f else 1f) }
    LaunchedEffect(motionEnabled) {
        if (motionEnabled) {
            delay(70)
            loginPanelProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 460, easing = FastOutSlowInEasing),
            )
        } else {
            loginPanelProgress.snapTo(1f)
        }
    }
    val loginPanelOffsetPx = with(LocalDensity.current) { 16.dp.toPx() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val savedAccounts by viewModel.savedAccounts.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var passwordRevealed by remember { mutableStateOf(false) }
    val protectScreenCapture = captureProtectionAllowed &&
        state.step == LoginViewModel.Step.CREDENTIALS &&
        state.password.isNotEmpty() &&
        passwordRevealed
    val secureWindow = remember(context) { context.findActivity()?.window }
    // Capture blocking is scoped to a non-empty, revealed password on the foreground login page.
    DisposableEffect(secureWindow, protectScreenCapture) {
        secureWindow?.let { window ->
            if (protectScreenCapture) {
                window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
        onDispose { secureWindow?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    val language = LocalAtlasLanguage.current
    val setLanguage = LocalSetAtlasLanguage.current
    val followsSystemLanguage = LocalAtlasUsesSystemLanguage.current
    val useSystemLanguage = LocalUseSystemAtlasLanguage.current
    var accountPromptHandled by remember { mutableStateOf(false) }
    var useAnotherAccount by remember { mutableStateOf(false) }
    var accountPickerOpen by remember { mutableStateOf(false) }
    var languageDialogOpen by remember { mutableStateOf(false) }
    var helpServicesOpen by remember { mutableStateOf(false) }
    var helpTopic by remember { mutableStateOf<LoginHelpTopic?>(null) }
    var recoveryDialogOpen by remember { mutableStateOf(false) }

    LaunchedEffect(savedAccounts, state.step) {
        if (accountPromptHandled) return@LaunchedEffect
        if (state.step != LoginViewModel.Step.CREDENTIALS) {
            accountPromptHandled = true
            return@LaunchedEffect
        }
        if (savedAccounts.isNotEmpty()) {
            val savedAccount = savedAccounts.firstOrNull { deviceUnlockAvailable && it.canUseDeviceUnlock }
                ?: savedAccounts.first()
            viewModel.onUsernameChange(savedAccount.username)
            accountPromptHandled = true
        } else {
            delay(1_500)
            if (savedAccounts.isEmpty()) accountPromptHandled = true
        }
    }

    val rememberedAccount = savedAccounts.firstOrNull { it.username.equals(state.username, ignoreCase = true) }
        ?.takeUnless { useAnotherAccount }
    val selectedUnlockAccount = savedAccounts.firstOrNull {
        deviceUnlockAvailable && it.canUseDeviceUnlock && it.username.equals(state.username, ignoreCase = true)
    }
    fun useDifferentAccount() {
        accountPickerOpen = false
        accountPromptHandled = true
        useAnotherAccount = true
        viewModel.onUsernameChange("")
        viewModel.onPasswordChange("")
    }

    fun switchAccount() {
        viewModel.backToCredentials()
        if (savedAccounts.isEmpty()) useDifferentAccount() else accountPickerOpen = true
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                listOf(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.surface),
            ),
        ),
        contentAlignment = Alignment.TopCenter,
    ) {
        val tabletLayout = maxWidth >= 600.dp
        val loginLockupHeight = if (maxWidth < 420.dp) 56.dp else 72.dp
        val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        val compact = maxWidth < 600.dp || maxHeight < 640.dp || keyboardVisible
        val heroHeight = when {
            keyboardVisible || maxHeight < 640.dp -> 56.dp
            tabletLayout -> 88.dp
            else -> 64.dp
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = if (tabletLayout) 640.dp else 520.dp)
                .fillMaxWidth()
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LoginAtlasHero(
                tabletLayout = tabletLayout,
                updateState = updateState,
                onShowUpdateProgress = onShowUpdateProgress,
                onOpenHelpServices = { helpServicesOpen = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (motionEnabled) Modifier.animateContentSize() else Modifier)
                    .height(heroHeight),
            )

            val tabletCardDark = tabletLayout && LocalAtlasDarkTheme.current
            val tabletCard = if (tabletCardDark) Color(0xFF18181B) else MaterialTheme.colorScheme.surface
            val loginCardScheme = if (tabletCardDark) {
                MaterialTheme.colorScheme.copy(
                    background = tabletCard,
                    surface = tabletCard,
                    surfaceVariant = Color(0xFF27272A),
                    primary = Color(0xFFF4F4F5),
                    onPrimary = Color(0xFF0A0A0A),
                    primaryContainer = Color(0xFF27272A),
                    onPrimaryContainer = Color.White,
                    onBackground = Color.White,
                    onSurface = Color.White,
                    onSurfaceVariant = Color(0xFFD4D4D8),
                    outlineVariant = Color(0xFF3F3F46),
                )
            } else MaterialTheme.colorScheme
            MaterialTheme(
                colorScheme = loginCardScheme,
                typography = MaterialTheme.typography,
                shapes = MaterialTheme.shapes,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = if (compact) 12.dp else if (tabletLayout) 24.dp else 18.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(if (tabletLayout) tabletCard else MaterialTheme.colorScheme.surface)
                        .border(
                            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f)),
                            RoundedCornerShape(28.dp),
                        )
                        .graphicsLayer {
                            val progress = loginPanelProgress.value
                            alpha = progress
                            translationY = (1f - progress) * loginPanelOffsetPx
                            scaleX = 0.985f + 0.015f * progress
                            scaleY = 0.985f + 0.015f * progress
                        }
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = if (compact) 20.dp else if (tabletLayout) 40.dp else 28.dp, vertical = if (tabletLayout && !compact) 28.dp else 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (tabletLayout) {
                        AtlasAnimatedBrand(
                            height = loginLockupHeight,
                            tint = MaterialTheme.colorScheme.onSurface,
                            onClick = {},
                        )
                        Spacer(Modifier.height(if (compact) 8.dp else 14.dp))
                    }
                val welcomeTitle = when {
                    state.step == LoginViewModel.Step.OTP -> atlasText("Vérification", "Verification", "التحقق")
                    rememberedAccount != null -> atlasText("Bon retour", "Welcome back", "مرحباً بعودتك")
                    else -> atlasText("Bienvenue", "Welcome", "مرحبًا")
                }
                AtlasEntrance(delayMillis = 80, offsetY = 16.dp) {
                    Text(
                        text = welcomeTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(5.dp))
                AtlasEntrance(delayMillis = 150, offsetY = 10.dp) {
                    Text(
                        text = if (state.step == LoginViewModel.Step.CREDENTIALS) {
                            if (rememberedAccount != null) {
                                atlasText("Compte conservé sur cet appareil — connectez-vous pour continuer.", "Your account is saved on this device — sign in again to continue.", "حسابك محفوظ على هذا الجهاز — سجّل الدخول مجدداً للمتابعة.")
                            } else {
                                atlasText("Connectez-vous à votre espace Atlas Commerce.", "Sign in to your Atlas Commerce workspace.", "سجّل الدخول إلى مساحة Atlas Commerce الخاصة بك.")
                            }
                        } else {
                            atlasText("Confirmez votre identité pour continuer.", "Verify your identity to continue.", "أكّد هويتك للمتابعة.")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }

                if (state.step == LoginViewModel.Step.CREDENTIALS) {
                    TextButton(
                        onClick = { switchAccount() },
                        enabled = !state.loading,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
                    ) {
                        Text(atlasText("Se connecter avec un autre compte", "Sign in with another account", "تسجيل الدخول بحساب آخر"))
                    }
                    Spacer(Modifier.height(if (compact) 6.dp else 10.dp))
                    CredentialsForm(
                        state = state,
                        showUsernameField = rememberedAccount == null || useAnotherAccount,
                        onUsername = viewModel::onUsernameChange,
                        onPassword = viewModel::onPasswordChange,
                        onSubmit = viewModel::submit,
                        onDismissError = viewModel::dismissError,
                        onChangeServer = onChangeServer,
                        onPasswordVisibilityChange = { passwordRevealed = it },
                        compact = compact,
                        demoConfig = state.demoConfig,
                        showDemoCard = selectedUnlockAccount == null,
                        onFillDemo = viewModel::fillDemoCredentials,
                    )
                    TextButton(
                        onClick = { recoveryDialogOpen = true },
                        enabled = !state.loading,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(atlasText("Nom d'utilisateur ou mot de passe oublié ?", "Forgot username or password?", "هل نسيت اسم المستخدم أو كلمة المرور؟"))
                    }

                    selectedUnlockAccount?.let { savedAccount ->
                        Spacer(Modifier.height(if (compact) 2.dp else 6.dp))
                        BiometricUnlockAction(
                            enabled = !state.loading,
                            onClick = {
                                useAnotherAccount = false
                                viewModel.onUsernameChange(savedAccount.username)
                                viewModel.onPasswordChange("")
                                onUnlockSavedAccount(savedAccount) { authenticatedToken ->
                                    viewModel.signInWithSavedAccount(savedAccount, authenticatedToken)
                                }
                            },
                        )
                    }
                } else {
                    OtpForm(
                        state = state,
                        onOtp = viewModel::onOtpChange,
                        onResend = viewModel::resendCode,
                        onBack = { switchAccount() },
                        onDismissError = viewModel::dismissError,
                        onChangeServer = onChangeServer,
                        onRetryOtp = viewModel::submit,
                    )
                }

                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = atlasText("Session chiffrée · ${AppDetails.VERSION_NAME}", "Encrypted session · ${AppDetails.VERSION_NAME}", "جلسة مشفّرة · ${AppDetails.VERSION_NAME}"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                }
            }
        }

        if (helpServicesOpen) {
            LoginHelpServicesSheet(
                onDismiss = { helpServicesOpen = false },
                onHelp = { helpServicesOpen = false; helpTopic = LoginHelpTopic.HELP },
                onContacts = { helpServicesOpen = false; helpTopic = LoginHelpTopic.CONTACTS },
                onAbout = { helpServicesOpen = false; onOpenAbout() },
                onLanguages = { helpServicesOpen = false; languageDialogOpen = true },
                onServers = { helpServicesOpen = false; onChangeServer() },
                onQr = { helpServicesOpen = false; onOpenQrDevice() },
            )
        }

        if (languageDialogOpen) {
            LoginLanguageDialog(
                language = language,
                followsSystem = followsSystemLanguage,
                onChooseSystem = { languageDialogOpen = false; useSystemLanguage() },
                onChooseLanguage = { selected -> languageDialogOpen = false; setLanguage(selected) },
                onDismiss = { languageDialogOpen = false },
            )
        }
        if (accountPickerOpen) {
            SavedAccountPickerDialog(
                accounts = savedAccounts,
                onSelect = { account ->
                    accountPickerOpen = false
                    useAnotherAccount = false
                    viewModel.onUsernameChange(account.username)
                    viewModel.onPasswordChange("")
                    accountPromptHandled = true
                },
                onDifferentAccount = ::useDifferentAccount,
                onDismiss = { accountPickerOpen = false },
            )
        }
        helpTopic?.let { topic ->
            LoginHelpInfoDialog(topic = topic, onDismiss = { helpTopic = null })
        }
        if (recoveryDialogOpen) {
            LoginHelpInfoDialog(topic = LoginHelpTopic.RECOVERY, onDismiss = { recoveryDialogOpen = false })
        }
    }
}

@Composable
private fun LoginAtlasHero(
    tabletLayout: Boolean,
    updateState: UpdateState,
    onShowUpdateProgress: () -> Unit,
    onOpenHelpServices: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalAtlasDarkTheme.current
    Row(
        modifier = modifier
            .background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.surface)))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            UpdateMiniProgressBall(state = updateState, onClick = onShowUpdateProgress)
        }
        Spacer(Modifier.weight(1f))
        if (!tabletLayout) {
            AtlasAnimatedBrand(
                modifier = Modifier.widthIn(max = 185.dp),
                height = 54.dp,
                tint = if (dark) Color.White else Color(0xFF0F1115),
                onClick = {},
            )
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onOpenHelpServices, modifier = Modifier.size(48.dp)) {
            Icon(
                Icons.Outlined.MoreVert,
                contentDescription = atlasText("Aide et services", "Help and services", "المساعدة والخدمات"),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

private enum class LoginHelpTopic { HELP, CONTACTS, RECOVERY }

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun LoginHelpServicesSheet(
    onDismiss: () -> Unit,
    onHelp: () -> Unit,
    onContacts: () -> Unit,
    onAbout: () -> Unit,
    onLanguages: () -> Unit,
    onServers: () -> Unit,
    onQr: () -> Unit,
) {
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = {
            Box(
                Modifier.padding(top = 12.dp).size(width = 38.dp, height = 4.dp)
                    .clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.outline),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        atlasText("Aide et services", "Help & services", "المساعدة والخدمات"),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        atlasText("Accès rapide à l'assistance et aux réglages Atlas.", "Quick access to Atlas help and settings.", "وصول سريع إلى المساعدة وإعدادات Atlas."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = atlasText("Fermer", "Close", "إغلاق"))
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                LoginServiceItem(Icons.Outlined.HelpOutline, atlasText("Aide / FAQ", "Help / FAQ", "المساعدة / الأسئلة الشائعة"), onHelp, Modifier.weight(1f))
                LoginServiceItem(Icons.Outlined.AlternateEmail, atlasText("Contacts", "Contacts", "جهات الاتصال"), onContacts, Modifier.weight(1f))
                LoginServiceItem(Icons.Outlined.Info, atlasText("À propos", "About", "حول التطبيق"), onAbout, Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                LoginServiceItem(Icons.Outlined.Language, atlasText("Langues", "Languages", "اللغات"), onLanguages, Modifier.weight(1f))
                LoginServiceItem(Icons.Outlined.Dns, atlasText("Serveurs", "Servers", "الخوادم"), onServers, Modifier.weight(1f))
                LoginServiceItem(Icons.Outlined.QrCode2, atlasText("Connexion QR", "QR sign-in", "تسجيل الدخول عبر QR"), onQr, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun LoginServiceItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.clickable(onClick = onClick).padding(horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = androidx.compose.foundation.shape.CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.size(64.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SavedAccountPickerDialog(
    accounts: List<SavedAccountEntry>,
    onSelect: (SavedAccountEntry) -> Unit,
    onDifferentAccount: () -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(atlasText("Changer de compte", "Switch account", "تغيير الحساب")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                accounts.forEach { account ->
                    Surface(
                        onClick = { onSelect(account) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(account.displayName.ifBlank { account.username }, fontWeight = FontWeight.SemiBold)
                            if (account.displayName.isNotBlank()) {
                                Text(account.username, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDifferentAccount) {
                Text(atlasText("Utiliser un autre compte", "Use a different account", "استخدام حساب آخر"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(atlasText("Annuler", "Cancel", "إلغاء")) } },
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun LoginHelpInfoDialog(topic: LoginHelpTopic, onDismiss: () -> Unit) {
    val title: String
    val message: String
    when (topic) {
        LoginHelpTopic.HELP -> {
            title = atlasText("Aide et FAQ", "Help & FAQ", "المساعدة والأسئلة الشائعة")
            message = atlasText(
                "Vérifiez le serveur sélectionné et votre connexion. Pour récupérer un accès, contactez l'administrateur de votre espace Atlas Commerce.",
                "Check the selected server and your connection. To recover access, contact your Atlas Commerce workspace administrator.",
                "تحقق من الخادم المحدد واتصالك. لاستعادة الوصول، تواصل مع مسؤول مساحة Atlas Commerce.",
            )
        }
        LoginHelpTopic.CONTACTS -> {
            title = atlasText("Contacts", "Contacts", "جهات الاتصال")
            message = atlasText(
                "Pour confirmer votre nom d'utilisateur ou réinitialiser votre mot de passe, contactez l'administrateur de votre organisation.",
                "To confirm your username or reset your password, contact your organization administrator.",
                "لتأكيد اسم المستخدم أو إعادة تعيين كلمة المرور، تواصل مع مسؤول مؤسستك.",
            )
        }
        LoginHelpTopic.RECOVERY -> {
            title = atlasText("Récupérer l'accès", "Recover account access", "استعادة الوصول إلى الحساب")
            message = atlasText(
                "Demandez à l'administrateur de votre espace de confirmer votre nom d'utilisateur ou de réinitialiser votre mot de passe. Atlas ne peut pas réinitialiser le mot de passe depuis cet écran. Après une connexion valide, un code de vérification peut être envoyé par e-mail.",
                "Ask your workspace administrator to confirm your username or reset your password. Atlas cannot reset it from this screen. After a valid sign-in, a verification code may be sent by email.",
                "اطلب من مسؤول مساحة العمل تأكيد اسم المستخدم أو إعادة تعيين كلمة المرور. لا يمكن لـ Atlas إعادة تعيينها من هذه الشاشة. بعد تسجيل دخول صحيح، قد يُرسل رمز تحقق عبر البريد الإلكتروني.",
            )
        }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(atlasText("Compris", "Got it", "حسنًا")) }
        },
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun BiometricUnlockAction(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = androidx.compose.foundation.shape.CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.size(62.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Icons.Outlined.Fingerprint,
                contentDescription = atlasText("Déverrouiller par biométrie", "Unlock with biometrics", "إلغاء القفل بالبصمة"),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

@Composable
private fun LoginLanguageDialog(
    language: AppLanguage,
    followsSystem: Boolean,
    onChooseSystem: () -> Unit,
    onChooseLanguage: (AppLanguage) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedLanguage by remember(language, followsSystem) {
        mutableStateOf(if (followsSystem) null else language)
    }
    val selectionChanged = if (selectedLanguage == null) {
        !followsSystem
    } else {
        followsSystem || selectedLanguage != language
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().widthIn(max = 390.dp).padding(horizontal = 20.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
            shadowElevation = 20.dp,
        ) {
            Column(Modifier.padding(horizontal = 22.dp, vertical = 20.dp)) {
                Text(
                    text = atlasText("Choisir la langue", "Choose language", "اختيار اللغة"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = atlasText("Traduisez Atlas dans votre langue", "Translate Atlas into your language", "ترجم Atlas إلى لغتك"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))

                LanguageChoiceRow(
                    title = atlasText("Suivre la langue du téléphone", "Follow phone language", "اتباع لغة الهاتف"),
                    subtitle = AppLanguage.fromSystemLocale().nativeLabel,
                    flag = "⚙️",
                    selected = selectedLanguage == null,
                    onClick = { selectedLanguage = null },
                )
                Spacer(Modifier.height(6.dp))
                AppLanguage.entries.forEach { option ->
                    val flag = when (option) {
                        AppLanguage.ARABIC -> "🇲🇦"
                        AppLanguage.FRENCH -> "🇫🇷"
                        AppLanguage.ENGLISH -> "🇬🇧"
                    }
                    LanguageChoiceRow(
                        title = option.nativeLabel,
                        flag = flag,
                        selected = selectedLanguage == option,
                        onClick = { selectedLanguage = option },
                    )
                    Spacer(Modifier.height(6.dp))
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(atlasText("Annuler", "Cancel", "إلغاء"))
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val choice = selectedLanguage
                            if (choice == null) onChooseSystem() else onChooseLanguage(choice)
                        },
                        enabled = selectionChanged,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Text(atlasText("Valider", "Apply", "تأكيد"))
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageChoiceRow(
    title: String,
    flag: String,
    selected: Boolean,
    onClick: () -> Unit,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(flag, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        RadioButton(selected = selected, onClick = onClick)
    }
}

@Composable
private fun CredentialsForm(
    state: LoginViewModel.UiState,
    showUsernameField: Boolean,
    onUsername: (String) -> Unit,
    onPassword: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismissError: () -> Unit,
    onChangeServer: () -> Unit,
    onPasswordVisibilityChange: (Boolean) -> Unit,
    compact: Boolean,
    demoConfig: DemoConfigDto?,
    showDemoCard: Boolean,
    onFillDemo: () -> Unit,
) {
    val dark = LocalAtlasDarkTheme.current
    val loginTextColor = if (dark) Color(0xFFE4E4E7) else Color(0xFF0A0A0A)
    val loginFieldColor = if (dark) Color(0xFF202024) else Color.White
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = if (showUsernameField) {
                atlasText("Identifiant et mot de passe", "Username and password", "اسم المستخدم وكلمة المرور")
            } else {
                atlasText("Mot de passe", "Password", "كلمة المرور")
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = if (showUsernameField) {
                atlasText("Utilisez les identifiants de votre espace Atlas.", "Use the credentials for your Atlas workspace.", "استخدم بيانات اعتماد مساحة Atlas الخاصة بك.")
            } else {
                atlasText("Saisissez le mot de passe de ce compte.", "Enter this account's password.", "أدخل كلمة مرور هذا الحساب.")
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(if (compact) 8.dp else 14.dp))
        LoginInlineError(
            state = state,
            onDismiss = onDismissError,
            onChangeServer = onChangeServer,
            onRetrySignIn = onSubmit,
        )
        if (showDemoCard && state.step == LoginViewModel.Step.CREDENTIALS) {
            if (demoConfig?.enabled == true) {
                DemoAccessCard(config = demoConfig, dark = dark, onFill = onFillDemo)
                Spacer(Modifier.height(10.dp))
            } else if (state.demoConfigChecked) {
                Text(
                    text = if (state.demoConfigRequestFailed) {
                        atlasText(
                            "Impossible de vérifier le mode démo sur le serveur sélectionné. Vérifiez son adresse et sa connexion.",
                            "Could not check demo access on the selected server. Check its address and connection.",
                            "تعذر التحقق من الوضع التجريبي على الخادم المحدد. تحقق من عنوانه والاتصال.",
                        )
                    } else {
                        atlasText(
                            "Le mode démo n’est pas activé sur le serveur sélectionné.",
                            "Demo access is not enabled on the selected server.",
                            "الوضع التجريبي غير مفعّل على الخادم المحدد.",
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
            }
        }
        if (showUsernameField) {
            AtlasTextField(
                value = state.username,
                onValueChange = onUsername,
                label = atlasText("Identifiant", "Username", "اسم المستخدم"),
                leadingIcon = Icons.Outlined.Person,
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Next,
                enabled = !state.loading,
                inputTextColor = loginTextColor,
                fieldContainerColor = loginFieldColor,
            )
            Spacer(Modifier.height(if (compact) 6.dp else 10.dp))
        }
        AtlasTextField(
            value = state.password,
            onValueChange = onPassword,
            label = atlasText("Mot de passe", "Password", "كلمة المرور"),
            leadingIcon = Icons.Outlined.Lock,
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
            isPassword = true,
            enabled = !state.loading,
            onDone = onSubmit,
            onPasswordVisibilityChange = onPasswordVisibilityChange,
            inputTextColor = loginTextColor,
            fieldContainerColor = loginFieldColor,
        )
        Spacer(Modifier.height(if (compact) 8.dp else 12.dp))
        LoginPrimaryButton(
            onClick = onSubmit,
            enabled = state.canSubmit,
            loading = state.loading,
            dark = dark,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(if (compact) 4.dp else 10.dp))
    }
}

@Composable
private fun DemoAccessCard(config: DemoConfigDto, dark: Boolean, onFill: () -> Unit) {
    val normalText = if (dark) Color(0xFFD4D4D8) else Color(0xFF3F3F46)
    val accent = Color(0xFFF97316)
    val highlighted = config.highlight || config.realPasswordConfigured == false
    val background = if (highlighted) accent.copy(alpha = 0.10f) else {
        (if (dark) Color(0xFFFAFAFA) else Color(0xFF0A0A0A)).copy(alpha = if (dark) 0.04f else 0.03f)
    }
    val borderColor = if (highlighted) accent.copy(alpha = 0.55f) else {
        (if (dark) Color(0xFFFAFAFA) else Color(0xFF0A0A0A)).copy(alpha = if (dark) 0.22f else 0.18f)
    }
    val interactions = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .then(if (highlighted) Modifier.border(1.dp, borderColor, RoundedCornerShape(12.dp)) else Modifier.drawBehind {
                drawRoundRect(
                    color = borderColor,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        1.dp.toPx(),
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
                    ),
                )
            })
            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = atlasText("Essayer sans compte", "Try without an account", "جرّب دون حساب"),
                color = normalText,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelLarge,
            )
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(atlasText("Identifiant", "Username", "اسم المستخدم"), color = normalText, style = MaterialTheme.typography.labelSmall)
                DemoCredentialChip(config.username, normalText)
                Text("·", color = normalText, style = MaterialTheme.typography.labelSmall)
                Text(atlasText("mot de passe", "password", "كلمة المرور"), color = normalText, style = MaterialTheme.typography.labelSmall)
                DemoCredentialChip(config.password, normalText)
            }
            Text(
                text = atlasText(
                    "${config.minutes} min de test toutes les ${config.windowHours} h, sur une base fictive réinitialisée ensuite.",
                    "${config.minutes} min every ${config.windowHours} h on a fictitious database that resets afterward.",
                    "${config.minutes} دقيقة كل ${config.windowHours} ساعة على قاعدة بيانات تجريبية تُعاد تهيئتها لاحقاً.",
                ),
                color = normalText,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(if (pressed) normalText.copy(alpha = 0.10f) else Color.Transparent)
                .border(1.dp, normalText.copy(alpha = 0.25f), androidx.compose.foundation.shape.CircleShape)
                .clickable(interactionSource = interactions, indication = null, onClick = onFill)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(atlasText("Remplir", "Fill", "املأ"), color = normalText, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun DemoCredentialChip(value: String, color: Color) {
    Surface(color = color.copy(alpha = 0.09f), shape = RoundedCornerShape(5.dp)) {
        Text(
            text = value,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
            color = color,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
        )
    }
}

@Composable
private fun LoginPrimaryButton(
    onClick: () -> Unit,
    enabled: Boolean,
    loading: Boolean,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val normal = if (dark) Color(0xFFFAFAFA) else Color(0xFF0A0A0A)
    val foreground = if (dark) Color(0xFF0A0A0A) else Color(0xFFFAFAFA)
    val pressedContainer = if (dark) Color(0xFFD4D4D8) else Color(0xFF27272A)
    val disabledContainer = (if (dark) Color(0xFFD4D4D8) else Color(0xFF3F3F46)).copy(alpha = if (dark) 0.60f else 0.70f)
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed && enabled && !loading) 0.98f else 1f,
        animationSpec = androidx.compose.animation.core.tween(100),
        label = "login-primary-press",
    )
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        interactionSource = source,
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale },
        shape = androidx.compose.foundation.shape.CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (pressed && enabled && !loading) pressedContainer else normal,
            contentColor = foreground,
            disabledContainerColor = if (loading) normal else disabledContainer,
            disabledContentColor = foreground,
        ),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    ) {
        if (loading) {
            androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), color = foreground, strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
        }
        Text(atlasText("Se connecter", "Sign in", "تسجيل الدخول"), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun OtpForm(
    state: LoginViewModel.UiState,
    onOtp: (String) -> Unit,
    onResend: () -> Unit,
    onBack: () -> Unit,
    onDismissError: () -> Unit,
    onChangeServer: () -> Unit,
    onRetryOtp: () -> Unit,
) {
    val shake = remember { Animatable(0f) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val inputDescription = atlasText("Code de vérification à six chiffres", "Six-digit verification code", "رمز تحقق مكوّن من ستة أرقام")

    LaunchedEffect(state.loading) {
        if (state.loading) {
            keyboardController?.hide()
        } else {
            withFrameNanos { }
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    LaunchedEffect(state.error) {
        if (!state.error.isNullOrBlank()) {
            repeat(2) {
                shake.animateTo(-8f, tween(45))
                shake.animateTo(8f, tween(45))
            }
            shake.animateTo(0f, tween(45))
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Text(
            text = atlasText("Saisissez le code à 6 chiffres envoyé par e-mail.", "Enter the six-digit code sent by email.", "أدخل الرمز المكوّن من ستة أرقام المرسل عبر البريد الإلكتروني."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        BasicTextField(
            value = state.otp,
            onValueChange = onOtp,
            modifier = Modifier
                .focusRequester(focusRequester)
                .fillMaxWidth()
                .height(56.dp)
                .offset(x = shake.value.dp)
                .semantics { contentDescription = inputDescription },
            enabled = !state.loading,
            singleLine = true,
            textStyle = TextStyle(color = Color.Transparent, textAlign = TextAlign.Center),
            cursorBrush = SolidColor(Color.Transparent),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            // OTP is submitted automatically when six digits arrive. Done only hides the IME;
            // it must never activate one of the adjacent account/resend buttons.
            keyboardActions = KeyboardActions(onDone = { keyboardController?.hide() }),
            decorationBox = { innerTextField ->
                Box {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        repeat(6) { index ->
                            val digit = state.otp.getOrNull(index)?.toString().orEmpty()
                            val isCurrent = !state.loading && index == state.otp.length.coerceAtMost(5)
                            val cellBorder = when {
                                !state.error.isNullOrBlank() -> MaterialTheme.colorScheme.error
                                isCurrent -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.outlineVariant
                            }
                            Surface(
                                modifier = Modifier.weight(1f).height(56.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(if (isCurrent) 2.dp else 1.dp, cellBorder),
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    if (digit.isNotEmpty()) {
                                        Text(
                                            digit,
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    } else if (isCurrent) {
                                        Box(
                                            Modifier.width(2.dp).height(22.dp)
                                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(1.dp)),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Box(Modifier.fillMaxSize().alpha(0f)) { innerTextField() }
                }
            },
        )
        LoginInlineError(state, onDismissError, onChangeServer, onRetryOtp)
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (state.loading) {
                atlasText("Vérification en cours…", "Verifying…", "جارٍ التحقق…")
            } else {
                atlasText(
                    "La vérification démarre automatiquement dès que les 6 chiffres sont saisis.",
                    "Verification starts automatically when all six digits are entered.",
                    "يبدأ التحقق تلقائياً بعد إدخال الأرقام الستة.",
                )
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = onBack, enabled = !state.loading) {
                Text(atlasText("Autre compte", "Use another account", "استخدام حساب آخر"))
            }
            TextButton(onClick = onResend, enabled = !state.loading) {
                Text(atlasText("Renvoyer le code", "Resend code", "إعادة إرسال الرمز"))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LoginInlineError(
    state: LoginViewModel.UiState,
    onDismiss: () -> Unit,
    onChangeServer: () -> Unit,
    onRetryOtp: (() -> Unit)? = null,
    onRetrySignIn: (() -> Unit)? = null,
) {
    val error = state.error?.takeIf { it.isNotBlank() }
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(error) {
        if (error != null) {
            withFrameNanos { }
            requester.bringIntoView()
        }
    }
    AnimatedVisibility(
        visible = error != null,
        enter = fadeIn() + slideInVertically { it / 4 },
        exit = fadeOut() + slideOutVertically { it / 4 },
        modifier = Modifier.bringIntoViewRequester(requester).semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        if (error != null) {
            Column {
                Spacer(Modifier.height(8.dp))
                AtlasErrorCard(
                    title = if (state.step == LoginViewModel.Step.OTP) atlasText("Code refusé", "Code rejected", "تم رفض الرمز") else atlasText("Connexion refusée", "Sign-in failed", "فشل تسجيل الدخول"),
                    message = localizedLoginMessage(error),
                    onDismiss = onDismiss,
                )
                if (error == AUTH_NETWORK_ERROR &&
                    state.step == LoginViewModel.Step.CREDENTIALS &&
                    onRetrySignIn != null
                ) {
                    TextButton(
                        onClick = onRetrySignIn,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(atlasText("Réessayer la connexion", "Retry sign-in", "إعادة محاولة تسجيل الدخول"))
                    }
                }
                if (error == AUTH_NETWORK_ERROR &&
                    state.step == LoginViewModel.Step.OTP &&
                    isValidOneTimeCode(state.otp) &&
                    onRetryOtp != null
                ) {
                    TextButton(
                        onClick = onRetryOtp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(atlasText("Réessayer le code", "Retry verification", "إعادة محاولة التحقق"))
                    }
                }
                if (error == AUTH_NETWORK_ERROR) {
                    TextButton(
                        onClick = onChangeServer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(atlasText("Tester ou changer de serveur", "Test or change server", "اختبار الخادم أو تغييره"))
                    }
                }
            }
        }
    }
}

@Composable
private fun localizedLoginMessage(message: String): String {
    val retryPrefix = "Trop de tentatives de connexion. Réessayez dans "
    if (message.startsWith(retryPrefix)) {
        val seconds = message.removePrefix(retryPrefix).removeSuffix(" s.")
        return atlasText(
            "Trop de tentatives de connexion. Réessayez dans $seconds s.",
            "Too many sign-in attempts. Try again in $seconds seconds.",
            "محاولات تسجيل دخول كثيرة. أعد المحاولة بعد $seconds ثانية.",
        )
    }
    return when (message) {
        "Trop de tentatives de connexion. Réessayez plus tard." ->
            atlasText(
                "Trop de tentatives de connexion. Réessayez plus tard.",
                "Too many sign-in attempts. Please try again later.",
                "محاولات تسجيل دخول كثيرة. يرجى المحاولة لاحقاً.",
            )
        "Le contrôle de connexion est temporairement indisponible. Réessayez plus tard." ->
            atlasText(
                "Le contrôle de connexion est temporairement indisponible. Réessayez plus tard.",
                "The sign-in security check is temporarily unavailable. Please try again later.",
                "فحص أمان تسجيل الدخول غير متاح مؤقتاً. يرجى المحاولة لاحقاً.",
            )
        "Saisissez votre identifiant et votre mot de passe." ->
        atlasText("Saisissez votre identifiant et votre mot de passe.", "Enter your username and password.", "أدخل اسم المستخدم وكلمة المرور.")
    "Saisissez les 6 chiffres du code reçu par e-mail.", "Saisissez le code reçu par e-mail.", "Saisissez le code complet reçu par e-mail." ->
        atlasText("Saisissez les 6 chiffres du code reçu par e-mail.", "Enter all six digits of the code sent by email.", "أدخل الأرقام الستة للرمز المرسل عبر البريد الإلكتروني.")
    "Identifiant ou mot de passe incorrect. Vérifiez votre saisie." ->
        atlasText("Identifiant ou mot de passe incorrect. Vérifiez votre saisie.", "Incorrect username or password. Check your entry.", "اسم المستخدم أو كلمة المرور غير صحيحة. تحقق من البيانات.")
    "Un administrateur doit réinitialiser votre mot de passe." ->
        atlasText("Un administrateur doit réinitialiser votre mot de passe.", "An administrator must reset your password.", "يجب على المسؤول إعادة تعيين كلمة المرور.")
    "Session expirée — reconnectez-vous avec votre mot de passe." ->
        atlasText("Session expirée — reconnectez-vous avec votre mot de passe.", "Saved session expired — sign in again with your password.", "انتهت الجلسة المحفوظة — سجّل الدخول مجدداً باستخدام كلمة المرور.")
    "Code invalide ou expiré. Vérifiez-le ou demandez-en un nouveau." ->
        atlasText("Code invalide ou expiré. Vérifiez-le ou demandez-en un nouveau.", "The code is invalid or expired. Check it or request a new one.", "الرمز غير صالح أو منتهي الصلاحية. تحقق منه أو اطلب رمزاً جديداً.")
    AUTH_NETWORK_ERROR ->
        atlasText(
            AUTH_NETWORK_ERROR,
            "The sign-in request could not reach the configured server. Retry sign-in; if it persists, test the address and device network. A server test checks /api/health, not the sign-in route.",
            "تعذّر وصول طلب تسجيل الدخول إلى الخادم المحدد. أعد المحاولة؛ وإذا استمرت المشكلة، اختبر العنوان وشبكة الجهاز. يفحص اختبار الخادم /api/health ولا يفحص مسار تسجيل الدخول.",
        )
    "Impossible de vérifier le certificat HTTPS du serveur. Vérifiez sa configuration HTTPS puis réessayez." ->
        atlasText(
            "Impossible de vérifier le certificat HTTPS du serveur. Vérifiez sa configuration HTTPS puis réessayez.",
            "The server's HTTPS certificate could not be verified. Check the server's HTTPS configuration, then try again.",
            "تعذّر التحقق من شهادة HTTPS للخادم. تحقق من إعداد HTTPS للخادم ثم أعد المحاولة.",
        )
    "Le serveur enregistré ne peut pas être utilisé dans cette version. Vérifiez son adresse HTTPS puis réessayez." ->
        atlasText(
            "Le serveur enregistré ne peut pas être utilisé dans cette version. Vérifiez son adresse HTTPS puis réessayez.",
            "This saved server cannot be used in this app version. Check that its address uses HTTPS, then try again.",
            "لا يمكن استخدام الخادم المحفوظ في هذا الإصدار. تحقق من أن عنوانه يستخدم HTTPS ثم أعد المحاولة.",
        )
    "Impossible de joindre ce serveur. Vérifiez votre connexion puis réessayez." ->
        atlasText("Impossible de joindre ce serveur. Vérifiez votre connexion puis réessayez.", "Couldn't reach this server. Check your connection and try again.", "تعذّر الاتصال بهذا الخادم. تحقق من اتصالك وحاول مجدداً.")
    "Une mise à jour est nécessaire pour continuer." ->
        atlasText("Une mise à jour est nécessaire pour continuer.", "An update is required to continue.", "يلزم تحديث للمتابعة.")
    "Vérification impossible. Vérifiez le code et réessayez." ->
        atlasText("Vérification impossible. Vérifiez le code et réessayez.", "Couldn't verify the code. Check it and try again.", "تعذّر التحقق من الرمز. تحقق منه وحاول مجدداً.")
    "L'origine du serveur sélectionné est invalide." ->
        atlasText("L'adresse du serveur sélectionné est invalide.", "The selected server address is invalid.", "عنوان الخادم المحدد غير صالح.")
    "Connexion impossible. Vérifiez vos informations et réessayez." ->
        atlasText("Connexion impossible. Vérifiez vos informations et réessayez.", "Couldn't sign in. Check your details and try again.", "تعذّر تسجيل الدخول. تحقق من بياناتك وحاول مجدداً.")
        else -> atlasText("Une erreur est survenue. Réessayez.", "Something went wrong. Please try again.", "حدث خطأ. يرجى المحاولة مجدداً.")
    }
}

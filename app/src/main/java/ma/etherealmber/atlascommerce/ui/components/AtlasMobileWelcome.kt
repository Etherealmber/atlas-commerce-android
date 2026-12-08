package ma.etherealmber.atlascommerce.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ma.etherealmber.atlascommerce.core.AppDetails
import ma.etherealmber.atlascommerce.core.Roles
import ma.etherealmber.atlascommerce.core.ThemeMode
import ma.etherealmber.atlascommerce.ui.icons.AtlasIcons as Icons
import ma.etherealmber.atlascommerce.ui.i18n.atlasText
import ma.etherealmber.atlascommerce.ui.theme.LocalAtlasDarkTheme

private enum class WelcomeStep(val id: String) {
    HELLO("hello"), THEME("theme"), FEATURES("features"), SHOTS("shots"), READY("ready"),
}

private data class WelcomeShot(
    val title: String,
    val titleEnglish: String,
    val titleArabic: String,
    val caption: String,
    val captionEnglish: String,
    val captionArabic: String,
    val imageName: String,
)
private data class WelcomeFeature(
    val title: String,
    val titleEnglish: String,
    val titleArabic: String,
    val body: String,
    val bodyEnglish: String,
    val bodyArabic: String,
    val icon: ImageVector,
)

private val welcomeShots = listOf(
    WelcomeShot("Accueil", "Home", "الرئيسية", "Trésorerie, stock et alertes en un coup d’œil.", "Cash, stock, and alerts at a glance.", "الخزينة والمخزون والتنبيهات في لمحة.", "phone-home-demo"),
    WelcomeShot("Produits", "Products", "المنتجات", "Catalogue, seuils bas et réapprovisionnement.", "Catalog, low-stock alerts, and replenishment.", "الكتالوج وتنبيهات انخفاض المخزون وإعادة التزويد.", "phone-products-demo"),
    WelcomeShot("Scan", "Scan", "المسح", "Code-barres → fiche produit en une seconde.", "Barcode to product details in a second.", "من الرمز الشريطي إلى تفاصيل المنتج في ثانية.", "android-scan-demo"),
    WelcomeShot("Balance", "Balance", "الرصيد", "Recettes, dépenses et caisse au même endroit.", "Income, expenses, and cash in one place.", "الإيرادات والمصروفات والصندوق في مكان واحد.", "phone-balance-demo"),
)

private fun welcomeFeatures(role: String): List<WelcomeFeature> = buildList {
    if (Roles.canAdjustStock(role) || Roles.normalize(role) == Roles.STOCK) {
        add(WelcomeFeature("Scanner", "Scanner", "الماسح", "Visez un code-barres : la fiche produit, le stock et l’historique s’ouvrent.", "Scan a barcode to open product details, stock, and history.", "امسح رمزاً شريطياً لعرض تفاصيل المنتج والمخزون والسجل.", Icons.Outlined.QrCodeScanner))
    }
    add(WelcomeFeature("Produits & stock", "Products & stock", "المنتجات والمخزون", "Cherchez, filtrez les ruptures et proposez un ajustement au bureau.", "Search, filter low stock, and request an adjustment from the team.", "ابحث وصفِّ المنتجات منخفضة المخزون واطلب تعديلاً من الفريق.", Icons.Outlined.Inventory2))
    if (Roles.canCreateDocuments(role)) {
        add(WelcomeFeature("Vente rapide", "Quick sale", "بيع سريع", "Un ticket, un paiement : la caisse et le stock se mettent à jour.", "Create a receipt and take payment; cash and stock update together.", "أنشئ إيصالاً واستلم الدفع؛ يتحدث الصندوق والمخزون معاً.", Icons.Outlined.ShoppingCart))
    }
    add(WelcomeFeature("Atlas Agent", "Atlas Agent", "مساعد Atlas", "« Rapport du jour », « Stock bas ? » : l’agent prépare, vous confirmez.", "Ask for today's report or low stock; the agent prepares it for you to confirm.", "اطلب تقرير اليوم أو المخزون المنخفض؛ يجهزه المساعد لتراجعه.", Icons.Outlined.Bot))
}

private data class WelcomePalette(
    val background: Color,
    val card: Color,
    val foreground: Color,
    val muted: Color,
    val line: Color,
    val soft: Color,
    val primary: Color,
    val onPrimary: Color,
)

private val welcomeLight = WelcomePalette(
    Color(0xFFF4F5F7), Color(0xFFFFFFFF), Color(0xFF18181B), Color(0xFF71717A),
    Color(0xFFE4E4E7), Color(0xFFF4F4F5), Color(0xFF18181B), Color(0xFFFAFAFA),
)
private val welcomeDark = WelcomePalette(
    Color(0xFF111113), Color(0xFF1C1C1F), Color(0xFFF4F4F5), Color(0xFFA1A1AA),
    Color(0xFF2A2A2E), Color(0xFF27272A), Color(0xFFF4F4F5), Color(0xFF111113),
)

/** First-login, device-local five-step welcome. Tour completion is handled separately. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AtlasMobileWelcomeScreen(
    isLoggedIn: Boolean = true,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeSelected: (ThemeMode) -> Unit = {},
    onComplete: () -> Unit,
    firstName: String = "",
    role: String = "",
    initialStep: Int = 0,
    onStepChanged: (Int) -> Unit = {},
    onCompleteWithTour: () -> Unit = onComplete,
) {
    @Suppress("UNUSED_VARIABLE")
    val compatibilityLoggedIn = isLoggedIn
    var stepIndex by rememberSaveable(initialStep) { mutableIntStateOf(initialStep.coerceIn(0, 4)) }
    val currentStep = WelcomeStep.entries[stepIndex]
    val animationsEnabled = LocalAtlasAnimationsEnabled.current
    val dark = LocalAtlasDarkTheme.current
    val colors = if (dark) welcomeDark else welcomeLight
    val focusRequester = remember { FocusRequester() }
    val pagerState = rememberPagerState(pageCount = { welcomeShots.size })
    var selectedTheme by remember(themeMode) { mutableIntStateOf(themeMode.ordinal) }
    val selectedThemeMode = ThemeMode.entries.getOrElse(selectedTheme) { ThemeMode.SYSTEM }
    val themeLabel = when (selectedThemeMode) {
        ThemeMode.LIGHT -> atlasText("Clair")
        ThemeMode.DARK -> atlasText("Sombre")
        ThemeMode.SYSTEM -> atlasText("Système")
    }
    val featureItems = remember(role) { welcomeFeatures(role) }
    val forwardLabel = when (currentStep) {
        WelcomeStep.HELLO -> atlasText("Commencer", "Get started", "ابدأ")
        WelcomeStep.READY -> atlasText("Ouvrir Atlas", "Open Atlas", "افتح Atlas")
        else -> atlasText("Continuer", "Continue", "متابعة")
    }

    LaunchedEffect(stepIndex) {
        onStepChanged(stepIndex)
        androidx.compose.runtime.withFrameNanos { }
        runCatching { focusRequester.requestFocus() }
    }
    BackHandler(enabled = true) {
        if (stepIndex > 0) stepIndex = (stepIndex - 1).coerceAtLeast(0)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .pointerInput(stepIndex) {
                if (stepIndex != WelcomeStep.SHOTS.ordinal) {
                    var distance = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { distance = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            distance += dragAmount
                            change.consume()
                        },
                        onDragEnd = {
                            if (distance < -60f) stepIndex = (stepIndex + 1).coerceAtMost(4)
                            else if (distance > 60f) stepIndex = (stepIndex - 1).coerceAtLeast(0)
                        },
                    )
                }
            },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AtlasAnimatedBrand(
                height = 28.dp,
                tint = if (dark) Color.White else Color(0xFF0F1115),
                markOnly = true,
            )
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier.semantics {
                    progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(stepIndex + 1f, 1f..5f, stepIndex)
                },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WelcomeStep.entries.forEachIndexed { index, _ ->
                    val active = index == stepIndex
                    Box(
                        Modifier
                            .width(if (active) 22.dp else 7.dp)
                            .height(7.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    active -> colors.foreground
                                    index < stepIndex -> colors.muted
                                    else -> colors.line
                                },
                            ),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Surface(
                modifier = Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { onComplete() },
                shape = CircleShape,
                color = colors.card,
                border = BorderStroke(1.dp, colors.line),
            ) {
                Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(atlasText("Passer", "Skip", "تخطي"), color = colors.foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = stepIndex,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    if (!animationsEnabled) EnterTransition.None togetherWith ExitTransition.None
                    else {
                        val direction = if (targetState >= initialState) 1 else -1
                        (slideInHorizontally(AtlasMotion.navigation(animationsEnabled)) { direction * it / 30 } +
                            fadeIn(AtlasMotion.effects(animationsEnabled, durationMillis = 200))) togetherWith
                            (slideOutHorizontally(AtlasMotion.navigation(animationsEnabled)) { -direction * it / 30 } +
                                fadeOut(AtlasMotion.effects(animationsEnabled, durationMillis = 160)))
                    }
                },
                label = "atlas-mobile-welcome-step",
            ) { page ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        when (WelcomeStep.entries[page]) {
                            WelcomeStep.HELLO -> {
                                Box(
                                    Modifier.size(62.dp).clip(RoundedCornerShape(20.dp)).background(colors.soft),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AtlasAnimatedBrand(
                                        height = 34.dp,
                                        tint = if (dark) Color.White else Color(0xFF0F1115),
                                        markOnly = true,
                                        animateWhenVisible = true,
                                    )
                                }
                                val greetingName = firstName.trim().substringBefore(' ')
                                WelcomeHeading(
                                    text = if (greetingName.isBlank()) {
                                        atlasText("Bonjour", "Hello", "مرحباً")
                                    } else {
                                        atlasText("Bonjour, $greetingName", "Hello, $greetingName", "مرحباً، $greetingName")
                                    },
                                    modifier = Modifier.focusRequester(focusRequester),
                                    colors = colors,
                                )
                                Text(
                                    atlasText(
                                        "Atlas Commerce dans votre poche : scanner, vendre et suivre votre stock, où que vous soyez.",
                                        "Atlas Commerce in your pocket: scan, sell, and follow your stock wherever you are.",
                                        "Atlas Commerce في جيبك: امسح المنتجات وبع وتابع مخزونك أينما كنت.",
                                    ),
                                    color = colors.muted,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    listOf(
                                        atlasText("Synchronisé avec le bureau", "Synced with your office", "متزامن مع المكتب"),
                                        atlasText("Fonctionne hors ligne", "Works offline", "يعمل دون اتصال"),
                                        atlasText("Version", "Version", "الإصدار") + " ${AppDetails.VERSION_NAME}",
                                    ).forEach { label ->
                                        Surface(shape = CircleShape, color = colors.soft, border = BorderStroke(1.dp, colors.line)) {
                                            Text(label, modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp), color = colors.foreground, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                        }
                                    }
                                }
                            }
                            WelcomeStep.THEME -> {
                                WelcomeKicker(atlasText("Apparence", "Appearance", "المظهر"), colors)
                                WelcomeHeading(atlasText("Choisissez votre thème", "Choose your theme", "اختر المظهر"), Modifier.focusRequester(focusRequester), colors)
                                Text(
                                    atlasText(
                                        "Modifiable à tout moment dans Profil → Réglages.",
                                        "You can change this any time in Profile → Settings.",
                                        "يمكنك تغييره في أي وقت من الملف الشخصي ← الإعدادات.",
                                    ),
                                    color = colors.muted,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                    listOf(
                                        Triple(ThemeMode.LIGHT, atlasText("Clair"), atlasText("Surfaces blanches, idéal en journée", "Bright surfaces, ideal in daylight", "أسطح فاتحة مثالية للنهار")) to Icons.Outlined.Sun,
                                        Triple(ThemeMode.DARK, atlasText("Sombre"), atlasText("Charbon neutre, repose les yeux", "Neutral charcoal, easier on the eyes", "فحمي محايد ومريح للعينين")) to Icons.Outlined.Moon,
                                        Triple(ThemeMode.SYSTEM, atlasText("Système"), atlasText("Suit le réglage du téléphone", "Follows your phone setting", "يتبع إعداد الهاتف")) to Icons.Outlined.Computer,
                                    ).forEach { (choice, icon) ->
                                        val (mode, label, hint) = choice
                                        WelcomeThemeChoice(
                                            label = label,
                                            hint = hint,
                                            icon = icon,
                                            selected = selectedThemeMode == mode,
                                            colors = colors,
                                            onClick = {
                                                selectedTheme = mode.ordinal
                                                onThemeSelected(mode)
                                            },
                                        )
                                    }
                                }
                            }
                            WelcomeStep.FEATURES -> {
                                WelcomeKicker(atlasText("Sur votre téléphone", "On your phone", "على هاتفك"), colors)
                                WelcomeHeading(atlasText("L’essentiel, au bout du pouce", "The essentials at your fingertips", "الأساسيات في متناول يدك"), Modifier.focusRequester(focusRequester), colors)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    featureItems.forEach { feature ->
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = colors.card,
                                            border = BorderStroke(1.dp, colors.line),
                                        ) {
                                            Row(
                                                Modifier.fillMaxWidth().padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(11.dp),
                                            ) {
                                                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(colors.soft), contentAlignment = Alignment.Center) {
                                                    Icon(feature.icon, contentDescription = null, tint = colors.foreground, modifier = Modifier.size(20.dp))
                                                }
                                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(atlasText(feature.title, feature.titleEnglish, feature.titleArabic), color = colors.foreground, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                                                    Text(atlasText(feature.body, feature.bodyEnglish, feature.bodyArabic), color = colors.muted, style = MaterialTheme.typography.bodySmall)
                                                }
                                            }
                                        }
                                    }
                                }
                                Text(
                                    atlasText(
                                        "Factures, devis, paie et rapports complets restent sur ordinateur.",
                                        "Full invoices, quotes, payroll, and reports are available on desktop.",
                                        "الفواتير وعروض الأسعار والرواتب والتقارير الكاملة متاحة على الكمبيوتر.",
                                    ),
                                    color = colors.muted,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            WelcomeStep.SHOTS -> {
                                WelcomeKicker(atlasText("Captures réelles", "Real screens", "شاشات فعلية"), colors)
                                WelcomeHeading(atlasText("Voici à quoi ça ressemble", "Take a look around", "إليك لمحة عن التطبيق"), Modifier.focusRequester(focusRequester), colors)
                                HorizontalPager(
                                    state = pagerState,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 380.dp, max = 520.dp),
                                    pageSpacing = 0.dp,
                                    contentPadding = PaddingValues(horizontal = 0.dp),
                                ) { imagePage ->
                                    val shot = welcomeShots[imagePage]
                                    val shotTitle = atlasText(shot.title, shot.titleEnglish, shot.titleArabic)
                                    val shotCaption = atlasText(shot.caption, shot.captionEnglish, shot.captionArabic)
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        androidx.compose.foundation.Image(
                                            painter = painterResource(themedShot(shot.imageName, dark)),
                                            contentDescription = atlasText(
                                                "Capture réelle : ${shot.title} sur mobile",
                                                "Real ${shot.titleEnglish} screen on mobile",
                                                "شاشة ${shot.titleArabic} فعلية على الهاتف",
                                            ),
                                            modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.card),
                                            contentScale = ContentScale.Fit,
                                        )
                                        Text(shotTitle, color = colors.foreground, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                                        Text(shotCaption, color = colors.muted, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                                    welcomeShots.indices.forEach { index ->
                                        Box(
                                            Modifier.padding(horizontal = 3.dp).size(width = if (pagerState.currentPage == index) 18.dp else 6.dp, height = 6.dp)
                                                .clip(CircleShape).background(if (pagerState.currentPage == index) colors.foreground else colors.line),
                                        )
                                    }
                                }
                            }
                            WelcomeStep.READY -> {
                                Box(Modifier.size(62.dp).clip(CircleShape).background(colors.soft), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.Check, contentDescription = null, tint = colors.foreground, modifier = Modifier.size(30.dp))
                                }
                                WelcomeHeading(atlasText("Tout est prêt", "You're all set", "كل شيء جاهز"), Modifier.focusRequester(focusRequester), colors)
                                Text(
                                    buildAnnotatedString {
                                        append(atlasText("Thème : ", "Theme: ", "المظهر: "))
                                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = colors.foreground)) { append(themeLabel) }
                                        append(atlasText(". Vos choix sont enregistrés sur ce téléphone.", ". Your choices are saved on this phone.", ". تم حفظ اختياراتك على هذا الهاتف."))
                                    },
                                    color = colors.muted,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Surface(shape = RoundedCornerShape(18.dp), color = colors.card, border = BorderStroke(1.dp, colors.line)) {
                                    Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(colors.soft), contentAlignment = Alignment.Center) {
                                            Icon(Icons.Outlined.Compass, contentDescription = null, tint = colors.foreground, modifier = Modifier.size(20.dp))
                                        }
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(atlasText("Visite guidée mobile", "Mobile guided tour", "جولة إرشادية للهاتف"), color = colors.foreground, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                atlasText(
                                                    "Elle démarre à l’ouverture : accueil, barre du bas, scan, menu rapide, Atlas Agent et profil. C’est une simple démonstration : elle n’ajoute rien à votre base de données et vous pouvez la passer à tout moment.",
                                                    "It starts when Atlas opens and previews Home, the bottom bar, scanning, quick actions, Atlas Agent, and Profile. This is only a tour: it does not add anything to your data, and you can skip it at any time.",
                                                    "تبدأ عند فتح Atlas وتعرض الرئيسية والشريط السفلي والمسح والإجراءات السريعة ومساعد Atlas والملف الشخصي. إنها جولة توضيحية فقط ولا تضيف بيانات، ويمكنك تخطيها في أي وقت.",
                                                ),
                                                color = colors.muted,
                                                style = MaterialTheme.typography.bodySmall,
                                            )
                                        }
                                    }
                                }
                                Surface(
                                    modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp)
                                        .clickable(role = Role.Button) { onComplete() },
                                    shape = CircleShape,
                                    color = Color.Transparent,
                                    border = BorderStroke(1.dp, colors.line),
                                ) {
                                    Text(
                                        atlasText("Ouvrir sans la visite", "Open without the tour", "المتابعة دون الجولة"),
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                        color = colors.muted,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (stepIndex > 0) {
                Surface(
                    modifier = Modifier.size(52.dp).clickable(role = Role.Button) { stepIndex = (stepIndex - 1).coerceAtLeast(0) },
                    shape = CircleShape,
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.line),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = atlasText("Étape précédente", "Previous step", "الخطوة السابقة"),
                            tint = colors.foreground,
                        )
                    }
                }
            }
            Surface(
                modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                    .clickable(role = Role.Button) {
                        if (stepIndex < 4) stepIndex += 1 else onCompleteWithTour()
                    },
                shape = RoundedCornerShape(16.dp),
                color = colors.primary,
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(forwardLabel, color = colors.onPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun WelcomeHeading(text: String, modifier: Modifier, colors: WelcomePalette) {
    Text(
        text = text,
        modifier = modifier.fillMaxWidth().focusable().semantics { heading() },
        color = colors.foreground,
        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 30.sp, lineHeight = 34.sp),
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun WelcomeKicker(text: String, colors: WelcomePalette) {
    Text(text.uppercase(), color = colors.muted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
}

@Composable
private fun WelcomeThemeChoice(
    label: String,
    hint: String,
    icon: ImageVector,
    selected: Boolean,
    colors: WelcomePalette,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = colors.card,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.foreground else colors.line),
    ) {
        Row(Modifier.padding(horizontal = 13.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            Icon(icon, contentDescription = null, tint = colors.foreground, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, color = colors.foreground, fontWeight = FontWeight.SemiBold)
                Text(hint, color = colors.muted, style = MaterialTheme.typography.bodySmall)
            }
            Box(Modifier.size(22.dp).clip(CircleShape).background(if (selected) colors.foreground else Color.Transparent), contentAlignment = Alignment.Center) {
                if (selected) Icon(Icons.Outlined.Check, contentDescription = null, tint = colors.card, modifier = Modifier.size(14.dp))
                else Surface(Modifier.fillMaxSize(), shape = CircleShape, color = Color.Transparent, border = BorderStroke(1.dp, colors.line)) {}
            }
        }
    }
}

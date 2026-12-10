package ma.etherealmber.atlascommerce.ui.screens

import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import kotlinx.coroutines.runBlocking
import ma.etherealmber.atlascommerce.BuildConfig
import ma.etherealmber.atlascommerce.MainActivity
import ma.etherealmber.atlascommerce.core.AppLanguage
import ma.etherealmber.atlascommerce.core.persist.AtlasPreferences
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant
import java.util.regex.Pattern

/**
 * Drives a fresh debug install through the real UI and saves a review gallery without APK access.
 * The CI workflow clears app data first and uses the server's isolated public demo account.
 */
@RunWith(AndroidJUnit4::class)
class VisualReviewCaptureTest {
    private val pageWaitMs = 45_000L
    private val outputDirName = "atlas-visual-review"
    private var captureProfile = "phone"
    private var captureNavigationMode = "system"

    @Test
    fun captureEveryPrimaryPageAndBalanceSection() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val device = UiDevice.getInstance(instrumentation)
        deviceForWait = device
        val arguments = InstrumentationRegistry.getArguments()
        val serverUrl = arguments.getString("server_url")
            ?.trim()
            ?.takeIf(String::isNotEmpty)
            ?: BuildConfig.DEFAULT_API_BASE
        captureProfile = arguments.getString("capture_profile")?.trim()?.lowercase().orEmpty().ifBlank { "phone" }
        check(captureProfile == "phone" || captureProfile == "tablet") {
            "Unsupported visual-review capture profile: $captureProfile"
        }
        captureNavigationMode = arguments.getString("navigation_mode")
            ?.trim()
            ?.lowercase()
            .orEmpty()
            .ifBlank { "system" }
        check(captureNavigationMode in setOf("system", "three-button", "gestural")) {
            "Unsupported visual-review navigation mode: $captureNavigationMode"
        }
        if (captureProfile == "tablet") {
            assertTrue(
                "Tablet capture requires an expanded landscape display (at least 840 dp at 160 dpi).",
                device.displayWidth >= 840 && device.displayWidth > device.displayHeight,
            )
        }
        val preferences = AtlasPreferences(context)
        val outputDir = File(context.filesDir, outputDirName).apply {
            deleteRecursively()
            check(mkdirs()) { "Could not create screenshot output directory." }
        }
        progressFile = File(outputDir, "capture-progress.txt").apply {
            writeText("${Instant.now()} Started visual review.\n")
        }
        markProgress("Preparing deterministic English app state")

        // This workflow starts from pm clear, so make the visual run deterministic and skip only
        // onboarding. Server selection and the public demo sign-in are exercised through the UI.
        runBlocking {
            preferences.setAppLanguage(AppLanguage.ENGLISH)
            preferences.markOnboardingDone()
            preferences.finishMobileWelcome(withTour = false)
            preferences.finishMobileOnboarding()
        }
        markProgress("English app state is ready")

        val captured = mutableListOf<JSONObject>()
        val launchIntent = checkNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

        markProgress("Launching the main activity")
        ActivityScenario.launch<MainActivity>(launchIntent).use {
            markProgress("Main activity launched")
            waitForAnyText("Connect your server", "Connectez votre serveur", "اربط الخادم الخاص بك")
            capture(device, outputDir, captured, "server-setup", "Server setup", "Account setup")

            val addressField = findTextField(device)
            addressField.click()
            addressField.setText(serverUrl)
            device.pressBack()
            clickText(device, "Continue", "Continuer", "متابعة", scrollIfNeeded = true)

            // The demo service publishes disposable credentials in LoginViewModel's demo card.
            // No credentials or account data are passed to CI or checked into the repository.
            waitForAnyText("Try without an account", "Essayer sans compte", "جرّب دون حساب")
            clickText(device, "Fill", "Remplir", "املأ", scrollIfNeeded = true)
            waitForAnyText("Sign in", "Se connecter", "تسجيل الدخول")
            capture(device, outputDir, captured, "sign-in", "Sign in", "Account setup")
            clickText(
                device,
                "Sign in",
                "Se connecter",
                "تسجيل الدخول",
                bottomMost = true,
                scrollIfNeeded = true,
            )
            waitForDemoHome(device, outputDir)

            // Main destinations available to an owner/admin demo account.
            clickDock(device, "Home", "Accueil", "الرئيسية")
            assertScanNavigationLayout(device)
            capture(device, outputDir, captured, "home", "Home", "Main navigation")

            clickDock(device, "Products", "Produits", "المنتجات")
            waitForAnyText("Products", "Produits", "المنتجات")
            capture(device, outputDir, captured, "products", "Products", "Main navigation")

            clickDock(device, "Scan", "الماسح", "المسح")
            waitForAnyText("Scan", "Scanner", "المسح")
            assertScanNavigationLayout(device)
            capture(device, outputDir, captured, "scan", "Scan", "Main navigation")

            clickDock(device, "Balance", "الرصيد")
            waitForAnyText("Cash flow", "Trésorerie", "الخزينة")
            clickText(device, "Transactions", "Mouvements", "الحركات")
            scrollUntilTextVisible(device, "Recent transactions", "Transactions récentes", "الحركات الأخيرة")
            waitForAnyText("Recent transactions", "Transactions récentes", "الحركات الأخيرة")
            capture(device, outputDir, captured, "balance-movements", "Balance · transactions", "Balance")
            scrollToBalanceTop(device)
            clickText(device, "Accounts", "Comptes", "الحسابات")
            scrollUntilTextVisible(device, "Receivables", "À recevoir", "مستحقات القبض")
            waitForAnyText("Receivables", "À recevoir", "مستحقات القبض")
            capture(device, outputDir, captured, "balance-accounts", "Balance · accounts", "Balance")
            scrollToBalanceTop(device)
            clickText(device, "Reports", "Rapports", "التقارير")
            scrollUntilTextVisible(device, "Financial reports", "Rapports financiers", "التقارير المالية")
            waitForAnyText("Financial reports", "Rapports financiers", "التقارير المالية")
            capture(device, outputDir, captured, "balance-reports", "Balance · reports", "Balance")

            clickDock(device, "Home", "Accueil", "الرئيسية")
            clickDock(device, "Employees", "Employés", "الموظفون")
            waitForAnyText("Former", "Anciens", "السابقون")
            capture(device, outputDir, captured, "employees", "Employees", "Main navigation")

            clickDock(device, "Home", "Accueil", "الرئيسية")
            if (captureProfile == "tablet") {
                clickDock(device, "Atlas Agent")
            } else {
                clickObject(device, By.descContains("Open Atlas Agent"), "Atlas Agent shortcut")
            }
            waitForAnyText("Quick actions", "Actions rapides", "إجراءات سريعة")
            capture(device, outputDir, captured, "agent", "Atlas Agent", "Main navigation")
            clickText(device, "Quick actions", "Actions rapides", "إجراءات سريعة")
            waitForAnyText("My work status", "Mon activité", "حالة أعمالي")
            capture(device, outputDir, captured, "agent-quick-actions", "Atlas Agent · quick actions", "Atlas Agent")
            clickText(device, "Close", "Fermer", "إغلاق", bottomMost = true)
            returnToHome(device)

            if (captureProfile == "tablet") {
                clickDock(device, "New sale", "Nouvelle vente", "بيع جديد")
            } else {
                openQuickMenu(device)
                clickText(device, "Sale", "Vente", "بيع", topMost = true)
            }
            waitForAnyText("Sales", "Vente", "المبيعات")
            capture(device, outputDir, captured, "sales", "Sales", "Main navigation")
            returnToHome(device)

            if (captureProfile == "tablet") {
                clickDock(device, "Clients", "العملاء")
            } else {
                openQuickMenu(device)
                clickText(device, "Clients", "العملاء", topMost = true)
            }
            waitForAnyText("Clients", "العملاء")
            capture(device, outputDir, captured, "clients", "Clients", "Main navigation")
            returnToHome(device)

            if (captureProfile == "tablet") {
                clickDock(device, "Notifications", "الإشعارات")
            } else {
                openQuickMenu(device)
                clickText(device, "Notifications", "الإشعارات", topMost = true)
            }
            waitForAnyText("Notifications", "الإشعارات")
            capture(device, outputDir, captured, "notifications", "Notifications", "Main navigation")
            returnToHome(device)

            if (captureProfile == "tablet") {
                clickObject(device, By.descContains("Profile photo"), "Tablet profile shortcut")
            } else {
                clickObject(device, By.descContains("Open profile"), "Profile shortcut")
            }
            waitForAnyText("My profile", "Mon profil", "ملفي الشخصي")
            capture(device, outputDir, captured, "profile", "Profile", "Account")
            if (captureProfile == "tablet") {
                clickDock(device, "Settings", "Paramètres", "الإعدادات")
            } else {
                clickObject(device, By.desc("Settings"), "Settings shortcut")
            }
            waitForAnyText("Settings", "Paramètres", "الإعدادات")
            capture(device, outputDir, captured, "settings", "Settings", "Account")
            returnToHome(device)

            // Include Arabic RTL versions of every Balance section to review the bundled Arabic
            // typeface, amount alignment, and navigation labels alongside the Latin screenshots.
            // Changing the saved language while the app is running intentionally asks for a
            // restart; accept that prompt so the capture uses the same public language flow.
            runBlocking { preferences.setAppLanguage(AppLanguage.ARABIC) }
            waitForAnyText("Restart required", "Redémarrage nécessaire", "يلزم إعادة التشغيل")
            clickText(device, "Restart now", "Redémarrer maintenant", "أعد التشغيل الآن")
            waitForAnyText("الرئيسية")
            if (captureProfile == "tablet") waitForAnyText("أطلس للتجارة")
            clickDock(device, "الرصيد")
            waitForAnyText("الخزينة")
            clickText(device, "الحركات")
            scrollUntilTextVisible(device, "الحركات الأخيرة")
            waitForAnyText("الحركات الأخيرة")
            capture(device, outputDir, captured, "balance-arabic-movements", "Balance · transactions (Arabic)", "Balance · Arabic")
            scrollToBalanceTop(device)
            clickText(device, "الحسابات")
            scrollUntilTextVisible(device, "مستحقات القبض")
            waitForAnyText("مستحقات القبض")
            capture(device, outputDir, captured, "balance-arabic-accounts", "Balance · accounts (Arabic)", "Balance · Arabic")
            scrollToBalanceTop(device)
            clickText(device, "التقارير")
            scrollUntilTextVisible(device, "التقارير المالية")
            waitForAnyText("التقارير المالية")
            capture(device, outputDir, captured, "balance-arabic-reports", "Balance · reports (Arabic)", "Balance · Arabic")
        }

        val manifest = JSONObject()
            .put("capturedAt", Instant.now().toString())
            .put("device", android.os.Build.MODEL)
            .put("profile", captureProfile)
            .put("navigationMode", captureNavigationMode)
            .put("width", device.displayWidth)
            .put("height", device.displayHeight)
            .put("screenshots", JSONArray(captured))
        File(outputDir, "capture-manifest.json").writeText(manifest.toString(2))
        assertTrue("Expected a screenshot for every primary destination and Balance section.", captured.size >= 16)
        Log.i("VisualReviewCapture", "Saved ${captured.size} screenshots to ${outputDir.absolutePath}")
    }

    private fun findTextField(device: UiDevice): UiObject2 {
        markProgress("Finding server address field")
        repeat(8) {
            val field = findObjectsSafely(device, By.clazz("android.widget.EditText"))
                .firstOrNull { visibleBoundsOnScreen(it, device) != null }
            if (field != null) {
                markProgress("Found server address field")
                return field
            }
            device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 3, 6)
            device.waitForIdle()
        }
        markProgress("Could not find server address field")
        fail("Could not find the server address field on the server setup screen.")
        error("unreachable")
    }

    private fun openQuickMenu(device: UiDevice) {
        val quickMenuSelector = By.descContains("Quick menu")
        val quickMenuVisible = findObjectsSafely(device, quickMenuSelector)
            .any { node -> visibleBoundsOnScreen(node, device) != null }
        val expandHeaderSelector = By.descContains("Expand header")
        val collapsedHeaderVisible = findObjectsSafely(device, expandHeaderSelector)
            .any { node -> visibleBoundsOnScreen(node, device) != null }
        markProgress(
            "Top-bar state before quick actions: quick-menu trigger visible=$quickMenuVisible, " +
                "collapsed-header control visible=$collapsedHeaderVisible",
        )
        if (!quickMenuVisible && collapsedHeaderVisible) {
            clickObject(device, expandHeaderSelector, "Collapsed top bar")
            device.waitForIdle()
            SystemClock.sleep(250L)
            markProgress("Expanded the collapsed top bar before opening quick actions")
        }
        clickObject(
            device,
            quickMenuSelector,
            "Top-bar quick actions",
            failureContext = "Initial quick-menu trigger visible=$quickMenuVisible; " +
                "collapsed-header control visible=$collapsedHeaderVisible",
        )
        device.waitForIdle()
    }

    private fun clickDock(device: UiDevice, vararg labels: String) {
        if (captureProfile == "tablet") {
            val navigationItem = findSidebarNavigationItem(device, *labels)
            assertTrue("Could not locate ${labels.joinToString("/")} in the tablet navigation sidebar.", navigationItem != null)
            checkNotNull(navigationItem).click()
            device.waitForIdle()
            return
        }
        clickText(device, *labels, bottomMost = true, scrollIfNeeded = false)
    }

    private fun assertScanNavigationLayout(device: UiDevice) {
        if (captureProfile == "tablet") {
            val home = findSidebarNavigationItem(device, "Home", "Accueil")
                ?.let { node -> visibleBoundsOnScreen(node, device) }
            val scan = findSidebarNavigationItem(device, "Scan", "Scanner")
                ?.let { node -> visibleBoundsOnScreen(node, device) }
            assertTrue("Could not locate Home and Scan in the tablet navigation sidebar.", home != null && scan != null)
            val homeBounds = requireNotNull(home)
            val scanBounds = requireNotNull(scan)
            val columnTolerance = (device.displayWidth / 30).coerceAtLeast(24)
            assertTrue(
                "Scan should be an ordinary item in the tablet navigation list, aligned with Home.",
                kotlin.math.abs(scanBounds.left - homeBounds.left) <= columnTolerance &&
                    scanBounds.top > homeBounds.bottom &&
                    scanBounds.bottom < device.displayHeight * 4 / 5,
            )
            return
        }
        assertScanTabInsideDock(device)
    }

    private fun assertScanTabInsideDock(device: UiDevice) {
        val homeBounds = findHomeDock(device, listOf("Home", "Accueil", "الرئيسية"))
            ?.let { node -> visibleBoundsOnScreen(node, device) }
        val scanBounds = findHomeDock(device, listOf("Scan", "Scanner", "الماسح", "المسح"))
            ?.let { node -> visibleBoundsOnScreen(node, device) }
        assertTrue("Could not locate Home and Scan labels in the bottom dock.", homeBounds != null && scanBounds != null)
        val home = requireNotNull(homeBounds)
        val scan = requireNotNull(scanBounds)

        val rowTolerance = (device.displayHeight / 50).coerceAtLeast(8)
        val scanLabelSharesDockRow = kotlin.math.abs(scan.centerY() - home.centerY()) <= rowTolerance
        val floatingScanControl = findObjectsSafely(device, By.desc("Scan"))
            .mapNotNull { node -> visibleBoundsOnScreen(node, device) }
            .any { bounds -> bounds.centerY() < home.centerY() - rowTolerance }
        assertTrue(
            "The Scan destination should stay in the bottom dock's selection row, not float above page content.",
            scanLabelSharesDockRow && !floatingScanControl,
        )
    }

    private fun findHomeDock(device: UiDevice, labels: List<String>): UiObject2? =
        if (captureProfile == "tablet") {
            findSidebarNavigationItem(device, *labels.toTypedArray())
        } else {
            labels.flatMap { label -> findObjectsSafely(device, By.text(label)) }
                .mapNotNull { node -> visibleBoundsOnScreen(node, device)?.let { node to it } }
                .maxByOrNull { it.second.bottom }
                ?.first
        }

    private fun findSidebarNavigationItem(device: UiDevice, vararg labels: String): UiObject2? {
        val candidates = labels.flatMap { label ->
            findObjectsSafely(device, By.text(label))
                .mapNotNull { node -> visibleBoundsOnScreen(node, device)?.let { Triple(node, it, label) } }
        }
        val isRightToLeft = candidates.any { (_, _, label) -> label.any { it in '\u0590'..'\u08FF' } }
        val sideBand = (device.displayWidth * 0.32f).toInt().coerceAtMost(400)
        return candidates
            .filter { (_, bounds, _) ->
                if (isRightToLeft) bounds.left >= device.displayWidth - sideBand else bounds.right <= sideBand
            }
            .minByOrNull { (_, bounds, _) -> if (isRightToLeft) -bounds.right else bounds.left }
            ?.first
    }

    private fun waitForDemoHome(device: UiDevice, outputDir: File) {
        val homeLabels = listOf("Home", "Accueil", "الرئيسية")
        val startLabels = listOf(
            "Start demo",
            "Commencer la démo",
            "ابدأ العرض التجريبي",
            "Continue demo",
            "Continuer la démo",
            "متابعة العرض التجريبي",
        )
        val introMarkers = listOf("DEMO MODE", "MODE DÉMO", "الوضع التجريبي")
        val signInFailureLabels = listOf("Sign-in failed", "Connexion refusée", "فشل تسجيل الدخول")
        val deadline = SystemClock.uptimeMillis() + pageWaitMs
        var demoIntroTapped = false
        var demoIntroSwipeCount = 0
        markProgress("Waiting for Home or the demo introduction after sign-in")

        while (SystemClock.uptimeMillis() < deadline) {
            val startButton = findFirstVisibleText(device, startLabels)
            if (startButton != null && !demoIntroTapped) {
                markProgress("Demo introduction is visible; starting or continuing the demo")
                if (runCatching { startButton.click() }.isSuccess) {
                    demoIntroTapped = true
                    device.waitForIdle()
                    SystemClock.sleep(300L)
                    markProgress("Tapped the demo start or continue button")
                } else {
                    markProgress("Demo start button became stale; retrying")
                    SystemClock.sleep(150L)
                }
                continue
            }

            val introIsVisible = introMarkers.any { marker -> hasVisibleText(device, marker) }
            if (startButton == null && !demoIntroTapped && introIsVisible && demoIntroSwipeCount < 4) {
                demoIntroSwipeCount += 1
                markProgress("Expanding the demo introduction to reveal its start button (swipe $demoIntroSwipeCount)")
                device.swipe(
                    device.displayWidth / 2,
                    device.displayHeight * 4 / 5,
                    device.displayWidth / 2,
                    device.displayHeight / 3,
                    6,
                )
                device.waitForIdle()
                SystemClock.sleep(300L)
                continue
            }

            if (startButton == null && !introIsVisible && homeLabels.any { label -> hasVisibleText(device, label) }) {
                device.waitForIdle()
                SystemClock.sleep(500L)
                val introAppeared = startLabels.any { label -> hasVisibleText(device, label) }
                if (!introAppeared) {
                    markProgress("Home is visible after sign-in")
                    return
                }
            }

            if (signInFailureLabels.any { label -> hasVisibleText(device, label) }) {
                val visibleText = visibleTextSummary(device)
                saveFailureScreenshot(device, outputDir)
                markProgress("Sign-in failed; current screen text: $visibleText")
                fail("Demo sign-in failed. Current screen text: $visibleText")
            }

            SystemClock.sleep(250L)
        }

        val visibleText = visibleTextSummary(device)
        saveFailureScreenshot(device, outputDir)
        markProgress("Timed out waiting for Home after sign-in. Current screen text: $visibleText")
        fail("Timed out waiting for Home after sign-in. Current screen text: $visibleText")
    }

    private fun clickText(
        device: UiDevice,
        vararg labels: String,
        bottomMost: Boolean = false,
        topMost: Boolean = false,
        scrollIfNeeded: Boolean = false,
    ) {
        val labelSummary = labels.joinToString(" / ")
        markProgress("Tapping screen text: $labelSummary")
        val attempts = if (scrollIfNeeded) 6 else 8
        repeat(attempts) {
            val candidates = labels.flatMap { label -> findObjectsSafely(device, By.text(label)) }
                .mapNotNull { node -> visibleBoundsOnScreen(node, device)?.let { bounds -> node to bounds } }
            val target = when {
                bottomMost -> candidates.maxByOrNull { it.second.bottom }?.first
                topMost -> candidates.minByOrNull { it.second.top }?.first
                else -> candidates.firstOrNull()?.first
            }
            if (target != null && runCatching { target.click() }.isSuccess) {
                device.waitForIdle()
                markProgress("Tapped screen text: $labelSummary")
                return
            }
            if (scrollIfNeeded) {
                device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 3, 6)
                device.waitForIdle()
            } else {
                SystemClock.sleep(150L)
            }
        }
        val visibleText = visibleTextSummary(device)
        markProgress("Could not tap visible text: $labelSummary. Current screen text: $visibleText")
        fail("Could not tap visible text: $labelSummary. Current screen text: $visibleText")
    }

    private fun waitForAnyText(vararg labels: String) {
        val labelSummary = labels.joinToString(" / ")
        markProgress("Waiting for screen text: $labelSummary")
        val deadline = SystemClock.uptimeMillis() + pageWaitMs
        val device = checkNotNull(deviceForWait)
        while (SystemClock.uptimeMillis() < deadline) {
            val found = labels.any { label -> hasVisibleText(device, label) }
            if (found) {
                markProgress("Found screen text: $labelSummary")
                return
            }
            SystemClock.sleep(250L)
        }
        val visibleText = visibleTextSummary(device)
        markProgress("Timed out waiting for screen text: $labelSummary. Current screen text: $visibleText")
        fail("Timed out waiting for screen text: $labelSummary. Current screen text: $visibleText")
    }

    private fun scrollToBalanceTop(device: UiDevice) {
        val headingLabels = listOf("Cash flow", "Trésorerie", "الخزينة")
        markProgress("Scrolling Balance content to the top")
        for (attempt in 0 until 12) {
            if (headingLabels.any { label -> hasVisibleText(device, label) }) {
                markProgress("Balance heading is visible at the top")
                return
            }
            if (!scrollContent(device, Direction.UP)) break
        }
        markProgress("Finished scrolling Balance content toward the top")
    }

    private fun scrollUntilTextVisible(device: UiDevice, vararg labels: String) {
        val labelSummary = labels.joinToString(" / ")
        markProgress("Scrolling to screen text: $labelSummary")
        for (direction in listOf(Direction.DOWN, Direction.UP)) {
            for (attempt in 0 until 12) {
                if (labels.any { label -> hasVisibleText(device, label) }) {
                    markProgress("Found screen text after scrolling: $labelSummary")
                    return
                }
                if (!scrollContent(device, direction)) {
                    markProgress("Reached a scroll boundary while looking for: $labelSummary")
                    break
                }
            }
        }
        if (labels.any { label -> hasVisibleText(device, label) }) {
            markProgress("Found screen text after scrolling: $labelSummary")
            return
        }
        markProgress("Reached the scroll limit while looking for: $labelSummary")
    }

    private fun scrollContent(device: UiDevice, direction: Direction): Boolean {
        // Balance is a Compose LazyColumn. Gesture from the middle of the page, away from the
        // floating bottom dock, and verify that visible content actually changed before trusting
        // UiDevice.swipe's injection result. UIAutomator scroll remains a fallback for layouts that
        // do not consume the direct gesture.
        val startY = if (direction == Direction.DOWN) device.displayHeight * 2 / 3 else device.displayHeight / 3
        val endY = if (direction == Direction.DOWN) device.displayHeight / 3 else device.displayHeight * 2 / 3
        val beforeGesture = visibleTextSummary(device)
        runCatching {
            device.swipe(device.displayWidth / 2, startY, device.displayWidth / 2, endY, 40)
        }
        device.waitForIdle()
        SystemClock.sleep(250L)
        val afterGesture = visibleTextSummary(device)
        if (afterGesture != beforeGesture) return true

        val scrollable = findObjectsSafely(device, By.scrollable(true))
            .mapNotNull { node -> visibleBoundsOnScreen(node, device)?.let { bounds -> node to bounds } }
            .maxByOrNull { (_, bounds) -> bounds.width().toLong() * bounds.height() }
            ?.first
        val accessibilityScrollSucceeded = scrollable?.let { node ->
            runCatching { node.scroll(direction, 0.55f) }.getOrDefault(false)
        } ?: false
        device.waitForIdle()
        SystemClock.sleep(250L)
        return accessibilityScrollSucceeded || visibleTextSummary(device) != afterGesture
    }

    private fun visibleTextSummary(device: UiDevice): String =
        findObjectsSafely(device, By.text(Pattern.compile("(?s).+")))
            .asSequence()
            .filter { node ->
                runCatching { node.className != "android.widget.EditText" }.getOrDefault(false) &&
                    visibleBoundsOnScreen(node, device) != null
            }
            .mapNotNull { node ->
                runCatching { node.text?.trim()?.takeIf(String::isNotEmpty) }.getOrNull()
            }
            .distinct()
            .take(24)
            .joinToString(" | ") { it.take(120) }
            .ifEmpty { "<none>" }

    private fun visibleAccessibilitySummary(device: UiDevice): String {
        val anyLabel = Pattern.compile("(?s).+")
        val descriptionNodes = findObjectsSafely(device, By.desc(anyLabel))
        val textNodes = findObjectsSafely(device, By.text(anyLabel))
        return (descriptionNodes + textNodes)
            .asSequence()
            .mapNotNull { node ->
                val bounds = visibleBoundsOnScreen(node, device) ?: return@mapNotNull null
                val text = runCatching { node.text?.trim()?.takeIf(String::isNotEmpty) }.getOrNull()
                val description = runCatching {
                    node.contentDescription?.toString()?.trim()?.takeIf(String::isNotEmpty)
                }.getOrNull()
                val label = listOfNotNull(
                    text?.let { "text=\"$it\"" },
                    description?.let { "desc=\"$it\"" },
                ).distinct().joinToString(" ")
                label.takeIf(String::isNotEmpty)?.let { value ->
                    "${node.className} ${value.take(120)} @${bounds.left},${bounds.top}-${bounds.right},${bounds.bottom}"
                }
            }
            .distinct()
            .take(52)
            .joinToString(" | ")
            .ifEmpty { "<none>" }
    }

    private fun saveFailureScreenshot(device: UiDevice, outputDir: File) {
        runCatching {
            val output = File(outputDir, "visual-review-failure.png")
            if (device.takeScreenshot(output) && output.length() > 0L) {
                markProgress("Saved visual-review-failure.png")
            }
        }
    }

    private var deviceForWait: UiDevice? = null
    private var progressFile: File? = null

    private fun markProgress(message: String) {
        progressFile?.appendText("${Instant.now()} $message\n")
    }

    private fun clickObject(
        device: UiDevice,
        selector: BySelector,
        description: String,
        failureContext: String? = null,
    ) {
        markProgress("Waiting for $description")
        val deadline = SystemClock.uptimeMillis() + pageWaitMs
        var selectorMatched = false
        var lastMatchedBounds: String? = null
        var lastClickFailure: String? = null
        while (SystemClock.uptimeMillis() < deadline) {
            val found = runCatching { device.findObject(selector) }.getOrNull()
            if (found != null) {
                selectorMatched = true
                val rawBounds = runCatching { found.visibleBounds }.getOrNull()
                if (rawBounds != null) {
                    lastMatchedBounds = rawBounds.toString()
                    if (isOnScreen(rawBounds, device)) {
                        val clickResult = runCatching { found.click() }
                        if (clickResult.isSuccess) {
                            device.waitForIdle()
                            markProgress("Tapped $description")
                            return
                        }
                        lastClickFailure = clickResult.exceptionOrNull()?.let { error ->
                            "${error.javaClass.simpleName}: ${error.message}"
                        }
                    }
                }
            }
            SystemClock.sleep(250L)
        }
        val visibleText = visibleTextSummary(device)
        val accessibilityNodes = visibleAccessibilitySummary(device)
        val diagnostics = listOfNotNull(
            failureContext,
            "selector matched=$selectorMatched",
            "last matched bounds=${lastMatchedBounds ?: "<none>"}",
            lastClickFailure?.let { "last click error=$it" },
            "Current screen text: $visibleText",
            "Accessibility nodes: $accessibilityNodes",
        ).joinToString(". ")
        markProgress("Could not tap $description. $diagnostics")
        fail("Could not tap $description. $diagnostics")
    }

    private fun findObjectsSafely(device: UiDevice, selector: BySelector): List<UiObject2> =
        runCatching { device.findObjects(selector).toList() }.getOrDefault(emptyList())

    private fun findFirstVisibleText(device: UiDevice, labels: List<String>): UiObject2? =
        labels.asSequence()
            .flatMap { label -> findObjectsSafely(device, By.text(label)).asSequence() }
            .firstOrNull { visibleBoundsOnScreen(it, device) != null }

    private fun hasVisibleText(device: UiDevice, label: String): Boolean =
        findObjectsSafely(device, By.text(label)).any { visibleBoundsOnScreen(it, device) != null }

    private fun visibleBoundsOnScreen(node: UiObject2, device: UiDevice): Rect? =
        runCatching { node.visibleBounds.takeIf { isOnScreen(it, device) } }.getOrNull()

    private fun isHomeTabVisible(device: UiDevice, homeLabels: List<String>, homeContentLabels: List<String>): Boolean {
        // Home stays in shell navigation (the bottom dock on phones, sidebar on tablets). Require
        // its label together with unique dashboard content so an unselected Home item alone cannot match.
        val homeDockLabelVisible = homeLabels.any { label ->
            findObjectsSafely(device, By.text(label)).any { node -> visibleBoundsOnScreen(node, device) != null }
        }
        val homeContentVisible = homeContentLabels.any { label -> hasVisibleText(device, label) }
        val dashboardErrorVisible = hasVisibleText(device, "Dashboard unavailable") ||
            hasVisibleText(device, "Tableau de bord indisponible") ||
            hasVisibleText(device, "لوحة المعلومات غير متاحة")
        return homeDockLabelVisible && (homeContentVisible || dashboardErrorVisible)
    }

    private fun waitForHomeTab(device: UiDevice, homeLabels: List<String>, homeContentLabels: List<String>) {
        val deadline = SystemClock.uptimeMillis() + pageWaitMs
        while (SystemClock.uptimeMillis() < deadline) {
            if (isHomeTabVisible(device, homeLabels, homeContentLabels)) {
                device.waitForIdle()
                SystemClock.sleep(300L)
                if (isHomeTabVisible(device, homeLabels, homeContentLabels)) {
                    markProgress("Home tab header and dashboard content are stable")
                    return
                }
            }
            SystemClock.sleep(250L)
        }
        val visibleText = visibleTextSummary(device)
        val accessibilityNodes = visibleAccessibilitySummary(device)
        fail("Timed out waiting for the Home tab to become active. Current screen text: $visibleText. Accessibility nodes: $accessibilityNodes")
    }

    private fun returnToHome(device: UiDevice) {
        val homeDockLabels = listOf("Home", "Accueil", "الرئيسية")
        val homePageLabels = listOf(
            "Good morning", "Good evening", "Here is a snapshot of your business.",
            "Bonjour", "Bonsoir", "Voici l'essentiel de votre activité.",
            "صباح الخير", "مساء الخير", "إليك لمحة عن نشاطك التجاري.",
        )
        val backStackPageLabels = listOf(
            "Atlas Agent", "Check updates", "Mises à jour", "التحديثات",
            "Sales", "Vente", "المبيعات", "Clients", "العملاء",
            "Notifications", "الإشعارات", "My profile", "Mon profil", "ملفي الشخصي",
            "Settings", "Paramètres", "الإعدادات",
        )
        val signInLabels = listOf("Welcome", "Sign in", "Se connecter", "تسجيل الدخول")

        markProgress("Returning to Home")
        repeat(3) { attempt ->
            val homeDock = findHomeDock(device, homeDockLabels)
            val homePageVisible = isHomeTabVisible(device, homeDockLabels, homePageLabels)

            if (homePageVisible) {
                if (homeDock != null) {
                    markProgress("Returned to Home; the bottom navigation is visible")
                    return
                }
                markProgress("Home content is visible; waiting for the dock instead of pressing Back")
                val dockDeadline = SystemClock.uptimeMillis() + 3_000L
                while (SystemClock.uptimeMillis() < dockDeadline) {
                    val dockVisible = homeDockLabels.any { label ->
                        findObjectsSafely(device, By.text(label)).any { node ->
                            visibleBoundsOnScreen(node, device) != null
                        }
                    }
                    if (dockVisible) {
                        markProgress("Returned to Home after the dock animation")
                        return
                    }
                    SystemClock.sleep(100L)
                }
                val visibleText = visibleTextSummary(device)
                fail("Home content is visible but the navigation dock did not appear. Current screen text: $visibleText")
            }

            if (homeDock != null) {
                markProgress("Selecting Home from the visible bottom navigation")
                clickDock(device, *homeDockLabels.toTypedArray())
                waitForHomeTab(device, homeDockLabels, homePageLabels)
                markProgress("Returned to Home through the bottom navigation")
                return
            }

            val currentPackage = runCatching { device.currentPackageName }.getOrNull()
            if (currentPackage != BuildConfig.APPLICATION_ID) {
                val visibleText = visibleTextSummary(device)
                fail("Atlas left the foreground while returning to Home (package: $currentPackage). Current screen text: $visibleText")
            }
            if (signInLabels.any { label -> hasVisibleText(device, label) }) {
                val visibleText = visibleTextSummary(device)
                fail("Atlas returned to sign-in while navigating Home. Current screen text: $visibleText")
            }
            if (backStackPageLabels.none { label -> hasVisibleText(device, label) }) {
                // A Back action from an overlay can land on a bottom-tab destination while its
                // floating dock is still entering the composition. Wait for that transient state
                // to settle before treating an unrecognized destination as an unsafe route.
                markProgress("No recognized back-stack page or Home dock; waiting for the destination UI to settle")
                val dockDeadline = SystemClock.uptimeMillis() + 2_500L
                var settledHomeDock = findHomeDock(device, homeDockLabels)
                while (settledHomeDock == null && SystemClock.uptimeMillis() < dockDeadline) {
                    device.waitForIdle()
                    SystemClock.sleep(150L)
                    settledHomeDock = findHomeDock(device, homeDockLabels)
                }
                if (settledHomeDock != null) {
                    markProgress("Home dock appeared after the destination settled; selecting Home")
                    clickDock(device, *homeDockLabels.toTypedArray())
                    waitForHomeTab(device, homeDockLabels, homePageLabels)
                    markProgress("Returned to Home through the settled bottom navigation")
                    return
                }
                val visibleText = visibleTextSummary(device)
                val accessibilityNodes = visibleAccessibilitySummary(device)
                fail("Cannot safely press Back to return Home. Current screen text: $visibleText. Accessibility nodes: $accessibilityNodes")
            }

            markProgress("Pressing Back from a nested page to return Home (attempt ${attempt + 1})")
            device.pressBack()
            device.waitForIdle()
            SystemClock.sleep(500L)
        }

        val visibleText = visibleTextSummary(device)
        fail("Timed out returning to Home without leaving the Atlas screen. Current screen text: $visibleText")
    }

    private fun capture(
        device: UiDevice,
        outputDir: File,
        manifest: MutableList<JSONObject>,
        name: String,
        title: String,
        section: String,
    ) {
        markProgress("Capturing $name")
        device.waitForIdle()
        SystemClock.sleep(700L)
        val fileName = "$name.png"
        val output = File(outputDir, fileName)
        val profileLabel = when {
            captureProfile == "tablet" -> "Tablet"
            captureNavigationMode == "three-button" -> "Phone · 3-button navigation"
            captureNavigationMode == "gestural" -> "Phone · gesture navigation"
            else -> "Phone"
        }
        val profileTitle = "$profileLabel · $title"
        assertTrue("Could not capture $profileTitle.", device.takeScreenshot(output))
        assertTrue("Screenshot $fileName is empty.", output.length() > 0L)
        markProgress("Saved $fileName for $profileLabel layout")
        manifest += JSONObject()
            .put("file", fileName)
            .put("title", profileTitle)
            .put("section", "$profileLabel · $section")
        Log.i("VisualReviewCapture", "Captured $fileName")
    }

    private fun isOnScreen(bounds: Rect, device: UiDevice): Boolean =
        bounds.width() > 0 && bounds.height() > 0 && bounds.bottom > 0 && bounds.top < device.displayHeight
}

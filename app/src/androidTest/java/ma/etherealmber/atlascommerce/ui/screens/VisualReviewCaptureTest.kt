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
            capture(device, outputDir, captured, "home", "Home", "Main navigation")

            clickDock(device, "Products", "Produits", "المنتجات")
            waitForAnyText("Products", "Produits", "المنتجات")
            capture(device, outputDir, captured, "products", "Products", "Main navigation")

            clickDock(device, "Scan", "الماسح", "المسح")
            waitForAnyText("Scan", "Scanner", "المسح")
            capture(device, outputDir, captured, "scan", "Scan", "Main navigation")

            clickDock(device, "Balance", "الرصيد")
            waitForAnyText("Balance", "الرصيد")
            clickText(device, "Transactions", "Mouvements", "الحركات")
            waitForAnyText("Recent transactions", "Transactions récentes", "الحركات الأخيرة")
            capture(device, outputDir, captured, "balance-movements", "Balance · transactions", "Balance")
            clickText(device, "Accounts", "Comptes", "الحسابات")
            waitForAnyText("Receivables", "À recevoir", "مستحقات القبض")
            capture(device, outputDir, captured, "balance-accounts", "Balance · accounts", "Balance")
            clickText(device, "Reports", "Rapports", "التقارير")
            waitForAnyText("Financial reports", "Rapports financiers", "التقارير المالية")
            capture(device, outputDir, captured, "balance-reports", "Balance · reports", "Balance")

            clickDock(device, "Home", "Accueil", "الرئيسية")
            clickDock(device, "Employees", "Employés", "الموظفون")
            waitForAnyText("Employees", "Employés", "الموظفون")
            capture(device, outputDir, captured, "employees", "Employees", "Main navigation")

            clickDock(device, "Home", "Accueil", "الرئيسية")
            awaitObject(device, By.descContains("Open Atlas Agent"), "Atlas Agent shortcut").click()
            waitForAnyText("Atlas Agent", "مساعد Atlas")
            capture(device, outputDir, captured, "agent", "Atlas Agent", "Main navigation")
            returnToHome(device)

            openQuickMenu(device)
            clickText(device, "Sale", "Vente", "بيع", topMost = true)
            waitForAnyText("Sales", "Vente", "المبيعات")
            capture(device, outputDir, captured, "sales", "Sales", "Main navigation")
            returnToHome(device)

            openQuickMenu(device)
            clickText(device, "Clients", "العملاء", topMost = true)
            waitForAnyText("Clients", "العملاء")
            capture(device, outputDir, captured, "clients", "Clients", "Main navigation")
            returnToHome(device)

            openQuickMenu(device)
            clickText(device, "Notifications", "الإشعارات", topMost = true)
            waitForAnyText("Notifications", "الإشعارات")
            capture(device, outputDir, captured, "notifications", "Notifications", "Main navigation")
            returnToHome(device)

            awaitObject(device, By.descContains("Open profile"), "Profile shortcut").click()
            waitForAnyText("My profile", "Mon profil", "ملفي الشخصي")
            capture(device, outputDir, captured, "profile", "Profile", "Account")
            awaitObject(device, By.desc("Settings"), "Settings shortcut").click()
            waitForAnyText("Settings", "Paramètres", "الإعدادات")
            capture(device, outputDir, captured, "settings", "Settings", "Account")
            returnToHome(device)

            // Include Arabic RTL versions of every Balance section to review the bundled Arabic
            // typeface, amount alignment, and navigation labels alongside the Latin screenshots.
            runBlocking { preferences.setAppLanguage(AppLanguage.ARABIC) }
            waitForAnyText("الرئيسية")
            clickDock(device, "الرصيد")
            waitForAnyText("الرصيد", "الحركات")
            clickText(device, "الحركات")
            waitForAnyText("الحركات الأخيرة")
            capture(device, outputDir, captured, "balance-arabic-movements", "Balance · transactions (Arabic)", "Balance · Arabic")
            clickText(device, "الحسابات")
            waitForAnyText("مستحقات القبض")
            capture(device, outputDir, captured, "balance-arabic-accounts", "Balance · accounts (Arabic)", "Balance · Arabic")
            clickText(device, "التقارير")
            waitForAnyText("التقارير المالية")
            capture(device, outputDir, captured, "balance-arabic-reports", "Balance · reports (Arabic)", "Balance · Arabic")
        }

        val manifest = JSONObject()
            .put("capturedAt", Instant.now().toString())
            .put("device", android.os.Build.MODEL)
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
            val field = device.findObjects(By.clazz("android.widget.EditText"))
                .firstOrNull { isOnScreen(it.visibleBounds, device) }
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
        awaitObject(device, By.descContains("Quick menu"), "Top-bar quick actions").click()
        device.waitForIdle()
    }

    private fun clickDock(device: UiDevice, vararg labels: String) {
        clickText(device, *labels, bottomMost = true, scrollIfNeeded = false)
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
            val startButton = startLabels
                .flatMap { label -> device.findObjects(By.text(label)) }
                .firstOrNull { isOnScreen(it.visibleBounds, device) }
            if (startButton != null && !demoIntroTapped) {
                markProgress("Demo introduction is visible; starting or continuing the demo")
                startButton.click()
                demoIntroTapped = true
                device.waitForIdle()
                SystemClock.sleep(300L)
                markProgress("Tapped the demo start or continue button")
                continue
            }

            val introIsVisible = introMarkers.any { marker ->
                device.findObjects(By.text(marker)).any { isOnScreen(it.visibleBounds, device) }
            }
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

            if (startButton == null && !introIsVisible && homeLabels.any { label ->
                    device.findObjects(By.text(label)).any { isOnScreen(it.visibleBounds, device) }
                }
            ) {
                device.waitForIdle()
                SystemClock.sleep(500L)
                val introAppeared = startLabels.any { label ->
                    device.findObjects(By.text(label)).any { isOnScreen(it.visibleBounds, device) }
                }
                if (!introAppeared) {
                    markProgress("Home is visible after sign-in")
                    return
                }
            }

            if (signInFailureLabels.any { label ->
                    device.findObjects(By.text(label)).any { isOnScreen(it.visibleBounds, device) }
                }
            ) {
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
        val attempts = if (scrollIfNeeded) 6 else 1
        repeat(attempts) {
            val candidates = labels.flatMap { label -> device.findObjects(By.text(label)) }
                .filter { isOnScreen(it.visibleBounds, device) }
            val target = when {
                bottomMost -> candidates.maxByOrNull { it.visibleBounds.bottom }
                topMost -> candidates.minByOrNull { it.visibleBounds.top }
                else -> candidates.firstOrNull()
            }
            if (target != null) {
                target.click()
                device.waitForIdle()
                markProgress("Tapped screen text: $labelSummary")
                return
            }
            if (scrollIfNeeded) {
                device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 3, 6)
                device.waitForIdle()
            }
        }
        markProgress("Could not tap visible text: $labelSummary")
        fail("Could not tap visible text: $labelSummary")
    }

    private fun waitForAnyText(vararg labels: String) {
        val labelSummary = labels.joinToString(" / ")
        markProgress("Waiting for screen text: $labelSummary")
        val deadline = SystemClock.uptimeMillis() + pageWaitMs
        val device = checkNotNull(deviceForWait)
        while (SystemClock.uptimeMillis() < deadline) {
            val found = labels.any { label ->
                device.findObjects(By.text(label)).any { isOnScreen(it.visibleBounds, device) }
            }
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

    private fun visibleTextSummary(device: UiDevice): String =
        device.findObjects(By.text(Pattern.compile("(?s).+")))
            .asSequence()
            .filter { node ->
                runCatching {
                    node.className != "android.widget.EditText" && isOnScreen(node.visibleBounds, device)
                }.getOrDefault(false)
            }
            .mapNotNull { node ->
                runCatching { node.text?.trim()?.takeIf(String::isNotEmpty) }.getOrNull()
            }
            .distinct()
            .take(24)
            .joinToString(" | ") { it.take(120) }
            .ifEmpty { "<none>" }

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

    private fun awaitObject(device: UiDevice, selector: BySelector, description: String): UiObject2 {
        markProgress("Waiting for $description")
        val deadline = SystemClock.uptimeMillis() + pageWaitMs
        while (SystemClock.uptimeMillis() < deadline) {
            val found = device.findObject(selector)
            if (found != null && isOnScreen(found.visibleBounds, device)) {
                markProgress("Found $description")
                return found
            }
            SystemClock.sleep(250L)
        }
        markProgress("Timed out waiting for $description")
        fail("Timed out waiting for $description.")
        error("unreachable")
    }

    private fun returnToHome(device: UiDevice) {
        markProgress("Returning to Home")
        repeat(3) {
            val homeDock = device.findObjects(By.text("Home"))
                .plus(device.findObjects(By.text("Accueil")))
                .plus(device.findObjects(By.text("الرئيسية")))
                .filter { isOnScreen(it.visibleBounds, device) }
                .maxByOrNull { it.visibleBounds.bottom }
            if (homeDock != null && homeDock.visibleBounds.bottom > device.displayHeight * 3 / 4) {
                markProgress("Returned to Home")
                return
            }
            device.pressBack()
            device.waitForIdle()
        }
        clickDock(device, "Home", "Accueil", "الرئيسية")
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
        assertTrue("Could not capture $title.", device.takeScreenshot(output))
        assertTrue("Screenshot $fileName is empty.", output.length() > 0L)
        markProgress("Saved $fileName")
        manifest += JSONObject()
            .put("file", fileName)
            .put("title", title)
            .put("section", section)
        Log.i("VisualReviewCapture", "Captured $fileName")
    }

    private fun isOnScreen(bounds: Rect, device: UiDevice): Boolean =
        bounds.width() > 0 && bounds.height() > 0 && bounds.bottom > 0 && bounds.top < device.displayHeight
}

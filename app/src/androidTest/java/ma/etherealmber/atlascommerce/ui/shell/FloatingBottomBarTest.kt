package ma.etherealmber.atlascommerce.ui.shell

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import ma.etherealmber.atlascommerce.core.AppLanguage
import ma.etherealmber.atlascommerce.core.ThemeMode
import ma.etherealmber.atlascommerce.ui.components.LocalAtlasAnimationsEnabled
import ma.etherealmber.atlascommerce.ui.i18n.LocalAtlasLanguage
import ma.etherealmber.atlascommerce.ui.theme.AtlasTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FloatingBottomBarTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun everyDestinationIncludingScanKeepsAStableInDockSelectionTarget() {
        var selected by mutableStateOf(MainTab.HOME)
        compose.setContent {
            AtlasTheme(themeMode = ThemeMode.LIGHT) {
                CompositionLocalProvider(
                    LocalAtlasLanguage provides AppLanguage.ENGLISH,
                    LocalAtlasAnimationsEnabled provides false,
                ) {
                    AtlasFloatingBottomBar(
                        tabs = listOf(MainTab.HOME, MainTab.PRODUCTS, MainTab.SCAN, MainTab.BALANCE, MainTab.EMPLOYEES),
                        selected = selected,
                        onSelect = { selected = it },
                    )
                }
            }
        }

        val homeCenter = compose.onNodeWithText("Home").fetchSemanticsNode().boundsInRoot.center
        val productsCenter = compose.onNodeWithText("Products").fetchSemanticsNode().boundsInRoot.center
        val scanCenter = compose.onNodeWithText("Scan").fetchSemanticsNode().boundsInRoot.center

        compose.onNodeWithText("Home").assertIsSelected().performClick()
        compose.onNodeWithText("Products").assertIsNotSelected().performClick()
        compose.runOnIdle { assertEquals(MainTab.PRODUCTS, selected) }
        compose.onNodeWithText("Products").assertIsSelected()
        assertEquals(homeCenter, compose.onNodeWithText("Home").fetchSemanticsNode().boundsInRoot.center)
        assertEquals(productsCenter, compose.onNodeWithText("Products").fetchSemanticsNode().boundsInRoot.center)

        compose.onNodeWithText("Scan").assertIsNotSelected().performClick()
        compose.runOnIdle { assertEquals(MainTab.SCAN, selected) }
        compose.onNodeWithText("Scan").assertIsSelected()
        assertEquals(scanCenter, compose.onNodeWithText("Scan").fetchSemanticsNode().boundsInRoot.center)
        assertEquals(
            scanCenter.x,
            compose.onNodeWithTag("floating-bottom-bar-selected-indicator").fetchSemanticsNode().boundsInRoot.center.x,
            1f,
        )
        assertEquals(homeCenter, compose.onNodeWithText("Home").fetchSemanticsNode().boundsInRoot.center)
    }

    @Test
    fun arabicLayoutMirrorsTabOrderAndKeepsScanSelectionInItsDockSlot() {
        var selected by mutableStateOf(MainTab.HOME)
        compose.setContent {
            AtlasTheme(themeMode = ThemeMode.LIGHT) {
                CompositionLocalProvider(
                    LocalAtlasLanguage provides AppLanguage.ARABIC,
                    LocalAtlasAnimationsEnabled provides false,
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                ) {
                    AtlasFloatingBottomBar(
                        tabs = listOf(MainTab.HOME, MainTab.PRODUCTS, MainTab.SCAN, MainTab.BALANCE, MainTab.EMPLOYEES),
                        selected = selected,
                        onSelect = { selected = it },
                    )
                }
            }
        }

        val homeCenter = compose.onNodeWithText("الرئيسية").fetchSemanticsNode().boundsInRoot.center
        val scanCenter = compose.onNodeWithText("المسح").fetchSemanticsNode().boundsInRoot.center
        assertTrue(homeCenter.x > scanCenter.x)

        compose.onNodeWithText("المسح").assertIsNotSelected().performClick()
        compose.runOnIdle { assertEquals(MainTab.SCAN, selected) }
        compose.onNodeWithText("المسح").assertIsSelected()
        assertEquals(scanCenter, compose.onNodeWithText("المسح").fetchSemanticsNode().boundsInRoot.center)
        assertEquals(
            scanCenter.x,
            compose.onNodeWithTag("floating-bottom-bar-selected-indicator").fetchSemanticsNode().boundsInRoot.center.x,
            1f,
        )
        assertEquals(homeCenter, compose.onNodeWithText("الرئيسية").fetchSemanticsNode().boundsInRoot.center)
    }
}

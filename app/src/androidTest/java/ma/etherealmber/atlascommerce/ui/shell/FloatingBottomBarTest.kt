package ma.etherealmber.atlascommerce.ui.shell

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import ma.etherealmber.atlascommerce.core.AppLanguage
import ma.etherealmber.atlascommerce.core.ThemeMode
import ma.etherealmber.atlascommerce.ui.components.LocalAtlasAnimationsEnabled
import ma.etherealmber.atlascommerce.ui.i18n.LocalAtlasLanguage
import ma.etherealmber.atlascommerce.ui.theme.AtlasTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FloatingBottomBarTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun raisedSelectionRemainsASelectableTabAndMovesWithSelection() {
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

        compose.onNodeWithText("Home").assertIsSelected().performClick()
        compose.onNodeWithText("Products").assertIsNotSelected().performClick()
        compose.runOnIdle { assertEquals(MainTab.PRODUCTS, selected) }
        compose.onNodeWithText("Products").assertIsSelected()
    }
}

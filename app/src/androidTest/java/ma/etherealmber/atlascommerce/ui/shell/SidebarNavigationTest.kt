package ma.etherealmber.atlascommerce.ui.shell

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import ma.etherealmber.atlascommerce.core.ThemeMode
import ma.etherealmber.atlascommerce.ui.components.LocalAtlasAnimationsEnabled
import ma.etherealmber.atlascommerce.ui.components.LocalSystemAnimatorEnabled
import ma.etherealmber.atlascommerce.ui.theme.AtlasTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SidebarNavigationTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun expandedBrandRemainsVisibleWithoutACollapseControl() {
        compose.setContent {
            AtlasTheme(themeMode = ThemeMode.LIGHT) {
                CompositionLocalProvider(
                    LocalAtlasAnimationsEnabled provides false,
                    LocalSystemAnimatorEnabled provides false,
                ) {
                    AtlasSidebarBrand(expanded = true)
                }
            }
        }

        compose.onAllNodesWithContentDescription("Atlas Commerce", useUnmergedTree = true)
            .get(0)
            .assertIsDisplayed()
            .assertHasNoClickAction()
        compose.onNodeWithContentDescription("Appuyez deux fois pour réduire la navigation", useUnmergedTree = true)
            .assertDoesNotExist()
    }

    @Test
    fun compactBrandKeepsAtlasMarkVisibleWithoutACollapseControl() {
        compose.setContent {
            AtlasTheme(themeMode = ThemeMode.LIGHT) {
                CompositionLocalProvider(
                    LocalAtlasAnimationsEnabled provides false,
                    LocalSystemAnimatorEnabled provides false,
                ) {
                    AtlasSidebarBrand(expanded = false)
                }
            }
        }

        compose.onAllNodesWithContentDescription("Atlas Commerce", useUnmergedTree = true)
            .get(1)
            .assertIsDisplayed()
            .assertHasNoClickAction()
        compose.onNodeWithContentDescription("Double-tap to expand navigation", useUnmergedTree = true)
            .assertDoesNotExist()
    }
}

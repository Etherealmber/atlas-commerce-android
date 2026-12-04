package ma.etherealmber.atlascommerce.ui.shell

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import ma.etherealmber.atlascommerce.core.ThemeMode
import ma.etherealmber.atlascommerce.ui.components.LocalAtlasAnimationsEnabled
import ma.etherealmber.atlascommerce.ui.components.LocalSystemAnimatorEnabled
import ma.etherealmber.atlascommerce.ui.theme.AtlasTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
class SidebarNavigationTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun logoSingleTapDoesNotCollapseTheSidebar() {
        val toggleCount = AtomicInteger()
        var expanded by mutableStateOf(true)
        compose.setContent {
            AtlasTheme(themeMode = ThemeMode.LIGHT) {
                CompositionLocalProvider(
                    LocalAtlasAnimationsEnabled provides false,
                    LocalSystemAnimatorEnabled provides false,
                ) {
                    AtlasSidebarBrand(
                        expanded = expanded,
                        canCollapse = true,
                        onToggleCollapse = { toggleCount.incrementAndGet(); expanded = !expanded },
                    )
                }
            }
        }

        compose.onNodeWithContentDescription("Appuyez deux fois pour réduire la navigation", useUnmergedTree = true)
            .performTouchInput { click() }

        compose.runOnIdle {
            assertTrue(expanded)
            assertEquals(0, toggleCount.get())
        }
    }

    @Test
    fun logoDoubleTapTogglesTheSidebarAndKeepsAtlasMarkVisible() {
        val toggleCount = AtomicInteger()
        var expanded by mutableStateOf(true)
        compose.setContent {
            AtlasTheme(themeMode = ThemeMode.LIGHT) {
                CompositionLocalProvider(
                    LocalAtlasAnimationsEnabled provides false,
                    LocalSystemAnimatorEnabled provides false,
                ) {
                    AtlasSidebarBrand(
                        expanded = expanded,
                        canCollapse = true,
                        onToggleCollapse = { toggleCount.incrementAndGet(); expanded = !expanded },
                    )
                }
            }
        }

        compose.onNodeWithContentDescription("Appuyez deux fois pour réduire la navigation", useUnmergedTree = true)
            .performTouchInput { doubleClick() }

        compose.waitForIdle()
        compose.runOnIdle {
            assertFalse(expanded)
            assertEquals(1, toggleCount.get())
        }
        compose.onAllNodesWithContentDescription("Atlas Commerce", useUnmergedTree = true)
            .get(1)
            .assertIsDisplayed()
    }
}

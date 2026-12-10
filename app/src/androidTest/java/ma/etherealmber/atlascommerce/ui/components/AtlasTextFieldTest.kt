package ma.etherealmber.atlascommerce.ui.components

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import ma.etherealmber.atlascommerce.core.ThemeMode
import ma.etherealmber.atlascommerce.ui.icons.AtlasIcons as Icons
import ma.etherealmber.atlascommerce.ui.theme.AtlasTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AtlasTextFieldTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun optionalTrailingActionIsAccessibleAndRespondsToTap() {
        var actionTapped = false
        compose.setContent {
            AtlasTheme(themeMode = ThemeMode.LIGHT) {
                AtlasTextField(
                    value = "EAN-123456",
                    onValueChange = {},
                    label = "Rechercher un produit",
                    trailingAction = {
                        IconButton(onClick = { actionTapped = true }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                        }
                    },
                )
            }
        }

        compose.onNodeWithContentDescription("Clear search").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(actionTapped) }
    }
}

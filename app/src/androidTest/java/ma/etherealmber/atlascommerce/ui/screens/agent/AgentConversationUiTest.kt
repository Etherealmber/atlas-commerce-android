package ma.etherealmber.atlascommerce.ui.screens.agent

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.fetchSemanticsNode
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import ma.etherealmber.atlascommerce.core.AppLanguage
import ma.etherealmber.atlascommerce.core.ThemeMode
import ma.etherealmber.atlascommerce.data.model.AgentThreadSummaryDto
import ma.etherealmber.atlascommerce.ui.components.AtlasMarkdown
import ma.etherealmber.atlascommerce.ui.theme.AtlasTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AgentConversationUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun loadingStateShowsConversationLoadingCopy() {
        compose.setContent {
            AtlasTheme(themeMode = ThemeMode.LIGHT) {
                AgentStartupLoadingCard()
            }
        }

        compose.onNodeWithText("Chargement de votre discussion…").assertIsDisplayed()
        compose.onNodeWithText("Atlas prépare votre espace de travail.").assertIsDisplayed()
    }

    @Test
    fun assistantReplyRendersMarkdownParagraphsAndBulletsInDarkTheme() {
        compose.setContent {
            AtlasTheme(themeMode = ThemeMode.DARK) {
                ChatBubbleRow(
                    message = AgentViewModel.ChatMessage(
                        fromUser = false,
                        text = "Réponse lisible.\n\n- Première puce\n- Deuxième puce",
                    ),
                    approvingId = null,
                    onCopy = {},
                    onApprove = {},
                )
            }
        }

        compose.onNodeWithText("Réponse lisible.").assertIsDisplayed()
        compose.onNodeWithText("Première puce").assertIsDisplayed()
        compose.onNodeWithText("Deuxième puce").assertIsDisplayed()
    }

    @Test
    fun nestedMarkdownItemsUseIncreasingIndentAndKeepSiblingAtParentLevel() {
        compose.setContent {
            AtlasTheme(themeMode = ThemeMode.LIGHT) {
                AtlasMarkdown("- Parent item\n  - Nested child\n    - Deeper child\n- Sibling")
            }
        }

        val parentLeft = compose.onNodeWithText("Parent item").fetchSemanticsNode().boundsInRoot.left
        val nestedLeft = compose.onNodeWithText("Nested child").fetchSemanticsNode().boundsInRoot.left
        val deeperLeft = compose.onNodeWithText("Deeper child").fetchSemanticsNode().boundsInRoot.left
        val siblingLeft = compose.onNodeWithText("Sibling").fetchSemanticsNode().boundsInRoot.left
        assertTrue(nestedLeft > parentLeft)
        assertTrue(deeperLeft > nestedLeft)
        assertTrue(siblingLeft < nestedLeft)
    }

    @Test
    fun historyRowShowsRemoteThreadAndSelectsOnlyOnUserTap() {
        var selected = false
        compose.setContent {
            AtlasTheme(themeMode = ThemeMode.LIGHT) {
                AgentHistoryThreadRow(
                    thread = AgentThreadSummaryDto(id = "t-remote", title = "Discussion distante"),
                    isCurrent = false,
                    deleting = false,
                    sendingCurrent = false,
                    language = AppLanguage.FRENCH,
                    onSelect = { selected = true },
                    onDelete = {},
                )
            }
        }

        compose.onNodeWithText("Discussion distante").assertIsDisplayed()
        compose.onNodeWithText("Synchronisée au compte").assertIsDisplayed()
        compose.onNodeWithText("Discussion distante").performClick()
        compose.runOnIdle { assertTrue(selected) }
    }

    @Test
    fun conflictOffersExplicitReloadOrSeparateCopy() {
        var reload = false
        var copy = false
        compose.setContent {
            AtlasTheme(themeMode = ThemeMode.LIGHT) {
                AgentConversationErrorActions(
                    conflict = true,
                    showRetry = false,
                    showKeepCopy = true,
                    onReload = { reload = true },
                    onRetry = {},
                    onKeepCopy = { copy = true },
                )
            }
        }

        compose.onNodeWithText("Recharger la version serveur").assertIsDisplayed().performClick()
        compose.onNodeWithText("Garder une copie séparée").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(reload && copy) }
    }

    @Test
    fun serviceUnavailableKeepsErrorVisibleAndExposesManualRetry() {
        var retry = false
        val error = "Le service Atlas Agent est temporairement indisponible (503). Réessayez."
        compose.setContent {
            AtlasTheme(themeMode = ThemeMode.LIGHT) {
                Column {
                    androidx.compose.material3.Text(error)
                    AgentConversationErrorActions(
                        conflict = false,
                        showRetry = true,
                        showKeepCopy = false,
                        onReload = {},
                        onRetry = { retry = true },
                        onKeepCopy = {},
                    )
                }
            }
        }

        compose.onNodeWithText(error).assertIsDisplayed()
        compose.onNodeWithText("Réessayer").assertIsDisplayed().performClick()
        compose.onNodeWithText(error).assertIsDisplayed()
        compose.runOnIdle { assertTrue(retry) }
    }
}

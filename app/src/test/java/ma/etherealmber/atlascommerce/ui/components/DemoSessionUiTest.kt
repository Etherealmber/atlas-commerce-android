package ma.etherealmber.atlascommerce.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoSessionUiTest {
    @Test
    fun `start prompt is shown only for a new unseen demo session`() {
        assertTrue(shouldShowDemoStartPrompt(demoState = "new", introSeen = false))
        assertFalse(shouldShowDemoStartPrompt(demoState = "new", introSeen = true))
        assertFalse(shouldShowDemoStartPrompt(demoState = "new", introSeen = false, reopened = true))
        assertFalse(shouldShowDemoStartPrompt(demoState = "active", introSeen = false))
        assertFalse(shouldShowDemoStartPrompt(demoState = null, introSeen = false))
    }
}

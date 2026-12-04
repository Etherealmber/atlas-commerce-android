package ma.etherealmber.atlascommerce.ui.components

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabletNavigationLayoutTest {
    @Test
    fun `sidebar width matches the shell breakpoints`() {
        assertEquals(0, TabletNavigationLayout.sidebarWidthDp(windowWidthDp = 599, collapsed = false))
        assertEquals(76, TabletNavigationLayout.sidebarWidthDp(windowWidthDp = 600, collapsed = false))
        assertEquals(76, TabletNavigationLayout.sidebarWidthDp(windowWidthDp = 839, collapsed = false))
        assertEquals(264, TabletNavigationLayout.sidebarWidthDp(windowWidthDp = 840, collapsed = false))
        assertEquals(76, TabletNavigationLayout.sidebarWidthDp(windowWidthDp = 1200, collapsed = true))
    }

    @Test
    fun `tablet shell toolbar remains visible for toolbar destinations such as Agent`() {
        assertTrue(
            TabletNavigationLayout.shouldShowShellTopBar(
                isTablet = true,
                isForeground = true,
                tabletDestinationHasTopBar = true,
                profileDetailActive = false,
                nestedPageActive = false,
            ),
        )
        assertFalse(
            TabletNavigationLayout.shouldShowShellTopBar(
                isTablet = true,
                isForeground = true,
                tabletDestinationHasTopBar = false,
                profileDetailActive = false,
                nestedPageActive = false,
            ),
        )
        assertFalse(
            TabletNavigationLayout.shouldShowShellTopBar(
                isTablet = true,
                isForeground = true,
                tabletDestinationHasTopBar = true,
                profileDetailActive = false,
                nestedPageActive = true,
            ),
        )
        assertTrue(
            TabletNavigationLayout.shouldShowShellTopBar(
                isTablet = false,
                isForeground = true,
                tabletDestinationHasTopBar = false,
                profileDetailActive = false,
                nestedPageActive = false,
            ),
        )
        assertTrue(TabletNavigationLayout.shouldShowFloatingPageTopBar(windowWidthDp = 599))
        assertFalse(TabletNavigationLayout.shouldShowFloatingPageTopBar(windowWidthDp = 600))
    }

    @Test
    fun `only tablet pages with a pinned toolbar use scaffold top inset`() {
        assertTrue(
            TabletNavigationLayout.shouldUseScaffoldContentTopInset(
                isTablet = true,
                hasPinnedTopBar = true,
            ),
        )
        assertFalse(
            TabletNavigationLayout.shouldUseScaffoldContentTopInset(
                isTablet = true,
                hasPinnedTopBar = false,
            ),
        )
        assertFalse(
            TabletNavigationLayout.shouldUseScaffoldContentTopInset(
                isTablet = false,
                hasPinnedTopBar = true,
            ),
        )
    }

    @Test
    fun `pinned toolbar inset applies to page content but not sidebar`() {
        val statusBarInset = 24.dp
        val pinnedToolbarInset = 80.dp

        assertEquals(
            pinnedToolbarInset,
            TabletNavigationLayout.pageContentTopInsetDp(
                isTablet = true,
                hasPinnedTopBar = true,
                safeTopInset = statusBarInset,
                scaffoldTopInset = pinnedToolbarInset,
            ),
        )
        assertEquals(statusBarInset, TabletNavigationLayout.sidebarContentTopInsetDp(statusBarInset))
        assertEquals(
            statusBarInset,
            TabletNavigationLayout.pageContentTopInsetDp(
                isTablet = true,
                hasPinnedTopBar = false,
                safeTopInset = statusBarInset,
                scaffoldTopInset = pinnedToolbarInset,
            ),
        )
        assertEquals(
            statusBarInset,
            TabletNavigationLayout.pageContentTopInsetDp(
                isTablet = false,
                hasPinnedTopBar = true,
                safeTopInset = statusBarInset,
                scaffoldTopInset = pinnedToolbarInset,
            ),
        )
    }

    @Test
    fun `notification enable prompt is suppressed after dismissal or permission grant`() {
        assertTrue(shouldShowNotificationEnablePrompt(notificationsEnabled = false, dismissed = false))
        assertFalse(shouldShowNotificationEnablePrompt(notificationsEnabled = false, dismissed = true))
        assertFalse(shouldShowNotificationEnablePrompt(notificationsEnabled = true, dismissed = false))
    }
}

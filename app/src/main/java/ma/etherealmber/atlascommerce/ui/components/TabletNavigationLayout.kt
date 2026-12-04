package ma.etherealmber.atlascommerce.ui.components

import androidx.compose.ui.unit.Dp

/** Shared tablet breakpoint and sidebar widths used by the shell and root-level page overlays. */
internal object TabletNavigationLayout {
    const val RAIL_BREAKPOINT_DP = 600
    const val EXPANDED_BREAKPOINT_DP = 840
    const val RAIL_WIDTH_DP = 76
    const val EXPANDED_WIDTH_DP = 264

    fun sidebarWidthDp(windowWidthDp: Int, collapsed: Boolean): Int = when {
        windowWidthDp < RAIL_BREAKPOINT_DP -> 0
        windowWidthDp >= EXPANDED_BREAKPOINT_DP && !collapsed -> EXPANDED_WIDTH_DP
        else -> RAIL_WIDTH_DP
    }

    fun shouldShowShellTopBar(
        isTablet: Boolean,
        isForeground: Boolean,
        tabletDestinationHasTopBar: Boolean,
        profileDetailActive: Boolean,
        nestedPageActive: Boolean,
    ): Boolean = isForeground && !profileDetailActive && !nestedPageActive &&
        (!isTablet || tabletDestinationHasTopBar)

    fun shouldShowFloatingPageTopBar(windowWidthDp: Int): Boolean =
        windowWidthDp < RAIL_BREAKPOINT_DP

    /** Pinned tablet bars consume page space; mobile floating bars keep their overlay spacing. */
    fun shouldUseScaffoldContentTopInset(isTablet: Boolean, hasPinnedTopBar: Boolean): Boolean =
        isTablet && hasPinnedTopBar

    /** Page safe spacing follows the pinned app bar; it is deliberately separate from the rail. */
    fun pageContentTopInsetDp(
        isTablet: Boolean,
        hasPinnedTopBar: Boolean,
        safeTopInset: Dp,
        scaffoldTopInset: Dp,
    ): Dp = if (shouldUseScaffoldContentTopInset(isTablet, hasPinnedTopBar)) {
        scaffoldTopInset
    } else {
        safeTopInset
    }

    /** Navigation belongs to the shell and must never inherit a page's pinned-toolbar inset. */
    fun sidebarContentTopInsetDp(safeTopInset: Dp): Dp = safeTopInset
}

/** Keep a dismissed prompt hidden until permission state is rechecked on Activity resume. */
internal fun shouldShowNotificationEnablePrompt(notificationsEnabled: Boolean, dismissed: Boolean): Boolean =
    !notificationsEnabled && !dismissed

package ma.etherealmber.atlascommerce.ui.screens.scan

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Breathing room above the floating phone dock; tablets use the sidebar and need none. */
internal fun scanDockClearanceDp(hasFloatingBottomDock: Boolean): Dp =
    if (hasFloatingBottomDock) 16.dp else 0.dp

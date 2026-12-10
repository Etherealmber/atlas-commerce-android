package ma.etherealmber.atlascommerce.ui.components

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class FloatingDockInsetsTest {
    @Test
    fun `phone dock scroll clearance includes the live system navigation inset`() {
        assertEquals(
            140.dp,
            atlasFloatingDockContentPaddingDp(showBottomNavigation = true, navigationBarsInset = 24.dp),
        )
        assertEquals(
            152.dp,
            atlasFloatingDockContentPaddingDp(showBottomNavigation = true, navigationBarsInset = 36.dp),
        )
    }

    @Test
    fun `tablet sidebar layout does not reserve floating dock space`() {
        assertEquals(
            0.dp,
            atlasFloatingDockContentPaddingDp(showBottomNavigation = false, navigationBarsInset = 36.dp),
        )
    }
}

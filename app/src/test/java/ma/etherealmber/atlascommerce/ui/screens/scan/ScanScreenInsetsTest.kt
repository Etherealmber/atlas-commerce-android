package ma.etherealmber.atlascommerce.ui.screens.scan

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class ScanScreenInsetsTest {
    @Test
    fun `phone scan page keeps a breathing gap above the floating dock`() {
        assertEquals(16.dp, scanDockClearanceDp(hasFloatingBottomDock = true))
    }

    @Test
    fun `tablet scan page has no floating dock clearance`() {
        assertEquals(0.dp, scanDockClearanceDp(hasFloatingBottomDock = false))
    }
}

package ma.etherealmber.atlascommerce.ui.screens.balance

import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AvailableFinancePeriodsTest {
    @Test
    fun `period range contains only the latest 24 months and rolls across years`() {
        val anchor = YearMonth.of(2026, 1)
        val periods = availableFinancePeriods(anchor)

        assertEquals(24, periods.size)
        assertEquals(anchor, periods.first())
        assertEquals(YearMonth.of(2024, 2), periods.last())
        assertTrue(YearMonth.of(2025, 12) in periods)
        assertFalse(YearMonth.of(2026, 2) in periods)
        assertFalse(YearMonth.of(2024, 1) in periods)
        assertEquals(listOf(2026, 2025, 2024), periods.map { it.year }.distinct())
    }
}

package dev.cwd.accountpal.rn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SplitwiseDateTest {
    @Test fun movesAcrossYearBoundariesInBothDirections() {
        val target = SplitwiseDate("2026-12-02")
        assertEquals(0, target.monthsFrom("December 2026"))
        assertEquals(-1, target.monthsFrom("January 2027"))
        assertEquals(13, target.monthsFrom("November 2025"))
        assertNull(target.monthsFrom("Unknown month"))
    }

    @Test fun ignoresDaysFromNovemberAndJanuaryInDecemberGrid() {
        val days = listOf(29, 30) + (1..31) + (1..9)
        assertEquals(3, SplitwiseDate("2026-12-02").indexInGrid(days))
        assertEquals(31, SplitwiseDate("2026-12-30").indexInGrid(days))
    }

    @Test fun requiresCompleteLeapMonth() {
        val target = SplitwiseDate("2028-02-29")
        assertEquals(30, target.indexInGrid(listOf(30, 31) + (1..29)))
        assertNull(target.indexInGrid((1..28).toList()))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidDate() {
        SplitwiseDate("2026-02-29")
    }
}

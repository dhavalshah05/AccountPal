package dev.cwd.accountpal.api.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.LocalDate

class DateUtilsTest {
    @Test
    fun todayChangesAtMidnightInIndia() {
        val clock = object : Clock {
            var instant = Instant.parse("2026-12-27T18:29:59Z")
            override fun now() = instant
        }
        assertEquals(LocalDate(2026, 12, 27), todayInIndia(clock))
        clock.instant = Instant.parse("2026-12-27T18:30:00Z")
        assertEquals(LocalDate(2026, 12, 28), todayInIndia(clock))
    }
}

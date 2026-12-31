package dev.cwd.accountpal.api.common

import kotlin.time.Clock
import kotlinx.datetime.FixedOffsetTimeZone
import kotlinx.datetime.LocalDate
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.todayIn

private val india = FixedOffsetTimeZone(UtcOffset(hours = 5, minutes = 30))

fun todayInIndia(clock: Clock = Clock.System): LocalDate = clock.todayIn(india)

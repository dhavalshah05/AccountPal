package dev.cwd.accountpal.api.reports

import dev.cwd.accountpal.api.common.ReportAmount
import kotlin.test.Test
import kotlin.test.assertEquals

class AccountBalanceTest {
    private fun side(net: String) = AccountBalance("Cash", requireNotNull(ReportAmount.parse(net))).side

    @Test
    fun signDeterminesTheBalanceSide() {
        assertEquals(BalanceSide.CREDIT, side("-1"))
        assertEquals(BalanceSide.DEBIT, side("1"))
        assertEquals(BalanceSide.SETTLED, side("0"))
        assertEquals(BalanceSide.SETTLED, side("-0"))
    }
}

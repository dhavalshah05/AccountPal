package dev.cwd.accountpal.feature.reports.balances

import dev.cwd.accountpal.api.reports.AccountBalance

enum class BalanceSortOrder {
    NAME_ASC,
    NAME_DESC,
    HIGHEST_BALANCE,
    LOWEST_BALANCE,
}

private val byName = compareBy<AccountBalance, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
    .thenBy { it.name }
private val byAmount = Comparator<AccountBalance> { a, b -> a.net.compareMagnitude(b.net) }

internal fun List<AccountBalance>.sortedByOrder(order: BalanceSortOrder): List<AccountBalance> =
    when (order) {
        BalanceSortOrder.NAME_ASC -> sortedWith(byName)
        BalanceSortOrder.NAME_DESC -> sortedWith(byName.reversed())
        BalanceSortOrder.HIGHEST_BALANCE -> sortedWith(byAmount.reversed().then(byName))
        BalanceSortOrder.LOWEST_BALANCE -> sortedWith(byAmount.then(byName))
    }

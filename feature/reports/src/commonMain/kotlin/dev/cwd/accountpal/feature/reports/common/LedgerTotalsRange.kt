package dev.cwd.accountpal.feature.reports.common

import dev.cwd.accountpal.api.common.DateRange

/** Remember the last totals filter across accounts in the signed-in workspace. */
class LedgerTotalsRange {
    var value = DateRange()
        internal set
}

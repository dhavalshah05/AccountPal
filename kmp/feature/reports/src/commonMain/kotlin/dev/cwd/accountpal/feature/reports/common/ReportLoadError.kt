package dev.cwd.accountpal.feature.reports.common

import dev.cwd.accountpal.api.common.CommonError

sealed interface ReportLoadError {
    data class Common(val error: CommonError) : ReportLoadError
    data object InvalidDateRange : ReportLoadError
}

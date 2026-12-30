@file:OptIn(ExperimentalJsExport::class)

import dev.cwd.accountpal.feature.reports.breakdown.MetricBreakdownViewModel

@JsExport
typealias MetricBreakdownStore = ScreenStore<MetricBreakdownSnapshot, MetricBreakdownActions>

internal fun createBreakdownStore(createViewModel: () -> MetricBreakdownViewModel): MetricBreakdownStore =
    viewModelScreenStore(
        createViewModel = createViewModel,
        state = MetricBreakdownViewModel::state,
        actions = ::MetricBreakdownActions,
        toSnapshot = ::MetricBreakdownSnapshot,
    )

@JsExport
class MetricBreakdownActions internal constructor(private val model: MetricBreakdownViewModel) {
    fun retry() = model.retry()
}

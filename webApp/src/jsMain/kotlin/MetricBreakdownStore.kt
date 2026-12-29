@file:OptIn(ExperimentalJsExport::class)

import dev.cwd.accountpal.feature.reports.breakdown.MetricBreakdownViewModel

@JsExport
typealias MetricBreakdownStore = ScreenStore<MetricBreakdownSnapshot, MetricBreakdownActions>

internal fun createBreakdownStore(model: MetricBreakdownViewModel): MetricBreakdownStore =
    screenStore(model.state, MetricBreakdownActions(model), model::close, ::MetricBreakdownSnapshot)

@JsExport
class MetricBreakdownActions internal constructor(private val model: MetricBreakdownViewModel) {
    fun retry() = model.retry()
}

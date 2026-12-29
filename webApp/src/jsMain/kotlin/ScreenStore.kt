@file:OptIn(ExperimentalJsExport::class)

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@JsExport
class ScreenStore<Snapshot, Actions> internal constructor(
    val actions: Actions,
    private val source: StateFlow<*>,
    private val onClose: () -> Unit,
    private val readSnapshot: () -> Snapshot,
) {
    private val scope = MainScope()

    fun getSnapshot(): Snapshot = readSnapshot()

    fun subscribe(onChange: () -> Unit): () -> Unit {
        // Controlled inputs need synchronous notifications from the UI thread.
        val job = scope.launch(Dispatchers.Unconfined) {
            source.collect { onChange() }
        }
        return { job.cancel() }
    }

    fun close() {
        if (!scope.isActive) return
        scope.cancel()
        onClose()
    }
}

internal fun <State, Snapshot, Actions> screenStore(
    state: StateFlow<State>,
    actions: Actions,
    onClose: () -> Unit,
    toSnapshot: (State) -> Snapshot,
): ScreenStore<Snapshot, Actions> {
    // React compares snapshots by identity, including reads between subscriptions.
    var previous = state.value
    var snapshot = toSnapshot(previous)
    return ScreenStore(actions, state, onClose) {
        val current = state.value
        if (current !== previous) {
            snapshot = toSnapshot(current)
            previous = current
        }
        snapshot
    }
}

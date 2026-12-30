import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.StateFlow

// React can unsubscribe and resubscribe while the same screen store stays alive.
internal inline fun <reified Model : ViewModel, State, Snapshot, Actions> viewModelScreenStore(
    crossinline createViewModel: () -> Model,
    state: (Model) -> StateFlow<State>,
    actions: (Model) -> Actions,
    noinline toSnapshot: (State) -> Snapshot,
): ScreenStore<Snapshot, Actions> {
    val store = ViewModelStore()
    val factory = viewModelFactory {
        initializer<Model> { createViewModel() }
    }
    val model = ViewModelProvider.create(store, factory)[Model::class]
    try {
        return screenStore(state(model), actions(model), store::clear, toSnapshot)
    } catch (failure: Throwable) {
        store.clear()
        throw failure
    }
}

import androidx.lifecycle.ViewModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlinx.coroutines.flow.MutableStateFlow

class ScreenStoreTest {
    private class CounterSnapshot(val count: Int)

    private class CounterViewModel : ViewModel() {
        val state = MutableStateFlow(0)
        var clears = 0

        override fun onCleared() {
            clears++
        }
    }

    @Test
    fun aFailedInitialSnapshotClearsTheViewModel() {
        val model = CounterViewModel()
        val failure = IllegalStateException("Snapshot failed")
        val thrown = assertFailsWith<IllegalStateException> {
            viewModelScreenStore(
                createViewModel = { model },
                state = CounterViewModel::state,
                actions = { Unit },
                toSnapshot = { throw failure },
            )
        }
        assertSame(failure, thrown)
        assertEquals(1, model.clears)
    }

    @Test
    fun mapsOncePerStateEvenWithoutSubscribers() {
        val state = MutableStateFlow(0)
        val store = screenStore(state, actions = { state.value += 1 }, onClose = {}, toSnapshot = ::CounterSnapshot)
        val initial = store.getSnapshot()
        assertSame(initial, store.getSnapshot())

        store.actions()
        val updated = store.getSnapshot()
        assertNotSame(initial, updated)
        assertEquals(1, updated.count)
        assertSame(updated, store.getSnapshot())
        store.close()
    }

    @Test
    fun subscribersReadTheLatestSnapshotAndCanUnsubscribeIndependently() {
        val state = MutableStateFlow(0)
        val store = screenStore(state, actions = { state.value += 1 }, onClose = {}, toSnapshot = ::CounterSnapshot)
        val first = mutableListOf<Int>()
        val second = mutableListOf<Int>()
        val stopFirst = store.subscribe { first.add(store.getSnapshot().count) }
        val stopSecond = store.subscribe { second.add(store.getSnapshot().count) }

        store.actions()
        stopFirst()
        store.actions()
        stopSecond()
        store.actions()

        assertEquals(listOf(0, 1), first)
        assertEquals(listOf(0, 1, 2), second)
        store.close()
    }

    @Test
    fun closeStopsNotificationsAndReleasesOwnerOnce() {
        val state = MutableStateFlow("initial")
        var closes = 0
        val store = screenStore(state, actions = Unit, onClose = { closes++ }) { it }
        val seen = mutableListOf<String>()
        val unsubscribe = store.subscribe { seen.add(store.getSnapshot()) }

        store.close()
        store.close()
        state.value = "late"
        unsubscribe()

        assertEquals(1, closes)
        assertEquals(listOf("initial"), seen)
    }
}

package dev.cwd.accountpal.rn.learning

import android.content.Context
import dev.cwd.accountpal.rn.SessionStore
import dev.cwd.accountpal.rn.SmsQueue
import org.json.JSONObject
import java.util.concurrent.Executors

// One serial queue keeps observations, corrections and resets ordered across RN restarts.
internal object LocalLearning {
    private val worker = Executors.newSingleThreadExecutor()
    private val failed = mutableSetOf<String>()

    fun observe(context: Context, owner: String, body: String) {
        val app = context.applicationContext
        worker.execute {
            try {
                val store = ModelStore(app, owner)
                val state = store.read()
                if (!state.paused) {
                    state.observe(body, System.currentTimeMillis())
                    store.write(state)
                }
            } catch (_: Exception) {
                failed.add(owner)
            }
        }
    }

    fun run(context: Context, owner: String, action: String, value: String, reply: (String?) -> Unit) {
        worker.execute {
            val result = try {
                check(SmsQueue(context).owner == owner)
                val store = ModelStore(context, owner)
                val state = if (action == "reset") store.reset() else store.read()
                val output = when (action) {
                    "test" -> JSONObject().put("score", state.predict(value))
                    "status" -> state.dashboard()
                    "reset" -> {
                        failed.remove(owner)
                        state.dashboard()
                    }
                    else -> {
                        update(state, action, value)
                        store.write(state)
                        state.dashboard()
                    }
                }
                check(SmsQueue(context).owner == owner)
                output.put("captureFailed", owner in failed).toString()
            } catch (_: Exception) {
                null
            }
            reply(result)
        }
    }

    private fun update(state: LearningState, action: String, value: String) {
        when (action) {
            "train" -> state.train(System.currentTimeMillis())
            "pause" -> state.pause(true)
            "resume" -> state.pause(false)
            "expense" -> state.correct(value, true)
            "other" -> state.correct(value, false)
            else -> error("Unknown learning action")
        }
    }
}

private class ModelStore(context: Context, private val owner: String) {
    private val storage = context.getSharedPreferences("local-learning-v1", Context.MODE_PRIVATE)
    private val cipher = SessionStore(context)

    fun read(): LearningState {
        val encrypted = storage.getString(owner, null) ?: return LearningState()
        return LearningState(JSONObject(cipher.decrypt(encrypted)))
    }

    fun reset(): LearningState {
        val paused = runCatching { read().paused }.getOrDefault(true)
        val fresh = LearningState().apply { pause(paused) }
        write(fresh)
        return fresh
    }

    fun write(state: LearningState) {
        val encrypted = cipher.encrypt(state.save())
        check(storage.edit().putString(owner, encrypted).commit())
    }
}

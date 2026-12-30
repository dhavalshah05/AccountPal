package dev.cwd.accountpal.rn.learning

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private const val BATCH_SIZE = 10
private val starter by lazy { ExpenseModel().apply { fit(emptyMap()) } }

internal class LearningState(private val data: JSONObject = JSONObject()) {
    private val rows = data.optJSONObject("rows") ?: JSONObject()
    private val history = data.optJSONArray("history") ?: JSONArray()
    private val examples get() = rows.keys().asSequence().map { rows.getJSONObject(it) }.toList()
    private val active get() = data.optInt("active")
    val paused get() = data.optBoolean("paused")
    private var model: ExpenseModel? = null

    // Reload the accepted weights without training on any newer, pending examples.
    private fun current(): ExpenseModel {
        model?.let { return it }
        val saved = data.optJSONObject("weights")
        if (saved == null) return starter
        val weights = saved.keys().asSequence().associateWith { saved.getDouble(it) }
        return ExpenseModel(weights.toMutableMap()).also { model = it }
    }

    fun save(): String = data.put("rows", rows).put("history", history).toString()

    fun pause(value: Boolean) {
        data.put("paused", value)
        if (!value) trainIfReady(System.currentTimeMillis())
    }

    fun predict(body: String): Double = current().predict(SmsPattern.mask(body))

    fun observe(body: String, now: Long) {
        if (paused) return
        val pattern = SmsPattern.mask(body)
        val score = current().predict(pattern)
        val row = rows.optJSONObject(pattern) ?: JSONObject()
            .put("id", UUID.randomUUID().toString()).put("pattern", pattern)
            .put("expense", true).put("firstScore", score).put("pending", true)
        row.put("score", score).put("version", active).put("time", now)
        row.put("count", row.optInt("count") + 1)
        rows.put(pattern, row)
        trainIfReady(now)
    }

    fun correct(id: String, expense: Boolean) {
        val row = examples.first { it.getString("id") == id }
        if (expense == row.getBoolean("expense")) return
        row.put("expense", expense).put("pending", true)
        trainIfReady(System.currentTimeMillis())
    }

    private fun trainIfReady(now: Long) {
        if (!paused && examples.count { it.getBoolean("pending") } >= BATCH_SIZE) train(now)
    }

    fun train(now: Long) {
        val all = examples
        if (all.none { it.getBoolean("pending") }) return
        val labels = all.associate { it.getString("pattern") to it.getBoolean("expense") }
        val candidate = ExpenseModel().apply { fit(labels) }
        val validation = heldOut(Samples.validation)
        val result = candidate.evaluate(validation)
        val accepted = validation.any { it.expense } && validation.any { !it.expense } &&
            current().evaluate(validation).accepts(result)
        val version = data.optInt("attempts") + 1
        data.put("attempts", version)
        if (accepted) {
            data.put("weights", JSONObject(candidate.snapshot())).put("active", version)
            model = candidate
        }
        for (row in all) row.put("pending", false)
        history.put(JSONObject().put("version", version).put("time", now).put("accepted", accepted)
            .put("formats", labels.size).put("metrics", result.json()))
        if (history.length() > 30) history.remove(0)
    }

    private fun heldOut(samples: List<Example>): List<Example> {
        val seen = (Samples.training.keys + rows.keys().asSequence().toSet()).map(::family).toSet()
        return samples.filterNot { family(it.pattern) in seen }
    }

    fun dashboard(): JSONObject {
        val all = examples.sortedByDescending { it.getLong("time") }
        return JSONObject()
            .put("paused", paused).put("active", active).put("batchSize", BATCH_SIZE)
            .put("shares", all.sumOf { it.getInt("count") })
            .put("pending", all.count { it.getBoolean("pending") })
            .put("seedExpenses", Samples.training.values.count { it })
            .put("seedOthers", Samples.training.values.count { !it })
            .put("examples", JSONArray(all)).put("history", history)
            .put("test", current().evaluate(heldOut(Samples.test)).json())
    }

    private fun Evaluation.json() = JSONObject()
        .put("found", found).put("missed", missed).put("falseAlarms", falseAlarms)
        .put("other", other).put("otpErrors", otpErrors).put("otpCount", otpCount)
}

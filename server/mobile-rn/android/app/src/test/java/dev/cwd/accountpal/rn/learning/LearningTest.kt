package dev.cwd.accountpal.rn.learning

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class LearningTest {
    @Test fun maskingRemovesNamesAmountsContactsAndReferences() {
        val state = LearningState()
        state.observe("INR 253.32 spent at MySecretShop on 12/09/2026 via name@bank ref 98123456 https://hidden.test/secret", 1)
        val pattern = state.dashboard().getJSONArray("examples").getJSONObject(0).getString("pattern")
        assertTrue(pattern.contains("spent"))
        assertFalse(pattern.any { it.isDigit() })
        for (privateText in listOf("mysecretshop", "name", "hidden", "secret", "@bank")) {
            assertFalse(pattern.contains(privateText))
            assertFalse(state.save().contains(privateText))
        }
    }

    @Test fun pausesAndTestPredictionsDoNotCollect() {
        val state = LearningState()
        state.pause(true)
        state.observe("Paid Rs 100", 1)
        val before = state.save()
        state.predict("OTP 123")
        assertEquals(before, state.save())
        assertTrue(LearningState(JSONObject(before)).paused)
        assertEquals(0, state.dashboard().getInt("shares"))
    }

    @Test fun repeatedFormatsKeepFirstPredictionAndCorrections() {
        val state = LearningState()
        val first = state.predict("INR 25 at Cafe")
        state.observe("INR 25 at Cafe", 10)
        val row = state.dashboard().getJSONArray("examples").getJSONObject(0)
        state.correct(row.getString("id"), false)
        state.observe("Rs 56 at Store", 12)
        val data = state.dashboard()
        assertEquals(2, data.getInt("shares"))
        assertEquals(1, data.getInt("pending"))
        assertEquals(1, data.getJSONArray("examples").length())
        assertEquals(first, row.getDouble("firstScore"), 0.0)
        assertFalse(row.getBoolean("expense"))
        state.train(13)
        assertEquals(0, state.dashboard().getInt("pending"))
        val restored = LearningState(JSONObject(state.save()))
        assertEquals(state.predict("Rs 28 at Merchant"), restored.predict("Rs 28 at Merchant"), 1e-9)
    }

    @Test fun tenDistinctSharesTrainOnceAfterScoring() {
        val state = LearningState()
        val terms = listOf("bank", "account", "debit", "credit", "wallet", "atm", "card", "upi", "imps", "neft")
        for ((index, term) in terms.withIndex()) state.observe("Paid Rs 1 from $term", index.toLong())
        val data = state.dashboard()
        assertEquals(1, data.getJSONArray("history").length())
        assertEquals(0, data.getInt("pending"))
        assertEquals(0, data.getJSONArray("examples").getJSONObject(0).getInt("version"))
        assertEquals(1, data.getInt("active"))
        state.train(11)
        assertEquals(1, state.dashboard().getJSONArray("history").length())
        val restored = LearningState(JSONObject(state.save()))
        assertEquals(state.predict("paid by card"), restored.predict("paid by card"), 1e-9)
    }

    @Test fun testFormatsStayOutOfEvaluationAfterSharing() {
        val formats = Samples.training.keys + Samples.validation.map { it.pattern } + Samples.test.map { it.pattern }
        assertEquals(Samples.training.size + Samples.validation.size + Samples.test.size, formats.size)
        val state = LearningState()
        state.observe("Credit card charged INR 850 at store", 1)
        val test = state.dashboard().getJSONObject("test")
        assertEquals(Samples.test.count { it.expense } - 1, test.getInt("found") + test.getInt("missed"))
    }

    @Test fun rejectsMoreErrorsOrMoreOtpFalseAlarms() {
        val current = Evaluation(3, 1, 2, 10, 0, 2)
        assertFalse(current.accepts(current.copy(falseAlarms = 3)))
        assertFalse(current.accepts(current.copy(otpErrors = 1, missed = 0)))
        assertTrue(current.accepts(current.copy(missed = 0)))
    }

    @Test fun newPersonalLabelChangesTheLearnedScoreWithoutAnExpenseKeyword() {
        val pattern = SmsPattern.mask("Cafe receipt 42 via wallet ref 987654")
        val model = ExpenseModel()
        model.fit(emptyMap())
        val original = model.predict(pattern)
        model.fit(mapOf(pattern to true))
        val positive = model.predict(pattern)
        assertTrue(positive > original)
        model.fit(mapOf(pattern to false))
        assertTrue(model.predict(pattern) < original)
    }

    @Test fun pendingSamplesNeverInfluenceTheActiveModelBeforeTraining() {
        val state = LearningState()
        val message = "Bank wallet ref 123 at Cafe"
        val initial = state.predict(message)
        state.observe(message, 1)
        val restored = LearningState(JSONObject(state.save()))
        assertEquals(initial, restored.predict(message), 0.0)
        assertEquals(0, restored.dashboard().getInt("active"))
        assertFalse(restored.dashboard().has("weights"))
    }

    @Test fun rejectionPreservesTheActiveVersionAndWeights() {
        val state = LearningState()
        state.observe("Paid via UPI to merchant Rs 100", 1)
        state.train(2)
        val before = state.dashboard().getInt("active")
        val score = state.predict("Paid via UPI to merchant Rs 100")
        for (sample in Samples.validation.filter { it.expense }) {
            val input = sample.pattern.replace("#", "123").replace("…", "shop")
            state.observe(input, 3)
        }
        state.train(4)
        val restored = LearningState(JSONObject(state.save()))
        val dashboard = restored.dashboard()
        assertFalse(dashboard.getJSONArray("history").getJSONObject(1).getBoolean("accepted"))
        assertEquals(before, dashboard.getInt("active"))
        assertEquals(score, restored.predict("Paid via UPI to merchant Rs 100"), 1e-9)
    }
}

package dev.cwd.accountpal.rn.learning

import java.text.Normalizer
import java.util.Locale
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.random.Random

// Only these common terms and fixed placeholders can survive masking.
// The vocabulary never decides whether a share is accepted or what its label is.
internal object SmsPattern {
    private val words = """
        account acct ac a/c bank card credit debit atm wallet upi pos neft imps rtgs vpa cheque
        spent debited paid payment purchase purchased charged sent transferred withdrawn deducted
        used successful successfully success completed made via towards to from at using transfer
        received credited deposited reversed failed declined unsuccessful cancelled refunded refund
        request requested pending collect approve pay due bill reminder scheduled autopay mandate
        otp pin login sign one time password code passcode verify verification authorize expires
        share do not never valid secure security offer get cashback reward win discount sale
        ref reference id utr txn transaction limit bal balance avl available no ending on date
        your has been is was for if call dispute report block please of the by and in you with
        dr cr amount rs inr
    """.trim().split(Regex("""\s+""")).toSet()
    private val privateParts = Regex("""https?://\S+|www\.\S+|\S+@\S+""")
    private val token = Regex("""a/c|₹|[a-z]+|\d+(?:[.,]\d+)*|[^\s\p{Punct}]+""")

    fun mask(body: String): String {
        val lower = Normalizer.normalize(body.take(4096), Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        val clean = lower.replace(privateParts, " … ")
        val parts = mutableListOf<String>()
        for (match in token.findAll(clean)) {
            val word = match.value
            val part = when {
                word.first().isDigit() -> "#"
                word == "rs" || word == "inr" -> "₹"
                word == "₹" || word in words -> word
                else -> "…"
            }
            if (part == parts.lastOrNull() && (part == "#" || part == "…")) continue
            parts.add(part)
            if (parts.size == 80) break
        }
        return parts.joinToString(" ").ifEmpty { "…" }
    }
}

private fun features(pattern: String): Set<String> {
    val tokens = pattern.split(' ')
    val features = mutableSetOf("bias")
    for (word in tokens) {
        val padded = "^$word$"
        for (length in 3..5) features.addAll(padded.windowed(length))
    }
    tokens.zipWithNext { first, second -> features.add("$first $second") }
    return features
}

internal class ExpenseModel(private val weights: MutableMap<String, Double> = mutableMapOf()) {
    fun snapshot(): Map<String, Double> = weights.toMap()

    fun predict(pattern: String): Double = probability(features(pattern))

    private fun probability(keys: Set<String>): Double {
        val logit = keys.sumOf { weights[it] ?: 0.0 } / sqrt(keys.size.toDouble())
        return 1.0 / (1.0 + exp(-logit))
    }

    // Replay distinct patterns so a correction replaces the earlier label completely.
    fun fit(personal: Map<String, Boolean>) {
        val examples = Samples.training + personal
        val rows = examples.toSortedMap().map { features(it.key) to it.value }
        val positives = rows.count { it.second }
        val random = Random(19)
        weights.clear()
        repeat(24) {
            for ((keys, expense) in rows.shuffled(random)) {
                val target = if (expense) 1.0 else 0.0
                val classSize = if (expense) positives else rows.size - positives
                val balance = rows.size.toDouble() / (2 * classSize)
                val step = 0.5 * balance * (target - probability(keys)) / sqrt(keys.size.toDouble())
                for (key in keys) weights[key] = (weights[key] ?: 0.0) + step
            }
        }
    }
}

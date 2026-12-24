package dev.cwd.accountpal.rn.learning

internal data class Example(val pattern: String, val expense: Boolean, val otp: Boolean = false)

// Ignore the positions of variable amounts, names and identifiers when excluding related formats.
internal fun family(pattern: String) = pattern.split(' ').filterNot { it == "#" || it == "…" || it == "₹" }

internal object Samples {
    private fun expenses(vararg texts: String) = texts.map { Example(SmsPattern.mask(it), true) }
    private fun others(vararg texts: String) = texts.map { Example(SmsPattern.mask(it), false) }
    private fun codes(vararg texts: String) = texts.map { Example(SmsPattern.mask(it), false, true) }

    val training = (
        expenses(
            "Rs 120 spent on card at shop", "Your a/c 123 debited by INR 93 via UPI",
            "Paid ₹50 to shop", "Debit card purchase INR 400 successful",
            "Payment of INR 700 to shop completed", "Transferred Rs 88 from account to shop",
            "Bank account charged ₹35", "Rs 910 withdrawn from ATM",
            "INR 55 sent to shop via UPI", "Card used for Rs 42 at shop",
            "A/c 123 debited for Rs 35 and shop credited UPI ref 42",
            "Transaction of INR 500 using credit card was successful"
        ) + others(
            "Rs 33 credited to account", "Payment received from shop",
            "Your bill of Rs 99 is due", "UPI request to pay Rs 28",
            "Card payment failed", "Transaction declined by bank", "INR 50 refund processed",
            "Offer get cashback on card", "Your payment was reversed",
            "UPI mandate scheduled for tomorrow", "Are we meeting for dinner?", "Sale discount on purchase"
        ) + codes(
            "OTP 123 for payment of INR 800", "Your login code is 234",
            "Use 456 to authorize card transaction", "One time password 123 do not share",
            "Verification code 123 for UPI payment"
        )
    ).associate { it.pattern to it.expense }

    val validation = expenses(
        "Bank card 22 spent Rs 20 at shop on date", "Rs 78 debited from bank account",
        "UPI payment to shop successful", "Rs 51 paid using wallet"
    ) + others(
        "INR 71 received in your bank account", "Transaction failed for Rs 35",
        "Approve UPI request for INR 70", "Get cashback on your bill"
    ) + codes("Your OTP for login is 789", "Do not share code 123 to authorize payment")

    val test = expenses(
        "Credit card charged INR 700 at cafe", "Sent ₹32 from wallet to shop",
        "UPI ref 12 account debited Rs 20", "Rs 84 paid to cafe on date",
        "ATM withdrawal successful Rs 15", "A/c 22 debited and cafe credited INR 40"
    ) + others(
        "Account credited with ₹22 via IMPS", "Card payment of Rs 55 declined",
        "Refund of INR 10 received", "Pay bill before due date",
        "Please approve payment request", "Call me tomorrow"
    ) + codes("OTP 543 for credit card purchase", "Security code for payment 123",
        "Never share your password 654", "Use code 456 to verify your bank login")
}

internal data class Evaluation(
    val found: Int, val missed: Int, val falseAlarms: Int, val other: Int,
    val otpErrors: Int, val otpCount: Int
) {
    fun accepts(candidate: Evaluation): Boolean =
        candidate.otpErrors <= otpErrors && candidate.missed + candidate.falseAlarms <= missed + falseAlarms
}

internal fun ExpenseModel.evaluate(samples: List<Example>): Evaluation {
    val predicted = samples.filter { predict(it.pattern) >= 0.5 }
    val positives = samples.count { it.expense }
    val found = predicted.count { it.expense }
    return Evaluation(found, positives - found, predicted.size - found, samples.size - positives,
        predicted.count { it.otp }, samples.count { it.otp })
}

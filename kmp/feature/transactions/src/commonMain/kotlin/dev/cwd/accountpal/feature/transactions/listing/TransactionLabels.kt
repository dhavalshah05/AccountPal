package dev.cwd.accountpal.feature.transactions.listing

import dev.cwd.accountpal.api.transactions.Transaction

fun Transaction.displayTitle() = description.ifBlank { debitAccountName }

fun Transaction.accountNames() = "$creditAccountName → $debitAccountName"

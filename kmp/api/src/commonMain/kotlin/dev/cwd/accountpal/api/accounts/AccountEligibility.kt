package dev.cwd.accountpal.api.accounts

// An edit can retain the original account on its side even if its settings changed.
fun List<Account>.eligibleForCredit(originalAccountId: String? = null): List<Account> =
    filter { it.canCredit || it.id == originalAccountId }

fun List<Account>.eligibleForDebit(originalAccountId: String? = null): List<Account> =
    filter { it.canDebit || it.id == originalAccountId }

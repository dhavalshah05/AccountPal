package dev.cwd.accountpal.implementation.database

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.implementation.transactions.TransactionRecord
import kotlin.time.Clock
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Instant
import kotlinx.coroutines.sync.Mutex

/** One user's data. Both repositories hold the same mutex while reading or writing it. */
internal class InMemoryDatabase(
    initialAccounts: List<Account> = emptyList(),
    private val clock: Clock = Clock.System,
) {
    internal val mutex = Mutex()
    internal val accounts = initialAccounts.associateBy { it.id }.toMutableMap()
    internal val transactions = mutableMapOf<String, TransactionRecord>()

    private var lastTimestamp = Instant.DISTANT_PAST

    // Under the mutex, distinguish successive writes even when the clock hasn't advanced.
    internal fun nextTimestamp(): Instant {
        lastTimestamp = maxOf(clock.now(), lastTimestamp + 1.nanoseconds)
        return lastTimestamp
    }
}

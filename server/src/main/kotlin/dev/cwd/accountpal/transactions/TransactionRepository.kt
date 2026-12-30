package dev.cwd.accountpal.transactions

import dev.cwd.accountpal.security.CurrentLedgerUser
import org.springframework.jdbc.core.RowMapper
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.Types
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

@Repository
class TransactionRepository(private val jdbcClient: JdbcClient, private val currentUser: CurrentLedgerUser) {
	private val selectTransactions = """
		SELECT entries.id, entries.transaction_date, entries.amount_in_paisa, entries.description,
		       entries.credit_account_id, credit_account.name AS credit_account_name,
		       entries.debit_account_id, debit_account.name AS debit_account_name
		FROM accountpal.transactions entries
		JOIN accountpal.accounts credit_account ON credit_account.id = entries.credit_account_id
		JOIN accountpal.accounts debit_account ON debit_account.id = entries.debit_account_id
		WHERE entries.user_id = :userId AND entries.deleted_at IS NULL
	""".trimIndent()
	private val newestFirst = "ORDER BY entries.transaction_date DESC, entries.created_at DESC, entries.id DESC"

	private val transactionRow = RowMapper<Transaction> { row, _ ->
		Transaction(
			id = row.getObject("id", UUID::class.java),
			date = row.getObject("transaction_date", LocalDate::class.java),
			amountInPaisa = row.getLong("amount_in_paisa"),
			creditAccountId = row.getObject("credit_account_id", UUID::class.java),
			creditAccountName = row.getString("credit_account_name"),
			debitAccountId = row.getObject("debit_account_id", UUID::class.java),
			debitAccountName = row.getString("debit_account_name"),
			description = row.getString("description"),
		)
	}

	fun findAll(startDate: LocalDate?, endDate: LocalDate?): List<Transaction> {
		return ownedQuery(
			"""
				$selectTransactions
				AND (:startDate IS NULL OR entries.transaction_date >= :startDate)
				AND (:endDate IS NULL OR entries.transaction_date <= :endDate)
				$newestFirst
			""".trimIndent()
		)
			.param("startDate", startDate, Types.DATE)
			.param("endDate", endDate, Types.DATE)
			.query(transactionRow)
			.list()
	}

	fun findForAccount(accountId: UUID): List<Transaction> {
		return ownedQuery(
			"""
				$selectTransactions
				AND (entries.credit_account_id = :accountId OR entries.debit_account_id = :accountId)
				$newestFirst
			""".trimIndent()
		)
			.param("accountId", accountId)
			.query(transactionRow)
			.list()
	}

	fun findById(id: UUID, forUpdate: Boolean = false): Transaction? {
		val lock = if (forUpdate) " FOR UPDATE OF entries" else ""
		return ownedQuery("$selectTransactions AND entries.id = :id$lock")
			.param("id", id)
			.query(transactionRow)
			.optional()
			.orElse(null)
	}

	fun insert(date: LocalDate, amountInPaisa: Long, creditAccountId: UUID, debitAccountId: UUID, description: String) {
		ownedQuery(
			"""
				INSERT INTO accountpal.transactions
				    (user_id, transaction_date, amount_in_paisa, credit_account_id, debit_account_id, description)
				VALUES (:userId, :date, :amountInPaisa, :creditAccountId, :debitAccountId, :description)
			""".trimIndent()
		)
			.param("date", date)
			.param("amountInPaisa", amountInPaisa)
			.param("creditAccountId", creditAccountId)
			.param("debitAccountId", debitAccountId)
			.param("description", description)
			.update()
	}

	fun update(
		id: UUID,
		date: LocalDate,
		amountInPaisa: Long,
		creditAccountId: UUID,
		debitAccountId: UUID,
		description: String,
	) {
		ownedQuery(
			"""
				UPDATE accountpal.transactions
				SET transaction_date = :date,
				    amount_in_paisa = :amountInPaisa,
				    credit_account_id = :creditAccountId,
				    debit_account_id = :debitAccountId,
				    description = :description
				WHERE user_id = :userId AND id = :id
			""".trimIndent()
		)
			.param("id", id)
			.param("date", date)
			.param("amountInPaisa", amountInPaisa)
			.param("creditAccountId", creditAccountId)
			.param("debitAccountId", debitAccountId)
			.param("description", description)
			.update()
	}

	fun markDeleted(id: UUID): OffsetDateTime {
		return ownedQuery(
			"""
				UPDATE accountpal.transactions
				SET deleted_at = clock_timestamp()
				WHERE user_id = :userId AND id = :id AND deleted_at IS NULL
				RETURNING deleted_at
			""".trimIndent()
		)
			.param("id", id)
			.query(OffsetDateTime::class.java)
			.single()
	}

	fun restore(id: UUID, deletedAt: OffsetDateTime): Boolean {
		return ownedQuery(
			"""
				UPDATE accountpal.transactions SET deleted_at = NULL
				WHERE user_id = :userId AND id = :id AND deleted_at = :deletedAt
			""".trimIndent()
		)
			.param("id", id)
			.param("deletedAt", deletedAt)
			.update() == 1
	}

	private fun ownedQuery(sql: String) = jdbcClient.sql(sql).param("userId", currentUser.googleId())
}

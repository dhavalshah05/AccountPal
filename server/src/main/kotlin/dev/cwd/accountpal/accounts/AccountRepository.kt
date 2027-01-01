package dev.cwd.accountpal.accounts

import dev.cwd.accountpal.security.CurrentLedgerUser
import org.springframework.jdbc.core.RowMapper
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.Types
import java.time.LocalDate
import java.util.UUID

@Repository
class AccountRepository(private val jdbcClient: JdbcClient, private val currentUser: CurrentLedgerUser) {
	private val accountRow = RowMapper<Account> { row, _ ->
		Account(
			id = row.getObject("id", UUID::class.java),
			name = row.getString("name"),
			enabled = row.getBoolean("enabled"),
			usage = AccountUsage.valueOf(row.getString("usage")),
			accountType = row.getString("account_type")?.let(AccountType::valueOf),
		)
	}

	fun findAll(): List<Account> {
		return ownedQuery("SELECT id, name, enabled, usage, account_type FROM accountpal.accounts WHERE user_id = :userId ORDER BY name")
			.query(accountRow)
			.list()
	}

	fun setupRequired(): Boolean = ownedQuery(
		"SELECT EXISTS (SELECT 1 FROM accountpal.accounts WHERE user_id = :userId AND account_type IS NULL)"
	).query(Boolean::class.javaObjectType).single()

	fun classify(choice: AccountChoice): Boolean {
		return ownedQuery("""
			UPDATE accountpal.accounts SET account_type = :type
			WHERE user_id = :userId AND id = :id AND account_type IS NULL
		""".trimIndent())
			.param("type", choice.accountType.name)
			.param("id", choice.id)
			.update() == 1
	}

	fun closingBalances(end: LocalDate?): List<AccountBalance> =
		reportRows(LedgerDateRange(end = end)).map { it.balance }

	fun reportRows(range: LedgerDateRange): List<ReportRow> {
		return ownedQuery(
			"""
				WITH entries AS (
					SELECT debit_account_id, credit_account_id, amount_in_paisa, transaction_date
					FROM accountpal.transactions
					WHERE user_id = :userId AND deleted_at IS NULL
					  AND (CAST(:endDate AS date) IS NULL OR transaction_date <= :endDate)
				), postings AS (
					SELECT debit_account_id AS account_id, amount_in_paisa AS amount, transaction_date FROM entries
					UNION ALL
					SELECT credit_account_id, -amount_in_paisa, transaction_date FROM entries
				)
				SELECT accounts.id, accounts.name, accounts.account_type,
				       COALESCE(SUM(amount), 0) AS net,
				       COALESCE(SUM(amount) FILTER (
				           WHERE CAST(:startDate AS date) IS NULL OR transaction_date >= :startDate
				       ), 0) AS activity,
				       COUNT(amount) FILTER (
				           WHERE CAST(:startDate AS date) IS NULL OR transaction_date >= :startDate
				       ) > 0 AS has_activity
				FROM accountpal.accounts accounts
				LEFT JOIN postings ON postings.account_id = accounts.id
				WHERE accounts.user_id = :userId
				GROUP BY accounts.id
				ORDER BY accounts.name
			""".trimIndent()
		)
			.param("startDate", range.start, Types.DATE)
			.param("endDate", range.end, Types.DATE)
			.query { row, _ ->
				ReportRow(
					row.getObject("id", UUID::class.java),
					row.getString("account_type")?.let(AccountType::valueOf),
					AccountBalance(row.getString("name"), row.getBigDecimal("net").toBigIntegerExact()),
					row.getBigDecimal("activity").toBigIntegerExact(),
					row.getBoolean("has_activity"),
				)
			}
			.list()
	}

	fun findByName(name: String): Account? {
		return ownedQuery("SELECT id, name, enabled, usage, account_type FROM accountpal.accounts WHERE user_id = :userId AND name = :name")
			.param("name", name)
			.query(accountRow)
			.optional()
			.orElse(null)
	}

	fun findByIdsForShare(ids: List<UUID>): List<Account> {
		return ownedQuery(
			"""
				SELECT id, name, enabled, usage, account_type FROM accountpal.accounts
				WHERE user_id = :userId AND id IN (:ids) ORDER BY id FOR SHARE
			""".trimIndent()
		)
			.param("ids", ids)
			.query(accountRow)
			.list()
	}

	fun insert(name: String, enabled: Boolean, usage: AccountUsage, accountType: AccountType) {
		ownedQuery("""
			INSERT INTO accountpal.accounts (user_id, name, enabled, usage, account_type)
			VALUES (:userId, :name, :enabled, :usage, :type)
		""".trimIndent())
			.param("type", accountType.name)
			.param("name", name)
			.param("enabled", enabled)
			.param("usage", usage.name)
			.update()
	}

	fun update(
		id: UUID, enabled: Boolean, usage: AccountUsage, accountType: AccountType?, previousType: AccountType?,
	): Boolean {
		return ownedQuery("""
			UPDATE accountpal.accounts
			SET enabled = :enabled, usage = :usage, account_type = COALESCE(:type, account_type)
			WHERE user_id = :userId AND id = :id
			  AND (CAST(:type AS text) IS NULL OR account_type = :previousType)
		""".trimIndent())
			.param("type", accountType?.name, Types.VARCHAR)
			.param("previousType", previousType?.name, Types.VARCHAR)
			.param("id", id)
			.param("enabled", enabled)
			.param("usage", usage.name)
			.update() == 1
	}

	private fun ownedQuery(sql: String) = jdbcClient.sql(sql).param("userId", currentUser.googleId())
}

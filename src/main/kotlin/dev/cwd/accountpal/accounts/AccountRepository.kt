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
		)
	}

	fun findAll(): List<Account> {
		return ownedQuery("SELECT id, name, enabled, usage FROM accountpal.accounts WHERE user_id = :userId ORDER BY name")
			.query(accountRow)
			.list()
	}

	fun closingBalances(end: LocalDate?): List<AccountBalance> {
		return ownedQuery(
			"""
				WITH entries AS (
					SELECT debit_account_id, credit_account_id, amount_in_paisa
					FROM accountpal.transactions
					WHERE user_id = :userId AND deleted_at IS NULL
					  AND (CAST(:endDate AS date) IS NULL OR transaction_date <= :endDate)
				), postings AS (
					SELECT debit_account_id AS account_id, amount_in_paisa AS amount FROM entries
					UNION ALL
					SELECT credit_account_id, -amount_in_paisa FROM entries
				)
				SELECT accounts.name, COALESCE(SUM(postings.amount), 0) AS net
				FROM accountpal.accounts accounts
				LEFT JOIN postings ON postings.account_id = accounts.id
				WHERE accounts.user_id = :userId
				GROUP BY accounts.id, accounts.name
				ORDER BY accounts.name
			""".trimIndent()
		)
			.param("endDate", end, Types.DATE)
			.query { row, _ -> AccountBalance(row.getString("name"), row.getBigDecimal("net").toBigIntegerExact()) }
			.list()
	}

	fun findByName(name: String): Account? {
		return ownedQuery("SELECT id, name, enabled, usage FROM accountpal.accounts WHERE user_id = :userId AND name = :name")
			.param("name", name)
			.query(accountRow)
			.optional()
			.orElse(null)
	}

	fun findByIdsForShare(ids: List<UUID>): List<Account> {
		return ownedQuery(
			"""
				SELECT id, name, enabled, usage FROM accountpal.accounts
				WHERE user_id = :userId AND id IN (:ids) ORDER BY id FOR SHARE
			""".trimIndent()
		)
			.param("ids", ids)
			.query(accountRow)
			.list()
	}

	fun insert(name: String, enabled: Boolean, usage: AccountUsage) {
		ownedQuery("INSERT INTO accountpal.accounts (user_id, name, enabled, usage) VALUES (:userId, :name, :enabled, :usage)")
			.param("name", name)
			.param("enabled", enabled)
			.param("usage", usage.name)
			.update()
	}

	fun update(id: UUID, enabled: Boolean, usage: AccountUsage): Boolean {
		return ownedQuery(
			"UPDATE accountpal.accounts SET enabled = :enabled, usage = :usage WHERE user_id = :userId AND id = :id"
		)
			.param("id", id)
			.param("enabled", enabled)
			.param("usage", usage.name)
			.update() == 1
	}

	private fun ownedQuery(sql: String) = jdbcClient.sql(sql).param("userId", currentUser.googleId())
}

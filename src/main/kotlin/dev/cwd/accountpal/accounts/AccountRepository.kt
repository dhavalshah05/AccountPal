package dev.cwd.accountpal.accounts

import org.springframework.jdbc.core.RowMapper
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
class AccountRepository(private val jdbcClient: JdbcClient) {
	private val accountRow = RowMapper<Account> { row, _ ->
		Account(
			id = row.getObject("id", UUID::class.java),
			name = row.getString("name"),
			enabled = row.getBoolean("enabled"),
			usage = AccountUsage.valueOf(row.getString("usage")),
		)
	}

	fun findAll(): List<Account> {
		return jdbcClient.sql("SELECT id, name, enabled, usage FROM accountpal.accounts ORDER BY name")
			.query(accountRow)
			.list()
	}

	fun findByName(name: String): Account? {
		return jdbcClient.sql("SELECT id, name, enabled, usage FROM accountpal.accounts WHERE name = :name")
			.param("name", name)
			.query(accountRow)
			.optional()
			.orElse(null)
	}

	fun findByIdsForShare(ids: List<UUID>): List<Account> {
		return jdbcClient.sql(
			"SELECT id, name, enabled, usage FROM accountpal.accounts WHERE id IN (:ids) ORDER BY id FOR SHARE"
		)
			.param("ids", ids)
			.query(accountRow)
			.list()
	}

	fun insert(name: String, enabled: Boolean, usage: AccountUsage) {
		jdbcClient.sql("INSERT INTO accountpal.accounts (name, enabled, usage) VALUES (:name, :enabled, :usage)")
			.param("name", name)
			.param("enabled", enabled)
			.param("usage", usage.name)
			.update()
	}

	fun update(id: UUID, enabled: Boolean, usage: AccountUsage): Boolean {
		return jdbcClient.sql("UPDATE accountpal.accounts SET enabled = :enabled, usage = :usage WHERE id = :id")
			.param("id", id)
			.param("enabled", enabled)
			.param("usage", usage.name)
			.update() == 1
	}
}

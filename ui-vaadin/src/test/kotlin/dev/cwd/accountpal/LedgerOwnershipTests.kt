package dev.cwd.accountpal

import dev.cwd.accountpal.accounts.AccountRepository
import dev.cwd.accountpal.accounts.AccountUsage.CREDIT_AND_DEBIT
import dev.cwd.accountpal.transactions.TransactionRepository
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Test
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Testcontainers(disabledWithoutDocker = true)
class LedgerOwnershipTests {
	@Container
	val database = PostgreSQLContainer("postgres:17-alpine")

	private val dataSource by lazy { DriverManagerDataSource(database.jdbcUrl, database.username, database.password) }
	private val jdbc by lazy { JdbcClient.create(dataSource) }
	private val sql by lazy { JdbcTemplate(dataSource) }

	private fun migrate(version: String) {
		Flyway.configure().dataSource(dataSource).defaultSchema("accountpal").target(version).load().migrate()
	}

	@Test
	fun `old entries are private until assigned and a second assignment leaves them alone`() {
		migrate("3")
		sql.update("INSERT INTO accountpal.accounts (name) VALUES ('Cash')")
		sql.update("""
			INSERT INTO accountpal.transactions (transaction_date, credit_account_id, debit_account_id, amount_in_paisa, deleted_at)
			SELECT current_date, id, id, 100, current_timestamp FROM accountpal.accounts
		""".trimIndent())
		migrate("4")
		val owner = AccountRepository(jdbc) { "first-user" }
		val other = AccountRepository(jdbc) { "second-user" }
		assertTrue(owner.findAll().isEmpty())
		other.insert("Cash", true, CREDIT_AND_DEBIT)

		val script = checkNotNull(javaClass.getResource("/db/manual/assign_existing_ledger.sql")).readText()
		sql.execute(script.replace("text := ''", "text := 'first-user'"))
		sql.execute(script.replace("text := ''", "text := 'second-user'"))

		assertEquals("Cash", owner.findAll().single().name)
		assertEquals("Cash", other.findAll().single().name)
		assertEquals("first-user", jdbc.sql("SELECT user_id FROM accountpal.transactions WHERE deleted_at IS NOT NULL")
			.query(String::class.java).single())
	}

	@Test
	fun `two users cannot read or change each other's entries`() {
		migrate("4")
		val owner = AccountRepository(jdbc) { "first-user" }
		val other = AccountRepository(jdbc) { "second-user" }
		val entries = TransactionRepository(jdbc) { "first-user" }
		val otherEntries = TransactionRepository(jdbc) { "second-user" }
		val date = LocalDate.of(2026, 1, 1)
		owner.insert("Cash", true, CREDIT_AND_DEBIT)
		other.insert("Cash", true, CREDIT_AND_DEBIT)
		val cash = owner.findAll().single().id
		val otherCash = other.findByName("Cash")!!.id
		assertTrue(other.findByIdsForShare(listOf(cash)).isEmpty())
		assertFalse(other.update(cash, false, CREDIT_AND_DEBIT))
		entries.insert(date, 100, cash, cash, "Opening entry")
		val entry = entries.findAll(null, null).single()
		assertTrue(otherEntries.findAll(null, null).isEmpty())
		assertTrue(otherEntries.findForAccount(cash).isEmpty())
		assertNull(otherEntries.findById(entry.id, forUpdate = true))
		otherEntries.update(entry.id, date, 250, otherCash, otherCash, "Changed")
		assertEquals(entry, entries.findById(entry.id))
		assertFailsWith<DataIntegrityViolationException> { otherEntries.insert(date, 100, cash, otherCash, "") }
		assertFailsWith<DataIntegrityViolationException> { otherEntries.insert(date, 100, otherCash, cash, "") }
		val deletedAt = entries.markDeleted(entry.id)
		assertFalse(otherEntries.restore(entry.id, deletedAt))
		assertTrue(entries.restore(entry.id, deletedAt))
	}
}

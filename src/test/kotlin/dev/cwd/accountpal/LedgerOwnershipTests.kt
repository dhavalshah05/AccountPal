package dev.cwd.accountpal

import dev.cwd.accountpal.accounts.AccountRepository
import dev.cwd.accountpal.accounts.AccountService
import dev.cwd.accountpal.accounts.LedgerDateRange
import dev.cwd.accountpal.accounts.AccountType
import dev.cwd.accountpal.accounts.AccountUsage.CREDIT_AND_DEBIT
import dev.cwd.accountpal.transactions.TransactionRepository
import dev.cwd.accountpal.transactions.TransactionService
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
		migrate("8")
		val owner = AccountRepository(jdbc) { "first-user" }
		val other = AccountRepository(jdbc) { "second-user" }
		assertTrue(owner.findAll().isEmpty())
		other.insert("Cash", true, CREDIT_AND_DEBIT, AccountType.ASSET)

		val script = checkNotNull(javaClass.getResource("/db/manual/assign_existing_ledger.sql")).readText()
		sql.execute(script.replace("text := ''", "text := 'first-user'"))
		sql.execute(script.replace("text := ''", "text := 'second-user'"))

		assertEquals("Cash", owner.findAll().single().name)
		assertEquals("Cash", other.findAll().single().name)
		assertEquals("first-user", jdbc.sql("SELECT user_id FROM accountpal.transactions WHERE deleted_at IS NOT NULL")
			.query(String::class.java).single())
	}

	@Test
	fun `V8 keeps existing ledger rows and leaves all accounts for explicit setup`() {
		migrate("7")
		sql.update("""
			INSERT INTO accountpal.accounts(user_id, name, enabled, usage) VALUES
			('owner', 'Bank', true, 'CREDIT_AND_DEBIT'), ('owner', 'Goa', false, 'DEBIT_ONLY'),
			('other', 'Bank', true, 'CREDIT_ONLY')
		""".trimIndent())
		sql.update("""
			INSERT INTO accountpal.transactions(user_id, transaction_date, credit_account_id, debit_account_id, amount_in_paisa, deleted_at)
			SELECT 'owner', current_date, bank.id, trip.id, value, CASE WHEN value = 42 THEN now() END
			FROM accountpal.accounts bank, accountpal.accounts trip, (VALUES (50000), (42)) AS amounts(value)
			WHERE bank.user_id = 'owner' AND bank.name = 'Bank' AND trip.name = 'Goa'
		""".trimIndent())
		val rows = "SELECT * FROM accountpal.transactions ORDER BY id"
		val settings = "SELECT id, user_id, enabled, usage, name FROM accountpal.accounts ORDER BY id"
		val before = sql.queryForList(rows)
		val accounts = sql.queryForList(settings)
		migrate("8")
		assertEquals(before, sql.queryForList(rows))
		assertEquals(accounts, sql.queryForList(settings))
		val repository = AccountRepository(jdbc) { "owner" }
		assertTrue(repository.setupRequired())
		assertEquals(2, AccountService(repository).setup().remaining.size)
		assertEquals(50000L, repository.closingBalances(null).single { it.name == "Goa" }.netInPaisa.longValueExact())
		assertFailsWith<DataIntegrityViolationException> {
			sql.update("UPDATE accountpal.accounts SET account_type = 'UNKNOWN'")
		}
	}

	@Test
	fun `dashboard balances agree with the filtered ledger and include quiet accounts`() {
		migrate("8")
		val accounts = AccountRepository(jdbc) { "owner" }
		val entries = TransactionRepository(jdbc) { "owner" }
		val other = AccountRepository(jdbc) { "other" }
		other.insert("Private account", true, CREDIT_AND_DEBIT, AccountType.ASSET)
		accounts.insert("Bank", true, CREDIT_AND_DEBIT, AccountType.ASSET)
		accounts.insert("Card", true, CREDIT_AND_DEBIT, AccountType.ASSET)
		accounts.insert("Wallet", false, CREDIT_AND_DEBIT, AccountType.ASSET)
		val bank = accounts.findByName("Bank")!!.id
		val card = accounts.findByName("Card")!!.id
		val start = LocalDate.of(2026, 12, 1)
		val end = start.plusDays(1)
		entries.insert(start.minusDays(1), 800_000, card, bank, "Opening entry")
		entries.insert(start, 150_000, card, bank, "First day")
		entries.insert(end, 50_000, card, bank, "Last day")
		entries.insert(end, 400, bank, bank, "Same account")
		entries.insert(end.plusDays(1), 1, card, bank, "Later")
		entries.insert(end, 100, card, bank, "Deleted")
		entries.markDeleted(entries.findForAccount(bank).single { it.description == "Deleted" }.id)

		val balances = accounts.closingBalances(end).associate { it.name to it.netInPaisa.longValueExact() }
		assertEquals(mapOf("Bank" to 1_000_000L, "Card" to -1_000_000L, "Wallet" to 0L), balances)
		assertEquals(1_000_001L, accounts.closingBalances(null).single { it.name == "Bank" }.netInPaisa.longValueExact())
		val range = LedgerDateRange(start, end)
		val ledger = TransactionService(AccountService(accounts), entries).getAccountLedger(bank)
		assertEquals(800_000L, ledger.openingBalance(range).longValueExact())
		assertEquals(200_000L, ledger.totals(range).netInPaisa.longValueExact())
		assertEquals(3, ledger.entries.count { range.includes(it.date) })
		val quietRange = LedgerDateRange(end.plusDays(2), end.plusDays(3))
		assertEquals(1_000_001L, ledger.openingBalance(quietRange).longValueExact())
		assertEquals(0L, ledger.totals(quietRange).netInPaisa.longValueExact())
	}

	@Test
	fun `two users cannot read or change each other's entries`() {
		migrate("8")
		val owner = AccountRepository(jdbc) { "first-user" }
		val other = AccountRepository(jdbc) { "second-user" }
		val entries = TransactionRepository(jdbc) { "first-user" }
		val otherEntries = TransactionRepository(jdbc) { "second-user" }
		val date = LocalDate.of(2026, 1, 1)
		owner.insert("Cash", true, CREDIT_AND_DEBIT, AccountType.ASSET)
		other.insert("Cash", true, CREDIT_AND_DEBIT, AccountType.ASSET)
		val cash = owner.findAll().single().id
		val otherCash = other.findByName("Cash")!!.id
		assertTrue(other.findByIdsForShare(listOf(cash)).isEmpty())
		assertFalse(other.update(cash, false, CREDIT_AND_DEBIT, null, null))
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

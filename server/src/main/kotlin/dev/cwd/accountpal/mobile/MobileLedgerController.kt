package dev.cwd.accountpal.mobile

import dev.cwd.accountpal.imports.*
import dev.cwd.accountpal.accounts.AccountService
import dev.cwd.accountpal.accounts.AccountType
import dev.cwd.accountpal.accounts.AccountUsage
import dev.cwd.accountpal.accounts.LedgerDateRange
import dev.cwd.accountpal.transactions.Transaction
import dev.cwd.accountpal.transactions.TransactionService
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

@RestController
@RequestMapping("/api/mobile")
class MobileLedgerController(private val accounts: AccountService, private val transactions: TransactionService,
	private val inbox: Inbox) {
	// Spring runs this before every ledger endpoint, even for older Android builds.
	@ModelAttribute
	fun requireCompletedSetup() {
		if (accounts.setupRequired()) throw SetupRequired()
	}

	@GetMapping("/inbox")
	fun inbox() = inbox.list()

	@GetMapping("/accounts")
	fun listAccounts() = accounts.listAccounts()

	@PostMapping("/inbox/{id}/approve")
	fun approve(@PathVariable id: UUID, @RequestBody approval: Approval) = inbox.approve(id, approval)

	@PostMapping("/inbox/{id}/ignore")
	fun ignore(@PathVariable id: UUID) = inbox.ignore(id)

	@PostMapping("/inbox/{id}/retry")
	fun retry(@PathVariable id: UUID) = inbox.retry(id)

	@PostMapping("/mappings/{id}")
	fun changeMapping(@PathVariable id: UUID, @RequestBody change: MappingChange) =
		inbox.changeMapping(id, change.accountId)

	@GetMapping("/summary")
	fun summary(@RequestParam start: LocalDate?, @RequestParam end: LocalDate?): Map<String, Any> {
		val report = accounts.summary(LedgerDateRange(start, end))
		return mapOf(
			"income" to report.income.toString(),
			"expenses" to report.expenses.toString(),
			"savings" to report.savings.toString(),
			"assets" to report.assets.toString(),
			"liabilities" to report.liabilities.toString(),
			"netWorth" to report.netWorth.toString(),
			"breakdown" to report.breakdown.map {
				mapOf("id" to it.id, "name" to it.name, "amount" to it.amount.toString())
			},
			"balances" to report.balances.map { mapOf("name" to it.name, "net" to it.netInPaisa.toString()) },
		)
	}

	@GetMapping("/balances")
	fun balances(@RequestParam start: LocalDate?, @RequestParam end: LocalDate?) =
		accounts.summary(LedgerDateRange(start, end)).balances.map {
			mapOf("name" to it.name, "net" to it.netInPaisa.toString())
		}

	@PostMapping("/accounts")
	@ResponseStatus(HttpStatus.CREATED)
	fun addAccount(@RequestBody form: NewAccount) = accounts.addAccount(form.name, form.enabled, form.usage, form.accountType)

	@PostMapping("/accounts/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	fun editAccount(@PathVariable id: UUID, @RequestBody form: AccountSettings) =
		accounts.updateAccount(id, form.enabled, form.usage, form.accountType, form.previousType)

	@GetMapping("/ledger")
	fun ledger(@RequestParam account: String, @RequestParam start: LocalDate?, @RequestParam end: LocalDate?,
		@RequestParam(defaultValue = "false") filterHistory: Boolean): Map<String, Any> {
		val selected = requireNotNull(accounts.findAccount(account)) { "Account was not found." }
		val range = LedgerDateRange(start, end)
		val ledger = transactions.getAccountLedger(selected.id)
		val totals = ledger.totals(range)
		val opening = ledger.openingBalance(range)
		return mapOf(
			"account" to selected, "entries" to if (filterHistory) ledger.entries.filter { range.includes(it.date) } else ledger.entries,
			"opening" to opening.toString(), "credit" to totals.creditInPaisa.toString(), "debit" to totals.debitInPaisa.toString(),
			"net" to totals.netInPaisa.toString(), "closing" to (opening + totals.netInPaisa).toString(),
		)
	}

	@GetMapping("/transactions")
	fun listTransactions(@RequestParam start: LocalDate?, @RequestParam end: LocalDate?): List<Transaction> {
		val range = LedgerDateRange(start, end)
		return transactions.listTransactions(range.start, range.end)
	}

	@PostMapping("/transactions")
	@ResponseStatus(HttpStatus.CREATED)
	fun addTransaction(@RequestBody form: TransactionForm) =
		transactions.addTransaction(form.date, form.amountInPaisa, form.creditAccountId, form.debitAccountId, form.description)

	@PostMapping("/transactions/{id}/edit")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	fun editTransaction(@PathVariable id: UUID, @RequestBody edit: TransactionEdit) {
		require(id == edit.original.id) { "The transaction ID does not match." }
		val form = edit.changes
		transactions.updateTransaction(edit.original, form.date, form.amountInPaisa, form.creditAccountId, form.debitAccountId, form.description)
	}

	@PostMapping("/transactions/{id}/delete")
	fun deleteTransaction(@PathVariable id: UUID, @RequestBody original: Transaction): Map<String, String> {
		require(id == original.id) { "The transaction ID does not match." }
		return mapOf("deletedAt" to transactions.deleteTransaction(original).toString())
	}

	@PostMapping("/transactions/{id}/restore")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	fun restoreTransaction(@PathVariable id: UUID, @RequestBody deletion: Deletion) {
		require(transactions.restoreTransaction(id, deletion.deletedAt)) { "This deletion is no longer available to undo." }
	}
}

data class NewAccount(val name: String, val enabled: Boolean, val usage: AccountUsage, val accountType: AccountType?)
data class AccountSettings(
	val enabled: Boolean, val usage: AccountUsage, val accountType: AccountType?, val previousType: AccountType?,
)
data class TransactionForm(val date: LocalDate, val amountInPaisa: Long, val creditAccountId: UUID,
	val debitAccountId: UUID, val description: String)
data class TransactionEdit(val original: Transaction, val changes: TransactionForm)
data class Deletion(val deletedAt: OffsetDateTime)

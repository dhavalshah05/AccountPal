package dev.cwd.accountpal.mobile

import dev.cwd.accountpal.imports.*
import dev.cwd.accountpal.accounts.AccountService
import dev.cwd.accountpal.accounts.AccountUsage
import dev.cwd.accountpal.accounts.LedgerDateRange
import dev.cwd.accountpal.transactions.Transaction
import dev.cwd.accountpal.transactions.TransactionService
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.core.user.OAuth2User
import org.springframework.web.bind.annotation.*
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

@RestController
@RequestMapping("/api/mobile")
class MobileLedgerController(private val accounts: AccountService, private val transactions: TransactionService,
	private val inbox: Inbox) {
	@GetMapping("/inbox")
	fun inbox() = inbox.list()

	@PostMapping("/inbox")
	fun receive(@RequestBody sms: IncomingSms) = inbox.receive(sms)

	@PostMapping("/inbox/{id}/approve")
	fun approve(@PathVariable id: UUID, @RequestBody approval: Approval) = inbox.approve(id, approval)

	@PostMapping("/inbox/{id}/ignore")
	fun ignore(@PathVariable id: UUID) = inbox.ignore(id)

	@PostMapping("/inbox/{id}/retry")
	fun retry(@PathVariable id: UUID) = inbox.retry(id)

	@PostMapping("/mappings/{id}")
	fun changeMapping(@PathVariable id: UUID, @RequestBody change: MappingChange) =
		inbox.changeMapping(id, change.accountId)


	@GetMapping("/profile")
	fun profile(@AuthenticationPrincipal user: OAuth2User) = mapOf("email" to user.getAttribute<String>("email"), "googleId" to user.getAttribute<String>("sub"))

	@GetMapping("/balances")
	fun balances(@RequestParam end: LocalDate?) = accounts.closingBalances(end).map {
		mapOf("name" to it.name, "net" to it.netInPaisa.toString())
	}

	@PostMapping("/accounts")
	@ResponseStatus(HttpStatus.CREATED)
	fun addAccount(@RequestBody form: NewAccount) = accounts.addAccount(form.name, form.enabled, form.usage)

	@PostMapping("/accounts/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	fun editAccount(@PathVariable id: UUID, @RequestBody form: AccountSettings) =
		accounts.updateAccount(id, form.enabled, form.usage)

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

	@ExceptionHandler(IllegalArgumentException::class)
	fun invalidInput(exception: IllegalArgumentException) = ResponseEntity.badRequest()
		.body(mapOf("message" to exception.message))
}

data class NewAccount(val name: String, val enabled: Boolean, val usage: AccountUsage)
data class AccountSettings(val enabled: Boolean, val usage: AccountUsage)
data class TransactionForm(val date: LocalDate, val amountInPaisa: Long, val creditAccountId: UUID,
	val debitAccountId: UUID, val description: String)
data class TransactionEdit(val original: Transaction, val changes: TransactionForm)
data class Deletion(val deletedAt: OffsetDateTime)

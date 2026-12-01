package dev.cwd.accountpal.transactions

import dev.cwd.accountpal.accounts.AccountLedger
import dev.cwd.accountpal.accounts.AccountLedgerEntry
import dev.cwd.accountpal.accounts.AccountService
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

@Service
class TransactionService(
	private val accountService: AccountService,
	private val transactionRepository: TransactionRepository,
) {
	fun listTransactions(startDate: LocalDate? = null, endDate: LocalDate? = null): List<Transaction> {
		return transactionRepository.findAll(startDate, endDate)
	}

	fun findTransaction(id: UUID): Transaction? = transactionRepository.findById(id)

	fun getAccountLedger(accountId: UUID): AccountLedger {
		val entries = transactionRepository.findForAccount(accountId).map { it.toLedgerEntry(accountId) }
		return AccountLedger(entries)
	}

	@Transactional
	fun addTransaction(
		date: LocalDate,
		amountInPaisa: Long,
		creditAccountId: UUID,
		debitAccountId: UUID,
		description: String,
	) {
		validateAmount(amountInPaisa)
		accountService.validateTransactionAccounts(creditAccountId, debitAccountId)
		transactionRepository.insert(date, amountInPaisa, creditAccountId, debitAccountId, description.trim())
	}

	@Transactional
	fun updateTransaction(
		original: Transaction,
		date: LocalDate,
		amountInPaisa: Long,
		creditAccountId: UUID,
		debitAccountId: UUID,
		description: String,
	) {
		validateAmount(amountInPaisa)
		val current = lockUnchangedTransaction(original, "Close the form and reopen it to edit the latest values.")
		accountService.validateTransactionAccounts(
			creditAccountId.takeUnless { it == current.creditAccountId },
			debitAccountId.takeUnless { it == current.debitAccountId },
		)
		transactionRepository.update(current.id, date, amountInPaisa, creditAccountId, debitAccountId, description.trim())
	}

	@Transactional
	fun deleteTransaction(original: Transaction): OffsetDateTime {
		val current = lockUnchangedTransaction(original, "Review the latest values before deleting it.")
		return transactionRepository.markDeleted(current.id)
	}

	fun restoreTransaction(id: UUID, deletedAt: OffsetDateTime): Boolean {
		return transactionRepository.restore(id, deletedAt)
	}

	private fun lockUnchangedTransaction(original: Transaction, nextStep: String): Transaction {
		val current = requireNotNull(transactionRepository.findById(original.id, forUpdate = true)) {
			"This transaction could not be found."
		}
		require(current == original) { "This transaction has changed. $nextStep" }
		return current
	}

	private fun validateAmount(amountInPaisa: Long) {
		require(amountInPaisa > 0) { "Enter an amount greater than zero." }
	}

	private fun Transaction.toLedgerEntry(accountId: UUID): AccountLedgerEntry {
		val isCredit = creditAccountId == accountId
		val isDebit = debitAccountId == accountId

		return AccountLedgerEntry(
			id = id,
			date = date,
			description = description,
			otherAccount = if (isCredit) debitAccountName else creditAccountName,
			creditInPaisa = if (isCredit) amountInPaisa else null,
			debitInPaisa = if (isDebit) amountInPaisa else null,
		)
	}
}

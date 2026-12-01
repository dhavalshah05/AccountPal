package dev.cwd.accountpal.transactions

import dev.cwd.accountpal.accounts.AccountLedger
import dev.cwd.accountpal.accounts.AccountLedgerEntry
import dev.cwd.accountpal.accounts.AccountService
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.util.UUID

@Service
class TransactionService(
	private val accountService: AccountService,
	private val transactionRepository: TransactionRepository,
) {
	fun listTransactions(): List<Transaction> = transactionRepository.findAll()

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
		require(amountInPaisa > 0) {
			"Enter an amount greater than zero."
		}
		accountService.validateTransactionAccounts(creditAccountId, debitAccountId)
		transactionRepository.insert(date, amountInPaisa, creditAccountId, debitAccountId, description.trim())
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

package dev.cwd.accountpal.accounts

import org.springframework.dao.DuplicateKeyException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.util.UUID

data class AccountChoice(val id: UUID, val accountType: AccountType)
data class AccountSetup(val total: Int, val remaining: List<Account>)

class AccountConflict(message: String) : IllegalArgumentException(message)

@Service
class AccountService(private val accountRepository: AccountRepository) {
	fun listAccounts(): List<Account> = accountRepository.findAll()

	fun closingBalances(end: LocalDate?): List<AccountBalance> = accountRepository.closingBalances(end)

	fun findAccount(name: String): Account? = accountRepository.findByName(name)

	fun summary(range: LedgerDateRange) = FinancialSummary(accountRepository.reportRows(range))

	fun setupRequired() = accountRepository.setupRequired()

	fun setup(): AccountSetup {
		val accounts = listAccounts()
		return AccountSetup(accounts.size, accounts.filter { it.accountType == null })
	}

	@Transactional
	fun classify(choices: List<AccountChoice>): AccountSetup {
		require(choices.isNotEmpty()) { "Choose at least one account type." }
		require(choices.distinctBy { it.id }.size == choices.size) { "Choose one type per account." }
		for (choice in choices.sortedBy { it.id }) {
			if (!accountRepository.classify(choice)) {
				throw AccountConflict("Accounts changed. Refresh setup and review the remaining accounts.")
			}
		}
		return setup()
	}

	fun addAccount(name: String, enabled: Boolean, usage: AccountUsage, accountType: AccountType?) {
		requireNotNull(accountType) { "Choose an account type. Update AccountPal or use the web app." }
		val accountName = name.trim()
		require(accountName.isNotEmpty()) { "Enter an account name." }
		try {
			accountRepository.insert(accountName, enabled, usage, accountType)
		} catch (exception: DuplicateKeyException) {
			throw IllegalArgumentException("An account with that name already exists.", exception)
		}
	}

	fun updateAccount(
		id: UUID, enabled: Boolean, usage: AccountUsage, accountType: AccountType?, previousType: AccountType?,
	) {
		if (!accountRepository.update(id, enabled, usage, accountType, previousType)) {
			throw AccountConflict("Account changed. Reopen it to review the latest type.")
		}
	}

	fun validateTransactionAccounts(creditAccountId: UUID?, debitAccountId: UUID?) {
		val accountIds = listOfNotNull(creditAccountId, debitAccountId)
		if (accountIds.isEmpty()) return

		val accounts = accountRepository.findByIdsForShare(accountIds).associateBy(Account::id)
		require(creditAccountId == null || accounts[creditAccountId]?.canCredit == true) {
			"Choose an enabled account that allows credit."
		}
		require(debitAccountId == null || accounts[debitAccountId]?.canDebit == true) {
			"Choose an enabled account that allows debit."
		}
	}
}

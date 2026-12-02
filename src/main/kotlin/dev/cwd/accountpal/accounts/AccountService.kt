package dev.cwd.accountpal.accounts

import org.springframework.dao.DuplicateKeyException
import org.springframework.stereotype.Service
import java.time.LocalDate
import java.util.UUID

@Service
class AccountService(private val accountRepository: AccountRepository) {
	fun listAccounts(): List<Account> = accountRepository.findAll()

	fun closingBalances(end: LocalDate?): List<AccountBalance> = accountRepository.closingBalances(end)

	fun findAccount(name: String): Account? = accountRepository.findByName(name)

	fun addAccount(name: String, enabled: Boolean, usage: AccountUsage) {
		val accountName = name.trim()
		require(accountName.isNotEmpty()) { "Enter an account name." }
		try {
			accountRepository.insert(accountName, enabled, usage)
		} catch (exception: DuplicateKeyException) {
			throw IllegalArgumentException("An account with that name already exists.", exception)
		}
	}

	fun updateAccount(id: UUID, enabled: Boolean, usage: AccountUsage) {
		require(accountRepository.update(id, enabled, usage)) { "Account was not found." }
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

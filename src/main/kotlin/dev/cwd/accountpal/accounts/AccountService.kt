package dev.cwd.accountpal.accounts

import org.springframework.dao.DuplicateKeyException
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class AccountService(private val accountRepository: AccountRepository) {
	fun listAccounts(): List<Account> = accountRepository.findAll()

	fun findAccount(name: String): Account? = accountRepository.findByNames(listOf(name)).singleOrNull()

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

	fun validateTransactionAccounts(creditAccount: String, debitAccount: String) {
		val accounts = accountRepository.findByNames(listOf(creditAccount, debitAccount)).associateBy(Account::name)
		require(accounts[creditAccount]?.canCredit == true) { "Choose an enabled account that allows credit." }
		require(accounts[debitAccount]?.canDebit == true) { "Choose an enabled account that allows debit." }
	}
}

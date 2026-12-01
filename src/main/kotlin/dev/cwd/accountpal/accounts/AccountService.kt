package dev.cwd.accountpal.accounts

import org.springframework.stereotype.Service

@Service
class AccountService {
	private val accounts = listOf(
		"Cash", "Checking", "Credit Card", "Dining", "Groceries", "Salary", "Savings", "Transport", "Utilities",
	).associateWith { name -> Account(name, true, AccountUsage.CREDIT_AND_DEBIT) }.toMutableMap()

	@Synchronized
	fun listAccounts(): List<Account> = accounts.values.sortedBy(Account::name)

	@Synchronized
	fun findAccount(name: String): Account? = accounts[name]

	@Synchronized
	fun addAccount(name: String, enabled: Boolean, usage: AccountUsage) {
		val accountName = name.trim()
		require(accountName.isNotEmpty()) { "Enter an account name." }
		require(accounts.keys.none { it.equals(accountName, ignoreCase = true) }) {
			"An account with that name already exists."
		}
		accounts[accountName] = Account(accountName, enabled, usage)
	}

	@Synchronized
	fun updateAccount(name: String, enabled: Boolean, usage: AccountUsage) {
		val account = requireNotNull(accounts[name]) { "Account was not found." }
		accounts[name] = account.copy(enabled = enabled, usage = usage)
	}

	@Synchronized
	fun validateTransactionAccounts(creditAccount: String, debitAccount: String) {
		require(accounts[creditAccount]?.canCredit == true) { "Choose an enabled account that allows credit." }
		require(accounts[debitAccount]?.canDebit == true) { "Choose an enabled account that allows debit." }
	}
}

import type { Page } from "@playwright/test"

export const accountsUrl = "**/api/mobile/accounts"
const initialAccounts = [
  { id: "1", name: "Cash", accountType: "ASSET", enabled: true, usage: "CREDIT_AND_DEBIT" },
  { id: "2", name: "Groceries", accountType: "EXPENSE", enabled: true, usage: "DEBIT_ONLY" },
  { id: "3", name: "HDFC Bank", accountType: "ASSET", enabled: true, usage: "CREDIT_AND_DEBIT" },
  { id: "4", name: "Investments", accountType: "ASSET", enabled: true, usage: "DEBIT_ONLY" },
  { id: "5", name: "Old Wallet", accountType: "ASSET", enabled: false, usage: "CREDIT_AND_DEBIT" },
  { id: "6", name: "Salary", accountType: "INCOME", enabled: true, usage: "CREDIT_ONLY" },
  { id: "7", name: "Travel", accountType: "EXPENSE", enabled: true, usage: "DEBIT_ONLY" },
]

export async function mockAccounts(page: Page) {
  const accounts = structuredClone(initialAccounts)
  await page.route("**/api/mobile/csrf", route => route.fulfill({ json: { authenticated: true, token: "test-token" } }))
  await page.route(accountsUrl, route => {
    const request = route.request()
    if (request.method() === "GET") return route.fulfill({ json: accounts })
    const account = request.postDataJSON()
    if (accounts.some(row => row.name.toLowerCase() === account.name.toLowerCase())) {
      return route.fulfill({ status: 400, json: { message: "An account with that name already exists." } })
    }
    accounts.push({ id: String(accounts.length + 1), ...account })
    accounts.sort((a, b) => a.name.localeCompare(b.name))
    return route.fulfill({ status: 201 })
  })
  await page.route(accountsUrl + "/*", route => {
    const request = route.request()
    const account = accounts.find(row => request.url().endsWith("/" + row.id))
    const { previousType, ...changes } = request.postDataJSON()
    if (!account || previousType !== account.accountType) {
      return route.fulfill({ status: 409, json: { code: "ACCOUNT_CONFLICT" } })
    }
    Object.assign(account, changes)
    return route.fulfill({ status: 204 })
  })
  return accounts
}

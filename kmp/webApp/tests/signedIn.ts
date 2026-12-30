import { mockTransactions } from "./transactionsApi"
import { mockAccounts } from "./accountsApi"
import { test as base } from "@playwright/test"
export { expect, type Page } from "@playwright/test"

export const profile = { googleId: "123", email: "user@example.test", setupRequired: false }

type Ledger = {
  accounts: Awaited<ReturnType<typeof mockAccounts>>
  transactions: Awaited<ReturnType<typeof mockTransactions>>
}

export const test = base.extend<Ledger>({
  transactions: [async ({ page, accounts }, use) => {
    await use(await mockTransactions(page, accounts))
  }, { auto: true }],
  accounts: [async ({ page }, use) => {
    await use(await mockAccounts(page))
  }, { auto: true }],
  page: async ({ page }, use) => {
    await page.route("**/api/mobile/profile", route => route.fulfill({ json: profile }))
    await use(page)
  },
})

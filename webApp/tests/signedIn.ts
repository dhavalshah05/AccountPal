import { mockAccounts } from "./accountsApi"
import { test as base } from "@playwright/test"
export { expect, type Page } from "@playwright/test"

export const profile = { googleId: "123", email: "user@example.test", setupRequired: false }

export const test = base.extend<{ accounts: Awaited<ReturnType<typeof mockAccounts>> }>({
  accounts: [async ({ page }, use) => {
    await use(await mockAccounts(page))
  }, { auto: true }],
  page: async ({ page }, use) => {
    await page.route("**/api/mobile/profile", route => route.fulfill({ json: profile }))
    await use(page)
  },
})

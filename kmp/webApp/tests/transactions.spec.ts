import { expect, test, type Page } from "./signedIn"
import { accountsUrl } from "./accountsApi"
import { transactionsUrl } from "./transactionsApi"

async function applyDates(page: Page, start: string, end: string) {
  await page.getByRole("button", { name: /All dates|Dec 2026/ }).click()
  await page.getByLabel("Start date").fill(start)
  await page.getByLabel("End date").fill(end)
  await page.getByRole("button", { name: "Apply dates" }).click()
}

async function confirmDelete(page: Page) {
  await page.getByRole("dialog").getByRole("button", { name: "Delete" }).click()
  await expect(page.getByText("Transaction deleted")).toBeVisible()
}

test.beforeEach(async ({ page }) => {
  await page.goto("/#transactions")
  await expect(page.getByText("8 transactions")).toBeVisible()
})

test("groups newest first, leads with amount and description, and shows credit to debit below", async ({ page }) => {
  await expect(page).toHaveTitle("Transactions · AccountPal")
  const table = page.getByRole("table", { name: "Transactions" })
  await expect(table.locator("time")).toHaveText([
    "12 Dec 2026", "11 Dec 2026", "9 Dec 2026", "5 Dec 2026", "1 Dec 2026",
  ])
  await expect(table.locator("time").first()).toHaveAttribute("datetime", "2026-12-12")
  const latest = table.locator("tbody").first()
  await expect(table.locator(".day span")).toHaveText([
    "Spent ₹1,425.50", "Spent ₹500", "Spent ₹2,180", "Spent ₹0", "Spent ₹0",
  ])
  await expect(latest.locator("tr").nth(1)).toContainText(/₹1,245\.50.*Weekly groceries.*HDFC Bank → Groceries/)
  await expect(latest.locator("tr").nth(2)).toContainText(/₹180.*Taxi fare.*Cash → Travel/)
  const untitled = table.getByRole("row").filter({ hasText: "₹320" })
  await expect(untitled).toContainText(/₹320.*Groceries.*Cash → Groceries/)
  await expect(table.getByText("₹85,000", { exact: true })).toBeVisible()
})

test("daily spending subtracts refunds and updates when account types change", async ({ page, transactions, accounts }) => {
  const latest = page.locator("tbody").first().locator(".day span")
  await expect(latest).toHaveText("Spent ₹1,425.50")
  transactions.push({
    id: "9", date: "2026-12-12", amountInPaisa: 20000,
    creditAccountId: "7", debitAccountId: "1", description: "Taxi refund",
  })
  await page.getByRole("button", { name: "Refresh transactions" }).click()
  await expect(latest).toHaveText("Spent ₹1,225.50")
  accounts.find(account => account.name === "Groceries")!.accountType = "ASSET"
  await page.getByRole("button", { name: "Refresh transactions" }).click()
  await expect(latest).toHaveText("Spent −₹20")
})

test("unavailable accounts leave rows visible until refresh restores daily totals", async ({ page }) => {
  await page.route(accountsUrl, route => route.fulfill({ status: 503 }), { times: 1 })
  await page.reload()
  await expect(page.getByText("Weekly groceries")).toBeVisible()
  await expect(page.locator(".day span").first()).toHaveText("Spent —")
  await page.getByRole("button", { name: "Refresh transactions" }).click()
  await expect(page.locator(".day span").first()).toHaveText("Spent ₹1,425.50")
})

test("preserves account search, filter and transaction dates across Back and Forward", async ({ page }) => {
  await applyDates(page, "2026-12-11", "2026-12-12")
  await expect(page.getByText("3 transactions")).toBeVisible()
  await page.getByRole("link", { name: "Accounts" }).click()
  await expect(page).toHaveTitle("Accounts · AccountPal")
  const disabled = page.getByRole("button", { name: "Disabled 1" })
  await disabled.click()
  await page.getByRole("textbox").fill("wallet")
  await page.getByRole("link", { name: "Transactions" }).click()
  await expect(page.getByText("3 transactions")).toBeVisible()
  await expect(page.getByText("Spent ₹1,425.50")).toBeVisible()
  await expect(page.getByRole("link", { name: "Transactions" })).toHaveAttribute("aria-current", "page")
  await page.goBack()
  await expect(page.getByRole("textbox")).toHaveValue("wallet")
  await expect(page.getByText("Old Wallet")).toBeVisible()
  await page.getByRole("button", { name: "Clear search" }).click()
  await expect(disabled).toHaveAttribute("aria-pressed", "true")
  await page.goForward()
  await expect(page.getByText("3 transactions")).toBeVisible()
})

test("applies open bounds, rejects reversed dates and clears an empty range", async ({ page }) => {
  await applyDates(page, "", "2026-12-05")
  await expect(page.getByText("3 transactions")).toBeVisible()
  await applyDates(page, "2026-12-12", "2026-12-05")
  await expect(page.getByRole("alert")).toContainText("on or before")
  await page.keyboard.press("Escape")
  await expect(page.getByText("3 transactions")).toBeVisible()
  await applyDates(page, "2026-12-12", "")
  await expect(page.getByRole("button", { name: /^Delete/ })).toHaveCount(2)
  await applyDates(page, "2026-12-13", "")
  await expect(page.getByText("No transactions in this date range")).toBeVisible()
  await page.getByRole("button", { name: "Clear dates" }).click()
  await expect(page.getByText("8 transactions")).toBeVisible()
})

test("cancels, deletes the only match, and restores it after visiting Accounts", async ({ page }) => {
  await applyDates(page, "2026-12-11", "2026-12-11")
  await expect(page.getByRole("button", { name: "11 Dec 2026", exact: true })).toBeVisible()
  const remove = page.getByRole("button", { name: /Delete .*Metro card/ })
  await remove.click()
  const dialog = page.getByRole("dialog")
  await expect(dialog).toContainText("₹500 · 11 Dec 2026")
  await expect(dialog).toContainText("HDFC Bank → Travel")
  await expect(dialog).toContainText("both account ledgers")
  await dialog.getByRole("button", { name: "Cancel" }).click()
  await expect(page.getByText("Transaction deleted")).toHaveCount(0)
  await remove.click()
  await confirmDelete(page)
  await expect(page.getByText("No transactions in this date range")).toBeVisible()
  await page.getByRole("link", { name: "Accounts" }).click()
  await expect(page.getByRole("textbox")).toBeVisible()
  await page.getByRole("link", { name: "Transactions" }).click()
  await page.getByRole("button", { name: "Undo", exact: true }).click()
  await expect(remove).toBeVisible()
  await expect(page.getByText("Spent ₹500")).toBeVisible()
  await expect(page.getByText("Transaction deleted")).toHaveCount(0)
  await expect(page.getByRole("button", { name: /^Delete/ })).toHaveCount(1)
})

test("dismissing undo leaves the transaction deleted on refresh", async ({ page }) => {
  await page.getByRole("button", { name: /Delete .*Taxi fare/ }).click()
  await confirmDelete(page)
  await page.getByRole("button", { name: "Dismiss undo" }).click()
  await page.getByRole("button", { name: "Refresh transactions" }).click()
  await expect(page.getByRole("table")).toHaveAttribute("aria-busy", "false")
  await expect(page.getByText("7 transactions")).toBeVisible()
  await expect(page.getByText("Taxi fare")).toHaveCount(0)
  await expect(page.getByText("Spent ₹1,245.50")).toBeVisible()
  await expect(page.getByText("Transaction deleted")).toHaveCount(0)
})

test("retry and refresh keep the filtered list, and reload accepts an empty ledger", async ({ page, transactions }) => {
  await page.route(transactionsUrl, route => route.fulfill({ status: 503 }), { times: 1 })
  await page.reload()
  await expect(page.getByText("Couldn’t load transactions")).toBeVisible()
  await page.getByRole("button", { name: "Try again" }).click()
  await expect(page.getByText("8 transactions")).toBeVisible()
  await applyDates(page, "2026-12-11", "")
  await expect(page.getByText("3 transactions")).toBeVisible()
  await page.route(transactionsUrl, route => route.fulfill({ status: 503 }), { times: 1 })
  await page.getByRole("button", { name: "Refresh transactions" }).click()
  await expect(page.getByRole("alert")).toContainText("server is unavailable")
  await expect(page.getByText("3 transactions")).toBeVisible()
  await page.getByRole("button", { name: "Retry" }).click()
  await expect(page.getByRole("table")).toHaveAttribute("aria-busy", "false")
  await expect(page.getByRole("alert")).toHaveCount(0)
  await expect(page.getByText("3 transactions")).toBeVisible()
  transactions.length = 0
  await page.reload()
  await expect(page.getByText("No transactions yet")).toBeVisible()
  await expect(page.getByText("Demo controls")).toHaveCount(0)
})

test("date range, edit and delete controls fit a narrow phone", async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 740 })
  await applyDates(page, "2026-12-01", "2026-12-11")
  await expect(page.getByText("6 transactions")).toBeVisible()
  await expect(page.getByText("Metro card")).toBeVisible()
  await expect(page.getByRole("button", { name: /Edit .*Metro card/ })).toBeInViewport()
  await expect(page.getByRole("button", { name: /Delete .*Metro card/ })).toBeInViewport()
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(360)
})

test("expired transaction requests clear the authenticated workspace", async ({ page }) => {
  await page.route(transactionsUrl, route => route.fulfill({ status: 401 }))
  await page.getByRole("button", { name: "Refresh transactions" }).click()
  await expect(page.getByRole("link", { name: "Sign in with Google" })).toBeVisible()
  await expect(page.getByText("Weekly groceries")).toHaveCount(0)
  await expect(page.getByRole("navigation")).toHaveCount(0)
})

test("a rejected undo removes the expired receipt and keeps the row deleted", async ({ page }) => {
  await page.getByRole("button", { name: /Delete .*Taxi fare/ }).click()
  await confirmDelete(page)
  await page.route("**/api/mobile/transactions/*/restore", route =>
    route.fulfill({ status: 400, json: { message: "This deletion is no longer available to undo." } }))
  const undo = page.getByRole("button", { name: "Undo", exact: true })
  await undo.click()
  await expect(page.getByRole("alert")).toContainText("can no longer be restored")
  await expect(undo).toHaveCount(0)
  await expect(page.getByText("7 transactions")).toBeVisible()
  await expect(page.getByText("Taxi fare")).toHaveCount(0)
  await expect(page.getByText("Spent ₹1,245.50")).toBeVisible()
})

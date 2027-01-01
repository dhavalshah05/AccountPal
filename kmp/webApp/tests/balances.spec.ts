import { expect, test, type Page } from "./signedIn"

const balancesUrl = /\/api\/mobile\/balances(\?.*)?$/
const rows = [
  { name: "Salary", net: "-9223372036854775809" },
  { name: "Cash", net: "-1" },
  { name: "Groceries", net: "124550" },
  { name: "Old Wallet", net: "0" },
]

async function mockBalances(page: Page) {
  const queries: string[] = []
  await page.route(balancesUrl, route => {
    queries.push(new URL(route.request().url()).search)
    return route.fulfill({ json: rows })
  })
  return queries
}

test.beforeEach(async ({ page }) => {
  await page.clock.setFixedTime(new Date("2026-12-15T12:00:00Z"))
})

test("loads on first visit, sorts exact magnitudes and switches sides locally", async ({ page }) => {
  const queries = await mockBalances(page)
  await page.goto("/")
  await expect(page.getByText("HDFC Bank")).toBeVisible()
  expect(queries).toEqual([])
  await page.getByRole("link", { name: "Balances" }).click()
  await expect(page).toHaveTitle("Balances · AccountPal")
  await expect(page.getByText("Balances as of 15 Dec 2026")).toBeVisible()
  await expect(page.getByRole("button", { name: "Credit 2" })).toHaveAttribute("aria-pressed", "true")
  const list = page.getByRole("listitem")
  await expect(list).toHaveText(["Cash₹0.01", "Salary₹92,23,37,20,36,85,47,758.09"])
  const sort = page.getByRole("combobox", { name: "Sort by" })
  await sort.selectOption("HIGHEST_BALANCE")
  await expect(list.first()).toContainText("Salary")
  await sort.selectOption("LOWEST_BALANCE")
  await expect(list.first()).toContainText("Cash")
  await sort.selectOption("NAME_DESC")
  await expect(list.first()).toContainText("Salary")
  await page.getByRole("checkbox", { name: /Show zero balances/ }).check()
  await expect(list).toHaveText(["Salary₹92,23,37,20,36,85,47,758.09", "Old Wallet₹0", "Cash₹0.01"])
  await page.getByRole("checkbox", { name: /Show zero balances/ }).uncheck()
  await page.getByRole("button", { name: "Debit 1" }).click()
  await expect(list).toHaveText(["Groceries₹1,245.50"])
  await expect(list.getByRole("link")).toHaveAttribute("href", /#balances\/ledger\?account=Groceries/)
  expect(queries).toEqual(["?start=2026-12-01&end=2026-12-15"])
})

test("uses both dates and keeps the complete report selection across navigation", async ({ page }) => {
  const queries = await mockBalances(page)
  await page.goto("/#balances")
  await page.getByRole("button", { name: "Debit 1" }).click()
  const sort = page.getByRole("combobox", { name: "Sort by" })
  await sort.selectOption("NAME_DESC")
  const custom = page.getByRole("button", { name: "Custom" })
  const start = page.getByLabel("Start date")
  const end = page.getByLabel("End date")
  const apply = page.getByRole("button", { name: "Apply dates" })
  await custom.click()
  await expect(start).toHaveValue("2026-12-01")
  await end.fill("")
  await apply.click()
  await expect(page.getByRole("alert")).toContainText("Choose both dates")
  await end.fill("2026-11-30")
  await apply.click()
  await expect(page.getByRole("alert")).toContainText("on or before")
  await start.fill("2026-11-01")
  await apply.click()
  await expect(page.getByText("Income and expenses · 1 Nov 2026 – 30 Nov 2026")).toBeVisible()
  await expect(page.getByText("Groceries")).toBeVisible()
  await custom.click()
  await start.fill("2026-11-07")
  await apply.click()
  await page.getByRole("link", { name: "Transactions" }).click()
  await expect(page.getByRole("button", { name: /All dates/ })).toBeVisible()
  await page.goBack()
  await expect(custom).toHaveAttribute("aria-pressed", "true")
  await expect(page.getByText("Groceries")).toBeVisible()
  await expect(sort).toHaveValue("NAME_DESC")
  await custom.click()
  await expect(start).toHaveValue("2026-11-07")
  await page.getByRole("button", { name: "Clear dates" }).click()
  await expect(page.getByRole("button", { name: "Lifetime" })).toHaveAttribute("aria-pressed", "true")
  await expect(page.getByText("Groceries")).toBeVisible()
  await page.getByRole("button", { name: "This month" }).click()
  await expect(page.getByText("Groceries")).toBeVisible()
  expect(queries).toEqual(["?start=2026-12-01&end=2026-12-15", "?start=2026-11-01&end=2026-11-30", "?start=2026-11-07&end=2026-11-30", "", "?start=2026-12-01&end=2026-12-15"])
})

test("creates the first account and refreshes the settled count", async ({ page, accounts }) => {
  accounts.length = 0
  await page.route(balancesUrl, route => route.fulfill({
    json: accounts.map(account => ({ name: account.name, net: "0" })),
  }))
  await page.goto("/#balances")
  await page.getByRole("button", { name: "Add an account" }).click()
  await page.getByLabel("Account name", { exact: true }).fill("Bank")
  await page.getByRole("combobox", { name: "Account type" }).selectOption("ASSET")
  await page.getByRole("button", { name: "Save account" }).click()
  await expect(page.getByText("No credit accounts")).toBeVisible()
  await expect(page.getByRole("button", { name: "Add an account" })).toHaveCount(0)
  await page.getByRole("checkbox", { name: /Show zero balances/ }).check()
  await expect(page.getByRole("listitem")).toHaveText("Bank₹0")
})

test("retries failures and retains rows only for the same closing date", async ({ page }) => {
  await mockBalances(page)
  const failOnce = () => page.route(balancesUrl, route => route.fulfill({ status: 503 }), { times: 1 })
  await failOnce()
  await page.goto("/#balances")
  await expect(page.getByText("Couldn’t load balances")).toBeVisible()
  await page.getByRole("button", { name: "Try again" }).click()
  await expect(page.getByText("Cash")).toBeVisible()
  await failOnce()
  await page.getByRole("button", { name: "Refresh balances" }).click()
  await expect(page.getByRole("alert")).toContainText("server is unavailable")
  await expect(page.getByText("Cash")).toBeVisible()
  await page.getByRole("button", { name: "Dismiss" }).click()
  await expect(page.getByRole("alert")).toHaveCount(0)
  await failOnce()
  await page.getByRole("button", { name: "Lifetime" }).click()
  await expect(page.getByText("Couldn’t load balances")).toBeVisible()
  await expect(page.getByText("Cash")).toHaveCount(0)
})

test("a session expiry during refresh returns to sign-in", async ({ page }) => {
  await mockBalances(page)
  await page.goto("/#balances")
  await expect(page.getByText("Cash")).toBeVisible()
  await page.route(balancesUrl, route => route.fulfill({ status: 401 }))
  await page.getByRole("button", { name: "Refresh balances" }).click()
  await expect(page.getByRole("link", { name: "Sign in with Google" })).toBeVisible()
  await expect(page.getByText("Cash")).toHaveCount(0)
})

test("all balance controls fit the panel on phones and tablets", async ({ page }) => {
  await mockBalances(page)
  await page.goto("/#balances")
  await expect(page.getByRole("checkbox", { name: /Show zero balances/ })).toBeVisible()
  const toolbar = page.getByRole("region", { name: "Balances" }).locator(".toolbar")
  for (const width of [360, 660, 801, 1024]) {
    await page.setViewportSize({ width, height: 800 })
    expect(await toolbar.evaluate(element => element.scrollWidth <= element.clientWidth), `width ${width}`).toBe(true)
  }
})

test("long names and large balances fit a narrow screen", async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 740 })
  const name = "Savings".repeat(8)
  await page.route(balancesUrl, route => route.fulfill({ json: [{ name, net: "-" + "9".repeat(44) }] }))
  await page.goto("/#balances")
  await expect(page.getByText(name)).toBeVisible()
  expect(await page.evaluate(() => document.body.scrollWidth)).toBe(360)
  await page.getByRole("button", { name: "Custom" }).click()
  const dialog = page.getByRole("dialog")
  await expect(dialog).toBeVisible()
  expect(await dialog.evaluate(element => element.scrollWidth <= element.clientWidth)).toBe(true)
})

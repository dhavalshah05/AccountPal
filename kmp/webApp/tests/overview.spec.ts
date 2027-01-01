import { expect, test, type Page } from "./signedIn"
import { transactionsUrl } from "./transactionsApi"

const summaryUrl = /\/api\/mobile\/summary(\?.*)?$/
const ledgerUrl = /\/api\/mobile\/ledger\?/
const summary = {
  income: "100000", expenses: "37550", savings: "62450",
  assets: "250000", liabilities: "42550", netWorth: "207450",
  breakdown: [
    { id: "7", name: "Travel", amount: "0" },
    { id: "2", name: "Groceries", amount: "37550" },
  ],
  balances: [
    { name: "Cash", net: "250000" }, { name: "HDFC Bank", net: "0" },
    { name: "Investments", net: "0" }, { name: "Old Wallet", net: "0" }, { name: "Card", net: "-42550" },
  ],
}

test.beforeEach(async ({ page, accounts, transactions }) => {
  await page.clock.setFixedTime(new Date("2026-12-15T12:00:00Z"))
  accounts.push({ id: "8", name: "Card", accountType: "LIABILITY", enabled: true, usage: "CREDIT_AND_DEBIT" })
  const entry = (id: string, creditAccountId: string, debitAccountId: string, amountInPaisa: number) =>
    ({ id, date: "2026-12-11", creditAccountId, debitAccountId, amountInPaisa, description: "" })
  transactions.splice(0, transactions.length,
    entry("a", "6", "1", 110000), entry("b", "1", "6", 10000),
    entry("c", "8", "2", 42550), entry("d", "2", "1", 5000))
  await page.route(summaryUrl, route => route.fulfill({ json: summary }))
  await page.route(ledgerUrl, route => {
    const name = new URL(route.request().url()).searchParams.get("account")
    return route.fulfill({ json: {
      account: accounts.find(account => account.name === name), entries: [],
      opening: "0", debit: "0", credit: "0", net: "0", closing: "0",
    } })
  })
})

function requests(page: Page, pattern: RegExp) {
  const calls: string[] = []
  page.on("request", request => {
    if (pattern.test(request.url())) calls.push(new URL(request.url()).search)
  })
  return calls
}

async function chooseDates(page: Page) {
  await page.getByRole("button", { name: "Custom" }).click()
  await page.getByLabel("Start date").fill("2026-12-10")
  await page.getByLabel("End date").fill("2026-12-15")
  await page.getByRole("button", { name: "Apply dates" }).click()
  await expect(page.getByRole("region", { name: "Activity" })).toContainText("10 Dec 2026 – 15 Dec 2026")
}

test("loads on demand, shares dates with Balances and reloads on a start-only change", async ({ page }) => {
  const calls = requests(page, summaryUrl)
  await page.route(/\/api\/mobile\/balances/, route => route.fulfill({ json: summary.balances }))
  await page.goto("/")
  await expect(page.getByText("Cash")).toBeVisible()
  expect(calls).toEqual([])
  await page.getByRole("link", { name: "Overview" }).click()
  await expect(page).toHaveTitle("Overview · AccountPal")
  await expect(page.getByText("₹624.50")).toBeVisible()
  await expect(page.getByText("As of 15 Dec 2026")).toBeVisible()
  await expect(page.getByRole("link", { name: /Savings/ })).toHaveCount(0)
  await chooseDates(page)
  await page.getByRole("link", { name: "Balances" }).click()
  await expect(page.getByRole("button", { name: "Custom" })).toHaveAttribute("aria-pressed", "true")
  await page.getByRole("button", { name: "Lifetime" }).click()
  await expect(page.getByText("All dates")).toBeVisible()
  await page.getByRole("link", { name: "Overview" }).click()
  await expect(page.getByRole("button", { name: "Lifetime" })).toHaveAttribute("aria-pressed", "true")
  await expect(page.getByText("₹624.50")).toBeVisible()
  expect(calls).toEqual(["?start=2026-12-01&end=2026-12-15", "?start=2026-12-10&end=2026-12-15", ""])
})

test("monthly reports exclude prior income and spending even when the ledger has an opening balance", async ({ page, accounts }) => {
  await page.route(summaryUrl, route => route.fulfill({ json: {
    ...summary, breakdown: [{ id: "2", name: "Groceries", amount: "37550" }],
  } }))
  await page.route(/\/api\/mobile\/balances/, route => route.fulfill({ json: [
    { name: "Salary", net: "-100000" },
    { name: "Groceries", net: "37550" },
    { name: "Travel", net: "0" },
  ] }))
  const ledgers = {
    Salary: { opening: "-500000", debit: "10000", credit: "110000", net: "-100000", closing: "-600000" },
    Groceries: { opening: "80000", debit: "42550", credit: "5000", net: "37550", closing: "117550" },
    Travel: { opening: "240000", debit: "0", credit: "0", net: "0", closing: "240000" },
  }
  await page.route(ledgerUrl, route => {
    const query = new URL(route.request().url()).searchParams
    const name = query.get("account") as keyof typeof ledgers
    const account = accounts.find(row => row.name === name)
    return route.fulfill({ json: { account, ...ledgers[name], entries: [] } })
  })

  await page.goto("/#overview")
  const expenses = page.getByRole("region", { name: "Expenses by account" })
  await expect(expenses.getByRole("link")).toHaveText(["Groceries₹375.50"])
  await expenses.getByRole("link").click()
  await expect(page.locator("dt")).toHaveText(["Total debit", "Total credit", "Net expense"])
  await expect(page.locator("dd")).toHaveText(["₹425.50", "₹50", "₹375.50"])
  await page.getByRole("link", { name: "Back to Overview" }).click()
  await page.getByRole("link", { name: "Balances" }).click()
  await page.getByRole("link", { name: /Salary/ }).click()
  await expect(page.locator("dt")).toHaveText(["Total debit", "Total credit", "Net income"])
  await expect(page.locator("dd")).toHaveText(["₹100", "₹1,100", "₹1,000"])
  await page.getByRole("link", { name: "Back to Balances" }).click()
  await page.getByRole("button", { name: "Debit 1" }).click()
  await expect(page.getByRole("listitem")).toHaveText(["Groceries₹375.50"])
  const zeros = page.getByRole("checkbox", { name: "Show zero balances (1)" })
  await zeros.check()
  await page.getByRole("link", { name: /Travel/ }).click()
  await expect(page.locator("dt")).toHaveText(["Total debit", "Total credit", "Net expense"])
  await expect(page.locator("dd")).toHaveText(["₹0", "₹0", "₹0"])
  await expect(page.getByText("No transactions in this period")).toBeVisible()
  await page.getByRole("link", { name: "Back to Balances" }).click()
  await expect(zeros).toBeChecked()
  await zeros.uncheck()
  await expect(page.getByRole("link", { name: /Travel/ })).toHaveCount(0)
})

test("activity shows both directions, keeps the selected breakdown and returns from the dated ledger", async ({ page }) => {
  const calls = requests(page, transactionsUrl)
  const ledgers = requests(page, ledgerUrl)
  const summaries = requests(page, summaryUrl)
  await page.goto("/#overview")
  await chooseDates(page)
  await page.getByRole("link", { name: /^Income/ }).click()
  await expect(page.getByText("₹1,100 credited − ₹100 debited")).toBeVisible()
  await page.getByRole("link", { name: "Back to Overview" }).click()
  await page.getByRole("link", { name: /^Expenses/ }).click()
  await expect(page.getByText("₹425.50 debited − ₹50 credited")).toBeVisible()
  await expect(page.getByText("Travel")).toHaveCount(0)
  await page.getByRole("link", { name: /^Groceries/ }).click()
  await expect(page.getByText("Net expense")).toBeVisible()
  expect(ledgers).toEqual(["?account=Groceries&start=2026-12-10&end=2026-12-15&filterHistory=true"])
  await page.getByRole("link", { name: "Back to Expenses" }).click()
  await expect(page.getByText("Groceries")).toBeVisible()
  expect(calls).toEqual(Array(2).fill("?start=2026-12-10&end=2026-12-15"))
  expect(summaries).toHaveLength(2)
  await page.reload()
  await expect(page.getByText("₹425.50 debited − ₹50 credited")).toBeVisible()
  expect(calls.at(-1)).toBe("?start=2026-12-10&end=2026-12-15")
  expect(summaries.at(-1)).toBe("?start=2026-12-10&end=2026-12-15")
})

test("positions reuse closing balances and open ledgers through the closing date", async ({ page }) => {
  const calls = requests(page, transactionsUrl)
  const ledgers = requests(page, ledgerUrl)
  await page.goto("/#overview")
  await page.getByRole("link", { name: /^Assets/ }).click()
  await expect(page.getByRole("link", { name: /Cash/ })).toContainText("₹2,500")
  await expect(page.getByText("Old Wallet")).toBeVisible()
  await expect(page.getByText("Card")).toHaveCount(0)
  await page.goBack()
  await page.getByRole("link", { name: /^Liabilities/ }).click()
  await expect(page.getByRole("link", { name: /Card/ })).toContainText("₹425.50")
  await expect(page.getByText("Cash")).toHaveCount(0)
  await page.goBack()
  await page.getByRole("link", { name: /^Net worth/ }).click()
  await expect(page.getByText("₹2,500 − ₹425.50")).toBeVisible()
  await page.getByRole("link", { name: /Card/ }).click()
  await expect(page.getByText("Through 15 Dec 2026")).toBeVisible()
  await expect(page.getByText("Closing balance")).toBeVisible()
  expect(ledgers).toEqual(["?account=Card&end=2026-12-15&filterHistory=true"])
  await page.goBack()
  await expect(page.getByText("₹2,500 − ₹425.50")).toBeVisible()
  await page.goForward()
  await expect(page.getByRole("link", { name: "Back to Net worth" })).toBeVisible()
  expect(calls).toEqual([])
})

test("expense rows go straight to the ledger, including net-zero activity and Lifetime", async ({ page }) => {
  const ledgers = requests(page, ledgerUrl)
  await page.goto("/#overview")
  await chooseDates(page)
  await page.getByRole("link", { name: /^Groceries/ }).click()
  await expect(page.getByText("Opening balance")).toHaveCount(0)
  await expect(page.getByText("Net expense")).toBeVisible()
  await page.getByRole("link", { name: "Back to Overview" }).click()
  await expect(page.getByRole("button", { name: "Custom" })).toHaveAttribute("aria-pressed", "true")
  await page.getByRole("button", { name: "Lifetime" }).click()
  await expect(page).toHaveURL(/#overview\?period=lifetime$/)
  await page.reload()
  await expect(page.getByRole("button", { name: "Lifetime" })).toHaveAttribute("aria-pressed", "true")
  await page.getByRole("link", { name: /^Travel/ }).click()
  await expect(page.getByText("Opening balance")).toHaveCount(0)
  await expect(page.getByText("Net expense")).toBeVisible()
  expect(ledgers).toEqual([
    "?account=Groceries&start=2026-12-10&end=2026-12-15&filterHistory=true",
    "?account=Travel&filterHistory=true",
  ])
})

test("mismatched totals hide detail and refresh Overview", async ({ page, transactions }) => {
  transactions.length = 0
  const calls = requests(page, summaryUrl)
  await page.goto("/#overview/expenses")
  await expect(page.getByRole("alert")).toContainText("no longer match")
  await expect(page.getByText("Groceries")).toHaveCount(0)
  await page.getByRole("button", { name: "Refresh Overview" }).click()
  await expect(page.getByRole("heading", { name: "Overview" })).toBeVisible()
  await expect.poll(() => calls.length).toBe(2)
})

test("network errors can be retried and failed refresh preserves the previous summary", async ({ page }) => {
  const failOnce = () => page.route(summaryUrl, route => route.fulfill({ status: 503 }), { times: 1 })
  await failOnce()
  await page.goto("/#overview")
  await page.getByRole("button", { name: "Try again" }).click()
  await expect(page.getByText("₹624.50")).toBeVisible()
  await failOnce()
  await page.getByRole("button", { name: "Refresh overview" }).click()
  await expect(page.getByRole("alert")).toContainText("server is unavailable")
  await expect(page.getByText("₹624.50")).toBeVisible()
  await page.getByRole("button", { name: "Dismiss" }).click()
  await page.route(transactionsUrl, route => route.fulfill({ status: 503 }), { times: 1 })
  await page.getByRole("link", { name: /^Income/ }).click()
  await page.getByRole("button", { name: "Try again" }).click()
  await expect(page.getByText("Salary")).toBeVisible()
})

test("negative paisa, huge values and zero rows fit a phone", async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 810 })
  await page.route(summaryUrl, route => route.fulfill({ json: {
    ...summary, savings: "-5", assets: "9223372036854775809", breakdown: [
      { id: "1", name: "Refund", amount: "-5" }, ...summary.breakdown,
    ],
  } }))
  await page.goto("/#overview")
  await expect(page.getByText("−₹0.05")).toHaveCount(2)
  await expect(page.getByText("₹92,23,37,20,36,85,47,758.09")).toBeVisible()
  const rows = page.getByRole("region", { name: "Expenses by account" }).getByRole("link")
  await expect(rows).toContainText(["Groceries", "Travel", "Refund"])
  expect(await page.evaluate(() => document.body.scrollWidth)).toBe(360)
  await page.getByRole("link", { name: /^Expenses/ }).click()
  await expect(page.getByText("₹425.50 debited − ₹50 credited")).toBeVisible()
  expect(await page.evaluate(() => document.body.scrollWidth)).toBe(360)
})

test("a zero report and empty breakdown keep their totals", async ({ page, accounts, transactions }) => {
  accounts.length = 0
  transactions.length = 0
  await page.route(summaryUrl, route => route.fulfill({ json: {
    income: "0", expenses: "0", savings: "0", assets: "0", liabilities: "0", netWorth: "0", breakdown: [], balances: [],
  } }))
  await page.goto("/#overview")
  await expect(page.getByText("No expense activity in this period.")).toBeVisible()
  await page.getByRole("link", { name: /^Income/ }).click()
  await expect(page.getByText("No entries in this period.")).toBeVisible()
  await page.goBack()
  await page.getByRole("link", { name: /^Net worth/ }).click()
  await expect(page.getByText("No accounts in this group.")).toHaveCount(2)
})

test("lifetime refunds keep their sign and precision above the JavaScript safe integer limit", async ({ page }) => {
  await page.route(summaryUrl, route => route.fulfill({ json: {
    ...summary, expenses: "-60125", breakdown: [{ id: "2", name: "Groceries", amount: "-60125" }],
  } }))
  await page.route(transactionsUrl, route => {
    const transaction = {
      date: "2026-12-01", description: "", creditAccountName: "Groceries", debitAccountName: "Cash",
    }
    const entries = [
      { ...transaction, id: "1", creditAccountId: "2", debitAccountId: "1", amountInPaisa: "9007199254740993" },
      { ...transaction, id: "2", creditAccountId: "1", debitAccountId: "2", amountInPaisa: "9007199254680868",
        creditAccountName: "Cash", debitAccountName: "Groceries" },
    ]
    return route.fulfill({ json: entries })
  })
  const calls = requests(page, transactionsUrl)
  await page.goto("/#overview/expenses?period=lifetime")
  await expect(page.getByRole("link", { name: /Groceries/ })).toContainText("−₹601.25")
  expect(calls).toEqual([""])
})

test("a session expiry clears Overview and closes the breakdown", async ({ page }) => {
  await page.goto("/#overview")
  await expect(page.getByText("₹624.50")).toBeVisible()
  await page.route(transactionsUrl, route => route.fulfill({ status: 401 }))
  await page.getByRole("link", { name: /^Income/ }).click()
  await expect(page.getByRole("link", { name: "Sign in with Google" })).toBeVisible()
  await expect(page.getByText("₹624.50")).toHaveCount(0)
  await expect(page.getByRole("navigation")).toHaveCount(0)
})

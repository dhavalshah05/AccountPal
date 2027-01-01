import { expect, test, type Page } from "./signedIn"

const ledgerUrl = /\/api\/mobile\/ledger\?.*$/
const balancesUrl = /\/api\/mobile\/balances(\?.*)?$/
const description = "Dinner with friends after the show, including the shared taxi home."
const baseLedger = {
  opening: "0", debit: "8500", credit: "46000", net: "-37500", closing: "-37500",
  entries: [
    { id: "1", date: "2026-12-12", otherAccount: "Food", description, creditInPaisa: 45000, debitInPaisa: null },
    { id: "2", date: "2026-12-12", otherAccount: "Bank", description: "", creditInPaisa: null, debitInPaisa: 8500 },
    { id: "3", date: "2026-11-29", otherAccount: "Taxi", description: "", creditInPaisa: 1000, debitInPaisa: null },
  ],
}

async function mockLedger(page: Page) {
  const requests: Record<string, string>[] = []
  await page.route(ledgerUrl, route => {
    const query = Object.fromEntries(new URL(route.request().url()).searchParams)
    requests.push(query)
    const name = query.account
    const account = { id: "1", name, accountType: "ASSET", usage: "CREDIT_AND_DEBIT", enabled: name !== "Old Wallet" }
    const ledger = { ...baseLedger, account }
    if (query.start === "2026-12-01") {
      ledger.opening = "-1000"
      ledger.credit = "45000"
      ledger.net = "-36500"
      if (query.filterHistory === "true") ledger.entries = baseLedger.entries.slice(0, 2)
    }
    return route.fulfill({ json: ledger })
  })
  return requests
}

test("account name opens full history, while the pencil still edits", async ({ page }) => {
  const requests = await mockLedger(page)
  await page.goto("/")
  await page.getByRole("button", { name: "Disabled 1" }).click()
  await page.getByRole("link", { name: "Old Wallet" }).click()
  await expect(page).toHaveTitle("Account ledger · AccountPal")
  await expect(page.getByRole("heading", { name: "Old Wallet" })).toBeVisible()
  await expect(page.getByText("Disabled account")).toBeVisible()
  await expect(page.getByText("₹375 Credit")).toBeVisible()
  await expect(page.getByText("Opening balance")).toHaveCount(0)
  await expect(page.locator("time")).toHaveText(["12 Dec 2026", "29 Nov 2026"])
  await expect(page.getByRole("listitem")).toContainText([
    /₹450 Credit.*Dinner.*Food/, /₹85 Debit.*Bank/, /₹10 Credit.*Taxi/,
  ])
  await expect(page.getByText(description)).toBeVisible()
  await expect(page.getByText("2 entries")).toHaveCount(0)
  const filters = page.getByRole("group", { name: "Filter transaction history" })
  const all = filters.getByRole("button", { name: "All" })
  await expect(all).toHaveAttribute("aria-pressed", "true")
  await filters.getByRole("button", { name: "Debit" }).click()
  await expect(page.getByRole("listitem")).toHaveText([/₹85\s*Bank/])
  await expect(page.locator("time")).toHaveText(["12 Dec 2026"])
  await expect(page.getByText("₹375 Credit")).toBeVisible()
  await filters.getByRole("button", { name: "Credit" }).click()
  await expect(page.getByRole("listitem")).toHaveText([/₹450\s*Dinner.*Food/, /₹10\s*Taxi/])
  await all.click()
  await expect(page.getByRole("listitem")).toHaveText([
    /₹450 Credit.*Dinner.*Food/, /₹85 Debit.*Bank/, /₹10 Credit.*Taxi/,
  ])
  expect(requests).toEqual([{ account: "Old Wallet", filterHistory: "false" }])
  await page.getByRole("link", { name: "Back to Accounts" }).click()
  await expect(page.getByRole("button", { name: "Disabled 1" })).toHaveAttribute("aria-pressed", "true")
  await page.getByRole("button", { name: "Edit Old Wallet" }).click()
  await expect(page.getByRole("dialog")).toBeVisible()
})

test("totals filtering leaves history intact and persists across accounts until cleared", async ({ page }) => {
  const requests = await mockLedger(page)
  await page.goto("/")
  await page.getByRole("link", { name: "Cash" }).click()
  await page.getByRole("button", { name: "Filter totals" }).click()
  await page.getByLabel("Start date").fill("2026-12-01")
  await page.getByLabel("End date").fill("2026-11-30")
  await page.getByRole("button", { name: "Apply dates" }).click()
  await expect(page.getByRole("alert")).toContainText("on or before")
  await page.getByLabel("End date").fill("")
  await page.getByRole("button", { name: "Apply dates" }).click()
  await expect(page.getByText("₹365 Credit")).toBeVisible()
  await expect(page.getByText("Taxi", { exact: true })).toBeVisible()
  expect(requests).toHaveLength(2)
  expect(requests[1]).toEqual({ account: "Cash", start: "2026-12-01", filterHistory: "false" })
  await page.goBack()
  await page.getByRole("link", { name: "HDFC Bank" }).click()
  await expect(page.getByText("From 1 Dec 2026")).toBeVisible()
  await expect(page.getByText("₹365 Credit")).toBeVisible()
  await page.getByRole("button", { name: "Filter totals" }).click()
  await page.getByRole("button", { name: "Clear dates" }).click()
  await expect(page.getByText("₹375 Credit")).toBeVisible()
  expect(requests.at(-1)).toEqual({ account: "HDFC Bank", filterHistory: "false" })
})

test("Balances keeps the selected dates, side and sorting through Back and Forward", async ({ page }) => {
  const requests = await mockLedger(page)
  const name = "Bank + Cash & #1"
  await page.route(balancesUrl, route => route.fulfill({ json: [{ name, net: "-37500" }] }))
  await page.goto("/#balances")
  await page.getByRole("button", { name: "Custom" }).click()
  await page.getByLabel("Start date").fill("2026-12-01")
  await page.getByLabel("End date").fill("2026-12-15")
  await page.getByRole("button", { name: "Apply dates" }).click()
  await page.getByLabel("Sort by").selectOption("HIGHEST_BALANCE")
  await page.getByRole("link", { name: /Bank \+ Cash/ }).click()
  await expect(page.getByText("1 Dec 2026 – 15 Dec 2026")).toBeVisible()
  await expect(page.getByRole("button", { name: "Filter totals" })).toHaveCount(0)
  await expect(page.getByText("Net balance")).toHaveCount(0)
  await expect(page.locator("dd")).toHaveText(["₹10 Credit", "₹85", "₹450", "₹375 Credit"])
  await expect(page.getByRole("listitem")).toHaveCount(2)
  await expect(page.getByText("Taxi", { exact: true })).toHaveCount(0)
  expect(requests).toEqual([{ account: name, start: "2026-12-01", end: "2026-12-15", filterHistory: "true" }])
  await page.goBack()
  await expect(page.getByLabel("Sort by")).toHaveValue("HIGHEST_BALANCE")
  await expect(page.getByRole("button", { name: "Custom" })).toHaveAttribute("aria-pressed", "true")
  await expect(page.getByRole("button", { name: "Credit 1" })).toHaveAttribute("aria-pressed", "true")
  await page.goForward()
  await expect(page.getByText("Closing balance")).toBeVisible()
  await page.getByRole("link", { name: "Back to Balances" }).click()
  await expect(page.getByText("Balances as of 15 Dec 2026")).toBeVisible()
  await page.getByRole("link", { name: "Accounts" }).click()
  await page.getByRole("link", { name: "Cash" }).click()
  await expect(page.getByText("Net balance")).toBeVisible()
  expect(requests.at(-1)).toEqual({ account: "Cash", filterHistory: "false" })
})

test("empty report history keeps carried balances visible on a phone", async ({ page, accounts }) => {
  await page.setViewportSize({ width: 360, height: 740 })
  const amount = "9223372036854775809"
  const account = accounts[0]
  await page.route(balancesUrl, route => route.fulfill({ json: [{ name: account.name, net: amount }] }))
  await page.route(ledgerUrl, route => route.fulfill({ json: {
    account, opening: amount, debit: "0", credit: "0", net: "0", closing: amount, entries: [],
  } }))
  await page.goto("/#balances")
  await page.getByRole("button", { name: "Debit 1" }).click()
  await page.getByRole("link", { name: /Cash/ }).click()
  await expect(page.getByText("No transactions in this period")).toBeVisible()
  await expect(page.getByText("₹92,23,37,20,36,85,47,758.09 Debit")).toHaveCount(2)
  expect(await page.evaluate(() => document.body.scrollWidth)).toBe(360)
  await page.getByRole("link", { name: "Back to Balances" }).click()
  await expect(page.getByRole("button", { name: "Debit 1" })).toHaveAttribute("aria-pressed", "true")
})

test("lifetime report renders both postings once and omits a side for zero balances", async ({ page, accounts }) => {
  await page.route(balancesUrl, route => route.fulfill({ json: [{ name: "Cash", net: "0" }] }))
  await page.route(ledgerUrl, route => route.fulfill({ json: {
    account: accounts[0], opening: "0", debit: "100", credit: "100", net: "0", closing: "0",
    entries: [{ id: "1", otherAccount: "Cash", date: "2026-12-15", description: "", debitInPaisa: 100, creditInPaisa: 100 }],
  } }))
  await page.goto("/#balances")
  await page.getByRole("button", { name: "Lifetime" }).click()
  await page.getByRole("checkbox", { name: /Show zero balances/ }).check()
  const request = page.waitForRequest(ledgerUrl)
  await page.getByRole("link", { name: /Cash/ }).click()
  expect(new URL((await request).url()).searchParams.toString()).toBe("account=Cash&filterHistory=true")
  await expect(page.locator("dd")).toHaveText(["₹0", "₹1", "₹1", "₹0"])
  await expect(page.getByRole("listitem")).toHaveText([/₹1 Debit.*₹1 Credit.*Cash/])
  await expect(page.getByText("1 entry")).toHaveCount(0)
  await page.getByRole("button", { name: "Credit", exact: true }).click()
  await expect(page.getByRole("listitem")).toHaveText([/₹1\s*Cash/])
  await expect(page.getByRole("listitem")).not.toContainText("Debit")
})

test("retries unavailable accounts, keeps rows on failed refresh and closes on expiry", async ({ page }) => {
  await mockLedger(page)
  const failOnce = (status: number) => page.route(ledgerUrl, route => route.fulfill({ status }), { times: 1 })
  await failOnce(400)
  await page.goto("/#accounts/ledger?account=Cash")
  await expect(page.getByRole("alert")).toContainText("account is unavailable")
  await page.getByRole("button", { name: "Try again" }).click()
  await expect(page.getByText("Food")).toBeVisible()
  await failOnce(503)
  const refresh = page.getByRole("button", { name: "Refresh ledger" })
  await refresh.click()
  await expect(page.getByRole("alert")).toContainText("server is unavailable")
  await expect(page.getByText("Food")).toBeVisible()
  await page.getByRole("button", { name: "Dismiss" }).click()
  await expect(page.getByRole("alert")).toHaveCount(0)
  await failOnce(401)
  await refresh.click()
  await expect(page.getByRole("link", { name: "Sign in with Google" })).toBeVisible()
  await expect(page.getByText("Food")).toHaveCount(0)
})

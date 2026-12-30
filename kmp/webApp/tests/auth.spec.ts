import { mockTransactions } from "./transactionsApi"
import { accountsUrl, mockAccounts } from "./accountsApi"
import { expect, test, type Page } from "@playwright/test"
import { profile } from "./signedIn"

const profileUrl = "**/api/mobile/profile"
const csrfUrl = "**/api/mobile/csrf"
const logoutUrl = "**/api/mobile/logout"
const csrf = { token: "session-token", authenticated: true }

test.beforeEach(async ({ page }) => {
  const accounts = await mockAccounts(page)
  await mockTransactions(page, accounts)
})

async function openWorkspace(page: Page) {
  await page.route(profileUrl, route => route.fulfill({ json: profile }))
  await page.goto("/")
  await expect(page.getByRole("button", { name: "All 7" })).toBeVisible()
}

test("a signed-out user can start Spring Google login and restore the returned session", async ({ page }) => {
  let signedIn = false
  await page.route(profileUrl, route => signedIn
    ? route.fulfill({ json: profile })
    : route.fulfill({ status: 401 }))
  await page.route("**/oauth2/authorization/google", route => {
    signedIn = true
    return route.fulfill({ status: 302, headers: { Location: "/" } })
  })
  let loads = 0
  await page.route(accountsUrl, route => {
    loads++
    return route.fallback()
  })
  await page.goto("/")
  const login = page.getByRole("link", { name: "Sign in with Google" })
  await expect(login).toHaveAttribute("href", "/oauth2/authorization/google")
  await expect(page.getByRole("navigation")).toHaveCount(0)
  expect(loads).toBe(0)
  await login.click()
  await expect(page.getByRole("heading", { name: "Accounts" })).toBeVisible()
  await expect(page.getByText(profile.email)).toBeVisible()
  await expect(page.getByText("HDFC Bank")).toBeVisible()
  await expect(page.getByText(/sample accounts/i)).toHaveCount(0)
  expect(loads).toBe(1)
})

test("OAuth failure offers a fresh login on a narrow screen", async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 640 })
  await page.route(profileUrl, route => route.fulfill({ status: 401 }))
  await page.goto("/login?error")
  await expect(page.getByRole("alert")).toContainText("Google sign-in failed")
  await expect(page.getByRole("link", { name: "Sign in with Google" })).toBeVisible()
  expect(await page.evaluate(() => document.body.scrollWidth)).toBe(360)
})

test("checks the profile once per load and keeps the selected page on reload", async ({ page }) => {
  let checks = 0
  await page.route(profileUrl, route => {
    checks++
    return route.fulfill({ json: { ...profile, email: null } })
  })
  await page.goto("/#transactions")
  await expect(page.getByText("8 transactions")).toBeVisible()
  await page.reload()
  await expect(page.getByText("8 transactions")).toBeVisible()
  await expect(page.getByRole("button", { name: "Sign out" })).toBeVisible()
  expect(checks).toBe(2)
})

test("a failed profile check only shows the workspace after a successful retry", async ({ page }) => {
  await page.route(profileUrl, route => route.fulfill({ json: profile }))
  await page.route(profileUrl, route => route.fulfill({ status: 503 }), { times: 1 })
  await page.goto("/")
  await expect(page.getByRole("alert")).toContainText("temporarily unavailable")
  await expect(page.getByRole("navigation")).toHaveCount(0)
  await expect(page.getByRole("link", { name: "Sign in with Google" })).toHaveCount(0)
  await page.getByRole("button", { name: "Try again" }).click()
  await expect(page.getByText("HDFC Bank")).toBeVisible()
})

test("setup required blocks the ledger until the server confirms completion", async ({ page }) => {
  await page.route(profileUrl, route => route.fulfill({ json: profile }))
  await page.route(profileUrl, route => route.fulfill({ json: { ...profile, setupRequired: true } }), { times: 1 })
  await page.goto("/")
  await expect(page.getByRole("heading", { name: "Finish account setup" })).toBeVisible()
  await expect(page.getByRole("button", { name: "Sign out" })).toBeVisible()
  await expect(page.getByRole("navigation")).toHaveCount(0)
  await page.getByRole("button", { name: "Check again" }).click()
  await expect(page.getByText("HDFC Bank")).toBeVisible()
})

test("logout posts the session CSRF token and removes the workspace", async ({ page }) => {
  await openWorkspace(page)
  await page.route(csrfUrl, route => route.fulfill({ json: csrf }))
  await page.route(logoutUrl, route => route.fulfill({ status: 204 }))
  const request = page.waitForRequest(logoutUrl)
  await page.getByRole("button", { name: "Sign out" }).click()
  const logout = await request
  expect(logout.method()).toBe("POST")
  expect(logout.headers()["x-csrf-token"]).toBe(csrf.token)
  await expect(page.getByRole("link", { name: "Sign in with Google" })).toBeVisible()
  await expect(page.getByRole("navigation")).toHaveCount(0)
  await expect(page.getByText(profile.email)).toHaveCount(0)
})

test("a failed logout preserves the current search and allows retry", async ({ page }) => {
  await openWorkspace(page)
  await page.route(csrfUrl, route => route.fulfill({ json: csrf }))
  await page.route(logoutUrl, route => route.fulfill({ status: 204 }))
  await page.route(logoutUrl, route => route.fulfill({ status: 500 }), { times: 1 })
  const search = page.getByRole("textbox", { name: "Search accounts" })
  await search.fill("Bank")
  const logout = page.getByRole("button", { name: "Sign out" })
  await logout.click()
  await expect(page.getByRole("alert")).toContainText("Couldn’t confirm sign-out")
  await expect(search).toHaveValue("Bank")
  await logout.click()
  await expect(page.getByRole("link", { name: "Sign in with Google" })).toBeVisible()
})

test("an expired session returns to login without posting logout", async ({ page }) => {
  await openWorkspace(page)
  await page.route(csrfUrl, route => route.fulfill({ json: { ...csrf, authenticated: false } }))
  let posted = false
  await page.route(logoutUrl, route => {
    posted = true
    return route.fulfill({ status: 401 })
  })
  await page.getByRole("button", { name: "Sign out" }).click()
  await expect(page.getByRole("link", { name: "Sign in with Google" })).toBeVisible()
  expect(posted).toBe(false)
})

test("a cached page rechecks the session before showing a new user's ledger", async ({ page }) => {
  await openWorkspace(page)
  const search = page.getByRole("textbox", { name: "Search accounts" })
  await search.fill("Groceries")

  await page.route(profileUrl, route => route.fulfill({ status: 401 }), { times: 1 })
  await page.evaluate(() => window.dispatchEvent(new PageTransitionEvent("pageshow", { persisted: true })))
  await expect(page.getByRole("link", { name: "Sign in with Google" })).toBeVisible()
  await expect(search).toHaveCount(0)

  const nextUser = { ...profile, googleId: "456", email: "second@example.test" }
  await page.route(profileUrl, route => route.fulfill({ json: nextUser }))
  await page.evaluate(() => window.dispatchEvent(new PageTransitionEvent("pageshow", { persisted: true })))
  await expect(page.getByText(nextUser.email)).toBeVisible()
  await expect(search).toHaveValue("")
  await expect(page.getByText("HDFC Bank")).toBeVisible()
})

test("the loading screen hides the ledger until the profile check completes", async ({ page }) => {
  await page.route(profileUrl, async route => {
    await expect(page.getByRole("status")).toHaveText("Checking your session…")
    await expect(page.getByRole("navigation")).toHaveCount(0)
    await route.fulfill({ json: profile })
  })
  await page.goto("/")
  await expect(page.getByText("HDFC Bank")).toBeVisible()
})

test("an expired Accounts request closes the workspace and clears its rows", async ({ page }) => {
  await openWorkspace(page)
  await page.route(accountsUrl, route => route.fulfill({ status: 401 }))
  await page.getByRole("button", { name: "Refresh accounts" }).click()
  await expect(page.getByRole("link", { name: "Sign in with Google" })).toBeVisible()
  await expect(page.getByText("HDFC Bank")).toHaveCount(0)
  await expect(page.getByRole("navigation")).toHaveCount(0)
})

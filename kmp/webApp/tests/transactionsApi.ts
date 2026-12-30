import { expect, type Page } from "@playwright/test"
import type { mockAccounts } from "./accountsApi"

export const transactionsUrl = /\/api\/mobile\/transactions(\?.*)?$/
const deletedAt = "2026-12-12T15:20:59.123456+05:30"

type Input = {
  date: string
  amountInPaisa: number
  creditAccountId: string
  debitAccountId: string
  description: string
}

function entry(id: string, day: string, amountInPaisa: number, creditAccountId: string, debitAccountId: string, description: string) {
  return { id, date: "2026-12-" + day, amountInPaisa, creditAccountId, debitAccountId, description }
}

export async function mockTransactions(page: Page, accounts: Awaited<ReturnType<typeof mockAccounts>>) {
  const entries = [
    entry("8", "12", 124550, "3", "2", "Weekly groceries"),
    entry("7", "12", 18000, "1", "7", "Taxi fare"),
    entry("6", "11", 50000, "3", "7", "Metro card"),
    entry("5", "09", 186000, "3", "7", "Train tickets"),
    entry("4", "09", 32000, "1", "2", ""),
    entry("3", "05", 300000, "3", "1", "ATM withdrawal"),
    entry("2", "01", 1000000, "5", "4", "Monthly investment"),
    entry("1", "01", 8500000, "6", "3", "December salary"),
  ]
  const deleted = new Set<string>()

  function snapshot(row: Input & { id: string }) {
    return {
      ...row,
      creditAccountName: accounts.find(a => a.id === row.creditAccountId)?.name,
      debitAccountName: accounts.find(a => a.id === row.debitAccountId)?.name,
    }
  }

  await page.route(transactionsUrl, route => {
    const request = route.request()
    if (request.method() === "POST") {
      const input: Input = request.postDataJSON()
      entries.unshift({ id: String(entries.length + 1), ...input })
      return route.fulfill({ status: 201 })
    }
    const query = new URL(request.url()).searchParams
    const start = query.get("start")
    const end = query.get("end")
    const rows = entries.filter(row => !deleted.has(row.id) && (!start || row.date >= start) && (!end || row.date <= end))
    rows.sort((a, b) => b.date.localeCompare(a.date))
    return route.fulfill({ json: rows.map(snapshot) })
  })

  await page.route("**/api/mobile/transactions/*/edit", route => {
    const { original, changes } = route.request().postDataJSON()
    const row = entries.find(item => item.id === original.id)!
    expect(route.request().url()).toContain("/transactions/" + row.id + "/edit")
    expect(original).toEqual(snapshot(row))
    Object.assign(row, changes)
    return route.fulfill({ status: 204 })
  })

  await page.route("**/api/mobile/transactions/*/delete", route => {
    const original = route.request().postDataJSON()
    const row = entries.find(item => item.id === original.id)!
    expect(original).toEqual(snapshot(row))
    deleted.add(row.id)
    return route.fulfill({ json: { deletedAt } })
  })

  await page.route("**/api/mobile/transactions/*/restore", route => {
    const id = route.request().url().split("/").at(-2)!
    expect(route.request().postDataJSON()).toEqual({ deletedAt })
    expect(deleted.delete(id)).toBe(true)
    return route.fulfill({ status: 204 })
  })
  return entries
}

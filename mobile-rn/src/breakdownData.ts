import { get } from './api';
import {
  query,
  type Account,
  type Entry,
  type Page,
  type Summary,
} from './model';

export type BreakdownPage = Extract<Page, { kind: 'breakdown' }>;
type Activity = { debit: bigint; credit: bigint };
export type AccountLine = {
  name: string;
  amount: bigint;
  activity?: Activity;
};
export type Section = {
  title: string;
  lines: AccountLine[];
  total: bigint;
};

function section(
  title: string,
  lines: AccountLine[],
  expected: string,
): Section {
  const total = lines.reduce((sum, line) => sum + line.amount, 0n);
  // A different device may have edited the ledger since Overview loaded.
  if (total !== BigInt(expected)) throw new Error(changedMessage);
  return { title, lines, total };
}

export const changedMessage =
  'These accounts no longer match the Overview total.';

type ExpenseAmount = { name: string; amount: string | bigint };

export function highestExpenseFirst(a: ExpenseAmount, b: ExpenseAmount) {
  const first = BigInt(a.amount);
  const second = BigInt(b.amount);
  if (first === second) return a.name.localeCompare(b.name);
  return first > second ? -1 : 1;
}

function activitySection(
  accounts: Account[],
  entries: Entry[],
  page: BreakdownPage,
) {
  const income = page.metric === 'income';
  const type = income ? 'INCOME' : 'EXPENSE';
  const byId = new Map<string, Activity>();
  for (const account of accounts) {
    if (account.accountType === type)
      byId.set(account.id, { debit: 0n, credit: 0n });
  }
  for (const entry of entries) {
    const debit = byId.get(entry.debitAccountId);
    const credit = byId.get(entry.creditAccountId);
    const amount = BigInt(entry.amountInPaisa);
    if (debit) debit.debit += amount;
    if (credit) credit.credit += amount;
  }
  const lines: AccountLine[] = [];
  for (const account of accounts) {
    const activity = byId.get(account.id);
    if (!activity || (activity.debit === 0n && activity.credit === 0n))
      continue;
    const amount = income
      ? activity.credit - activity.debit
      : activity.debit - activity.credit;
    lines.push({ name: account.name, amount, activity });
  }
  if (!income) lines.sort(highestExpenseFirst);
  return section(
    income ? 'Income by account' : 'Expenses by account',
    lines,
    page.summary[page.metric],
  );
}

function positionSection(
  accounts: Account[],
  summary: Summary,
  type: 'ASSET' | 'LIABILITY',
) {
  const asset = type === 'ASSET';
  const balances = new Map(summary.balances.map(b => [b.name, BigInt(b.net)]));
  const lines: AccountLine[] = [];
  for (const account of accounts) {
    if (account.accountType !== type) continue;
    const net = balances.get(account.name);
    if (net === undefined) throw new Error(changedMessage);
    lines.push({ name: account.name, amount: asset ? net : -net });
  }
  return asset
    ? section('Assets', lines, summary.assets)
    : section('Liabilities', lines, summary.liabilities);
}

export async function loadBreakdown(page: BreakdownPage) {
  const { metric, range, summary } = page;
  const accounts = await get<Account[]>('/accounts');
  switch (metric) {
    case 'income':
    case 'expenses': {
      const entries = await get<Entry[]>(query('/transactions', range));
      return [activitySection(accounts, entries, page)];
    }
    case 'assets':
      return [positionSection(accounts, summary, 'ASSET')];
    case 'liabilities':
      return [positionSection(accounts, summary, 'LIABILITY')];
    case 'netWorth':
      return [
        positionSection(accounts, summary, 'ASSET'),
        positionSection(accounts, summary, 'LIABILITY'),
      ];
  }
}

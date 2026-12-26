export type Usage = 'CREDIT_AND_DEBIT' | 'CREDIT_ONLY' | 'DEBIT_ONLY';
export const uses: Record<Usage, string> = {
  CREDIT_AND_DEBIT: 'Credit & debit',
  CREDIT_ONLY: 'Credit only',
  DEBIT_ONLY: 'Debit only',
};
export const accountTypes = {
  ASSET: 'Asset',
  LIABILITY: 'Liability',
  INCOME: 'Income',
  EXPENSE: 'Expense',
  EQUITY: 'Equity',
};
export type AccountType = keyof typeof accountTypes;
export type Account = {
  accountType: AccountType;
  id: string;
  name: string;
  usage: Usage;
  enabled: boolean;
};
export type Balance = { name: string; net: string };
export type Profile = {
  email: string;
  googleId: string;
  setupRequired: boolean;
};
export type Summary = {
  income: string;
  expenses: string;
  savings: string;
  assets: string;
  liabilities: string;
  netWorth: string;
  breakdown: { id: string; name: string; amount: string }[];
  balances: Balance[];
};
export type Entry = {
  id: string;
  date: string;
  amountInPaisa: string;
  creditAccountId: string;
  creditAccountName: string;
  debitAccountId: string;
  debitAccountName: string;
  description: string;
};
export type Posting = {
  id: string;
  date: string;
  creditInPaisa: string | null;
  debitInPaisa: string | null;
  description: string;
  otherAccount: string;
};
export type Ledger = {
  account: Account;
  entries: Posting[];
  opening: string;
  closing: string;
  net: string;
  credit: string;
  debit: string;
};
export type Range = { start?: string; end?: string };
export type Tab = 'Entries' | 'Overview' | 'Balances' | 'Accounts' | 'Inbox';
export type Metric =
  | 'income'
  | 'expenses'
  | 'assets'
  | 'liabilities'
  | 'netWorth';
export const metricLabels: Record<Metric, string> = {
  income: 'Income',
  expenses: 'Expenses',
  assets: 'Assets',
  liabilities: 'Liabilities',
  netWorth: 'Net worth',
};
export type Page =
  | { kind: 'profile' }
  | { kind: 'breakdown'; metric: Metric; range: Range; summary: Summary }
  | { kind: 'learning' }
  | { kind: 'ledger'; name: string; range: Range; fromDashboard: boolean }
  | { kind: 'account'; account?: Account }
  | { kind: 'entry'; entry?: Entry; draft?: Draft };

export type Draft = {
  id: string;
  date: string;
  amountInPaisa: string | null;
  source: string | null;
  merchant: string | null;
  creditAccountId: string | null;
  debitAccountId: string | null;
  duplicate: boolean;
  retrying: boolean;
  readyForReview?: boolean;
};
export function today() {
  return new Date(Date.now() + 330 * 60000).toISOString().slice(0, 10);
}
export function month(): Range {
  const end = today();
  return { start: end.slice(0, 8) + '01', end };
}
export function dateLabel(date: string) {
  const [year, m, d] = date.split('-');
  return (
    Number(d) +
    ' ' +
    [
      'Jan',
      'Feb',
      'Mar',
      'Apr',
      'May',
      'Jun',
      'Jul',
      'Aug',
      'Sep',
      'Oct',
      'Nov',
      'Dec',
    ][Number(m) - 1] +
    ' ' +
    year
  );
}
export function rangeLabel(range: Range) {
  if (range.start && range.end)
    return dateLabel(range.start) + ' – ' + dateLabel(range.end);
  if (range.start) return 'From ' + dateLabel(range.start);
  if (range.end) return 'Through ' + dateLabel(range.end);
  return 'All dates';
}
export function decimal(minorUnits: string) {
  const digits = minorUnits.replace(/^-/, '').padStart(3, '0');
  return digits.slice(0, -2) + '.' + digits.slice(-2);
}
export function money(minorUnits: string, compact = false) {
  const [whole, cents] = decimal(minorUnits).split('.');
  return (
    '₹' +
    whole.replace(/(\d)(?=(\d\d)*\d{3}$)/g, '$1,') +
    (compact && cents === '00' ? '' : '.' + cents)
  );
}
export function signedMoney(value: string) {
  return (value.startsWith('-') ? '−' : '') + money(value, true);
}
export function side(value: string) {
  return BigInt(value) < 0n
    ? 'Credit'
    : BigInt(value) > 0n
    ? 'Debit'
    : 'Settled';
}
export function paisa(input: string) {
  const value = input.trim();
  if (!/^(?:\d+(?:\.\d{0,2})?|\.\d{1,2})$/.test(value))
    throw Error('Enter a rupee amount with up to two decimal places.');
  const [whole, cents = ''] = value.split('.');
  const amount = BigInt(whole + cents.padEnd(2, '0'));
  if (amount <= 0n || amount > 9223372036854775807n)
    throw Error('Enter a positive amount within the supported range.');
  return String(amount);
}
export function eligible(
  accounts: Account[],
  credit: boolean,
  original?: string,
) {
  return accounts.filter(
    a =>
      a.id === original ||
      (a.enabled && a.usage !== (credit ? 'DEBIT_ONLY' : 'CREDIT_ONLY')),
  );
}
export function query(
  path: string,
  values: Record<string, string | undefined>,
) {
  const pairs = Object.entries(values)
    .filter(([, v]) => v !== undefined)
    .map(([k, v]) => encodeURIComponent(k) + '=' + encodeURIComponent(v!));
  return path + (pairs.length ? '?' + pairs.join('&') : '');
}

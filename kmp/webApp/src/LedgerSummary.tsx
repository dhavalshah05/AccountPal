import { WebBalanceSide, WebLedgerSummary, type WebLedgerBalance } from "./kotlin"
import { formatAmount } from "./transactionFormat"

function Balance({ label, balance }: { label: string, balance: WebLedgerBalance }) {
  return (
    <div>
      <dt>{label}</dt>
      <dd>
        {formatAmount(balance.amount)}
        {balance.side === WebBalanceSide.DEBIT && <span className="debit"> Debit</span>}
        {balance.side === WebBalanceSide.CREDIT && <span className="credit"> Credit</span>}
      </dd>
    </div>
  )
}

export function LedgerSummary({ summary }: { summary: WebLedgerSummary }) {
  if (!(summary instanceof WebLedgerSummary.Report || summary instanceof WebLedgerSummary.Totals)) return null
  return (
    <dl className="ledger-summary" aria-label="Ledger summary">
      {summary instanceof WebLedgerSummary.Report && <Balance label="Opening balance" balance={summary.opening} />}
      <div><dt>Total debit</dt><dd>{formatAmount(summary.debit)}</dd></div>
      <div><dt>Total credit</dt><dd>{formatAmount(summary.credit)}</dd></div>
      {summary instanceof WebLedgerSummary.Report
        ? <Balance label="Closing balance" balance={summary.closing} />
        : <Balance label="Net balance" balance={summary.net} />}
    </dl>
  )
}

package dev.cwd.accountpal.home.ui

import com.vaadin.flow.component.html.Div
import com.vaadin.flow.component.html.H2
import com.vaadin.flow.component.html.Paragraph
import com.vaadin.flow.component.html.Span
import dev.cwd.accountpal.accounts.FinancialSummary
import dev.cwd.accountpal.accounts.LedgerDateRange
import dev.cwd.accountpal.transactions.ui.RupeeFormatter
import dev.cwd.accountpal.transactions.ui.transactionDateFormat
import java.math.BigInteger

internal class FinancialSummaryPanel(report: FinancialSummary, range: LedgerDateRange) : Div() {
	private val money = RupeeFormatter()

	init {
		addClassName("financial-summary")
		val dates = if (range.start != null && range.end != null) {
			"${transactionDateFormat.format(range.start)} – ${transactionDateFormat.format(range.end)}"
		} else "All dates"
		val closing = range.end?.let { "As of ${transactionDateFormat.format(it)}" } ?: "All dates"
		add(group("Activity", dates, listOf(
			"Income" to report.income, "Expenses" to report.expenses, "Savings" to report.savings,
		)))
		add(group("Financial position", closing, listOf(
			"Assets" to report.assets, "Liabilities" to report.liabilities, "Net worth" to report.netWorth,
		)))
		val expenses = group("Expenses by account", dates, report.breakdown.map { it.name to it.amount })
		if (report.breakdown.isEmpty()) expenses.add(Paragraph("No expense accounts yet."))
		add(expenses)
	}

	private fun group(title: String, caption: String, items: List<Pair<String, BigInteger>>): Div {
		val section = Div(H2(title), Paragraph(caption))
		section.addClassName("ledger-summary")
		for ((name, amount) in items) {
			val value = Span(money.format(amount))
			value.addClassName("summary-amount")
			section.add(Div(Span(name), value).apply { addClassName("summary-row") })
		}
		return section
	}
}

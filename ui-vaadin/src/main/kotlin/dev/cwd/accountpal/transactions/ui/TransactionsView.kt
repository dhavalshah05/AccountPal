package dev.cwd.accountpal.transactions.ui

import com.vaadin.flow.component.grid.ColumnTextAlign
import com.vaadin.flow.component.grid.Grid
import com.vaadin.flow.component.html.Div
import com.vaadin.flow.component.html.H1
import com.vaadin.flow.component.html.Header
import com.vaadin.flow.component.html.Main
import com.vaadin.flow.component.html.Paragraph
import com.vaadin.flow.component.html.Span
import com.vaadin.flow.router.PageTitle
import com.vaadin.flow.router.Route
import dev.cwd.accountpal.transactions.Transaction
import dev.cwd.accountpal.transactions.TransactionService
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.util.Locale

@Route("transactions")
@PageTitle("Transactions | AccountPal")
class TransactionsView(transactionService: TransactionService) : Div() {
	private val dateFormat = DateTimeFormatter.ofPattern("d MMM, uuuu", Locale.ENGLISH)
	private val currencyFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"))

	init {
		addClassName("transactions-page")
		val transactions = transactionService.listTransactions()
		add(createHeader(), createContent(transactions))
	}

	private fun createHeader(): Header {
		val mark = Span().apply {
			addClassName("brand-mark")
			element.setAttribute("aria-hidden", "true")
		}
		val brand = Div(mark, Span("AccountPal")).apply { addClassName("brand") }
		return Header(brand).apply { addClassName("app-header") }
	}

	private fun createContent(transactions: List<Transaction>): Main {
		val title = H1("Transactions")
		val summary = Paragraph("${transactions.size} sample transactions").apply { addClassName("transaction-count") }
		val heading = Div(title, summary).apply { addClassName("transactions-heading") }
		val scrollHint = Paragraph("Scroll horizontally to see all columns.").apply { addClassName("table-scroll-hint") }
		return Main(heading, scrollHint, createGrid(transactions)).apply { addClassName("transactions-content") }
	}

	private fun createGrid(transactions: List<Transaction>): Grid<Transaction> {
		return Grid(Transaction::class.java, false).apply {
			addClassName("transactions-grid")
			element.setAttribute("aria-label", "Transactions")
			setAllRowsVisible(true)
			setSelectionMode(Grid.SelectionMode.NONE)
			addColumn { dateFormat.format(it.date) }.setHeader("Date").setWidth("136px").setFlexGrow(0)
			addColumn { currencyFormat.format(it.creditAmount) }.setHeader("Credit")
				.setWidth("132px").setFlexGrow(0).setTextAlign(ColumnTextAlign.END)
			addColumn(Transaction::creditAccount).setHeader("Credit account").setWidth("154px").setFlexGrow(0)
			addColumn { currencyFormat.format(it.debitAmount) }.setHeader("Debit")
				.setWidth("132px").setFlexGrow(0).setTextAlign(ColumnTextAlign.END)
			addColumn(Transaction::debitAccount).setHeader("Debit account").setWidth("154px").setFlexGrow(0)
			addColumn(Transaction::description).setHeader("Description").setWidth("240px").setFlexGrow(1)
			setItems(transactions)
		}
	}
}

package dev.cwd.accountpal.transactions.ui

import com.vaadin.flow.component.button.Button
import com.vaadin.flow.component.button.ButtonVariant
import com.vaadin.flow.component.grid.ColumnTextAlign
import com.vaadin.flow.component.grid.Grid
import com.vaadin.flow.component.html.Div
import com.vaadin.flow.component.html.H1
import com.vaadin.flow.component.html.Header
import com.vaadin.flow.component.html.Main
import com.vaadin.flow.component.html.Paragraph
import com.vaadin.flow.component.html.Span
import com.vaadin.flow.component.icon.VaadinIcon
import com.vaadin.flow.router.PageTitle
import com.vaadin.flow.router.Route
import dev.cwd.accountpal.transactions.Transaction
import dev.cwd.accountpal.transactions.TransactionService
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.util.Locale

internal const val TRANSACTION_DATE_PATTERN = "d MMM, yyyy"

@Route("transactions")
@PageTitle("Transactions | AccountPal")
class TransactionsView(private val transactionService: TransactionService) : Div() {
	private val dateFormat = DateTimeFormatter.ofPattern(TRANSACTION_DATE_PATTERN, Locale.ENGLISH)
	private val currencyFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"))
	private val transactionCount = Paragraph().apply {
		addClassName("transaction-count")
		element.setAttribute("aria-live", "polite")
	}
	private val grid = createGrid()

	init {
		addClassName("transactions-page")
		add(createHeader(), createContent())
		refreshTransactions()
	}

	private fun createHeader(): Header {
		val mark = Span().apply {
			addClassName("brand-mark")
			element.setAttribute("aria-hidden", "true")
		}
		val brand = Div(mark, Span("AccountPal")).apply { addClassName("brand") }
		return Header(brand).apply { addClassName("app-header") }
	}

	private fun createContent(): Main {
		val title = Div(H1("Transactions"), transactionCount)
		val addTransaction = Button("Add transaction", VaadinIcon.PLUS.create()).apply {
			addThemeVariants(ButtonVariant.PRIMARY)
			addClassName("transaction-action")
			addClickListener { openAddTransaction() }
		}
		val heading = Div(title, addTransaction).apply { addClassName("transactions-heading") }
		val scrollHint = Paragraph("Scroll horizontally to see all columns.").apply { addClassName("table-scroll-hint") }
		return Main(heading, scrollHint, grid).apply { addClassName("transactions-content") }
	}

	private fun openAddTransaction() {
		val dialog = AddTransactionDialog(transactionService, ::refreshTransactions)
		dialog.addOpenedChangeListener { event ->
			if (!event.isOpened) remove(dialog)
		}
		add(dialog)
		dialog.open()
	}

	private fun refreshTransactions() {
		val transactions = transactionService.listTransactions()
		grid.setItems(transactions)
		transactionCount.text = "${transactions.size} transactions"
	}

	private fun formatAmount(amountInPaisa: Long): String {
		val amountInRupees = BigDecimal.valueOf(amountInPaisa, 2)
		return currencyFormat.format(amountInRupees)
	}

	private fun createGrid(): Grid<Transaction> {
		return Grid(Transaction::class.java, false).apply {
			addClassName("transactions-grid")
			element.setAttribute("aria-label", "Transactions")
			setAllRowsVisible(true)
			setSelectionMode(Grid.SelectionMode.NONE)
			addColumn { dateFormat.format(it.date) }.setHeader("Date").setWidth("136px").setFlexGrow(0)
			addColumn { formatAmount(it.creditAmountInPaisa) }.setHeader("Credit")
				.setWidth("132px").setFlexGrow(0).setTextAlign(ColumnTextAlign.END)
			addColumn(Transaction::creditAccount).setHeader("Credit account").setWidth("154px").setFlexGrow(0)
			addColumn { formatAmount(it.debitAmountInPaisa) }.setHeader("Debit")
				.setWidth("132px").setFlexGrow(0).setTextAlign(ColumnTextAlign.END)
			addColumn(Transaction::debitAccount).setHeader("Debit account").setWidth("154px").setFlexGrow(0)
			addColumn(Transaction::description).setHeader("Description").setWidth("240px").setFlexGrow(1)
		}
	}
}

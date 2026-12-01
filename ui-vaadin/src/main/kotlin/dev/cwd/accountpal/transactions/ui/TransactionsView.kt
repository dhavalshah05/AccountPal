package dev.cwd.accountpal.transactions.ui

import com.vaadin.flow.component.button.Button
import com.vaadin.flow.component.button.ButtonVariant
import com.vaadin.flow.component.grid.ColumnTextAlign
import com.vaadin.flow.component.grid.Grid
import com.vaadin.flow.component.html.Div
import com.vaadin.flow.component.html.H1
import com.vaadin.flow.component.html.Main
import com.vaadin.flow.component.html.Paragraph
import com.vaadin.flow.component.icon.VaadinIcon
import com.vaadin.flow.router.PageTitle
import com.vaadin.flow.router.Route
import dev.cwd.accountpal.accounts.AccountService
import dev.cwd.accountpal.layout.ui.AccountPalLayout
import dev.cwd.accountpal.transactions.Transaction
import dev.cwd.accountpal.transactions.TransactionService
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.util.Locale

internal const val TRANSACTION_DATE_PATTERN = "d MMM, yyyy"

@Route(value = "transactions", layout = AccountPalLayout::class)
@PageTitle("Transactions | AccountPal")
class TransactionsView(
	private val transactionService: TransactionService,
	private val accountService: AccountService,
) : Div() {
	private val dateFormat = DateTimeFormatter.ofPattern(TRANSACTION_DATE_PATTERN, Locale.ENGLISH)
	private val currencyFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"))
	private val transactionCount = Paragraph().apply {
		addClassName("transaction-count")
		element.setAttribute("aria-live", "polite")
	}
	private val grid = createGrid()

	init {
		add(createContent())
		refreshTransactions()
	}

	private fun createContent(): Main {
		val title = Div(H1("Transactions"), transactionCount)
		val addTransaction = Button("Add transaction", VaadinIcon.PLUS.create()).apply {
			addThemeVariants(ButtonVariant.PRIMARY)
			addClassName("primary-action")
			addClickListener { openAddTransaction() }
		}
		val heading = Div(title, addTransaction).apply { addClassName("page-heading") }
		val scrollHint = Paragraph("Scroll horizontally to see all columns.").apply { addClassName("table-scroll-hint") }
		return Main(heading, scrollHint, grid).apply { addClassName("page-content") }
	}

	private fun openAddTransaction() {
		val dialog = AddTransactionDialog(transactionService, accountService.listAccounts(), ::refreshTransactions)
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
			addClassName("page-grid")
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

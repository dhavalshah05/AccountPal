package dev.cwd.accountpal.imports

import com.vaadin.flow.component.button.Button
import com.vaadin.flow.component.button.ButtonVariant
import com.vaadin.flow.component.combobox.ComboBox
import com.vaadin.flow.component.confirmdialog.ConfirmDialog
import com.vaadin.flow.component.html.*
import com.vaadin.flow.component.notification.Notification
import com.vaadin.flow.router.BeforeEnterEvent
import com.vaadin.flow.router.BeforeEnterObserver
import com.vaadin.flow.router.PageTitle
import com.vaadin.flow.router.Route
import dev.cwd.accountpal.accounts.Account
import dev.cwd.accountpal.accounts.AccountService
import dev.cwd.accountpal.layout.ui.AccountPalLayout
import dev.cwd.accountpal.transactions.TransactionService
import dev.cwd.accountpal.transactions.ui.RupeeFormatter
import dev.cwd.accountpal.transactions.ui.TransactionDialog
import dev.cwd.accountpal.transactions.ui.transactionDateFormat
import jakarta.annotation.security.PermitAll

@PermitAll
@Route(value = "inbox", layout = AccountPalLayout::class)
@PageTitle("Inbox | AccountPal")
class InboxView(
	private val inbox: Inbox,
	private val accounts: AccountService,
	private val transactions: TransactionService,
) : Main(), BeforeEnterObserver {
	private val format = RupeeFormatter()

	init {
		addClassNames("page-content", "sms-inbox")
	}

	override fun beforeEnter(event: BeforeEnterEvent) = refresh()

	private fun refresh() {
		val contents = inbox.list()
		val choices = accounts.listAccounts()
		removeAll()
		add(Div(H1("Expense inbox"), Button("Refresh") { refresh() }).apply { addClassName("page-heading") })
		add(Paragraph("Review AI suggestions before approving. Only approved expenses enter your ledger."))
		if (contents.drafts.isEmpty()) add(Paragraph("All caught up. Share a bank SMS to AccountPal on Android."))
		contents.drafts.forEach { add(draftCard(it, choices)) }
		add(H2("Saved mappings"))
		if (contents.mappings.isEmpty()) add(Paragraph("Approve an expense with “Remember” selected to save your choices."))
		contents.mappings.forEach { add(mappingCard(it, choices)) }
	}

	private fun emphasis(text: String) = Span(text).apply { style.set("font-weight", "650") }

	private fun draftCard(draft: Draft, choices: List<Account>): Div {
		val details = Div(emphasis(draft.merchant ?: "Bank alert"),
			Span(listOfNotNull(draft.date.format(transactionDateFormat), draft.source).joinToString(" · ")))
		val card = Div(details).apply { addClassName("sms-card") }
		if (!draft.readyForReview) {
			details.add(Span(if (draft.retrying) "Waiting for AI · retries automatically" else "Queued for extraction"))
			if (draft.retrying) card.add(Button("Retry") { change { inbox.retry(draft.id) } })
		} else {
			if (draft.duplicate) details.add(Span("Possible duplicate").apply { addClassName("form-error") })
			card.add(emphasis(draft.amountInPaisa?.let { format.format(it) } ?: "Enter amount"), Button("Review") {
				TransactionDialog(transactions, choices, null, ::refresh, draft) { inbox.approve(draft.id, it) }.open()
			}.apply { addThemeVariants(ButtonVariant.PRIMARY) })
		}
		card.add(Button("Ignore") { confirm("Ignore this alert?") { inbox.ignore(draft.id) } })
		return card
	}

	private fun mappingCard(mapping: Mapping, choices: List<Account>): Div {
		val source = mapping.kind == "SOURCE"
		val allowed = choices.filter { if (source) it.canCredit else it.canDebit }
		val picker = ComboBox<Account>().apply {
			setAriaLabel("Account for " + mapping.label)
			setItemLabelGenerator(Account::name)
			setItems(allowed)
			placeholder = "Choose account"
			value = allowed.find { it.id == mapping.accountId }
			addValueChangeListener { event ->
				if (event.isFromClient && event.value != null) change { inbox.changeMapping(mapping.id, event.value.id) }
			}
		}
		val label = Div(emphasis(mapping.label), Span(if (source) "Credit account" else "Debit account"))
		return Div(label, picker, Button("Forget") {
			confirm("Forget this mapping?") { inbox.changeMapping(mapping.id, null) }
		}).apply { addClassName("sms-card") }
	}

	private fun confirm(question: String, action: () -> Unit) {
		ConfirmDialog().apply {
			setHeader(question)
			setCancelable(true)
			setConfirmText("Confirm")
			addConfirmListener { change(action) }
		}.open()
	}

	private fun change(action: () -> Unit) {
		try {
			action()
		} catch (error: IllegalArgumentException) {
			Notification.show(error.message ?: "Check the account.")
		}
		refresh()
	}
}

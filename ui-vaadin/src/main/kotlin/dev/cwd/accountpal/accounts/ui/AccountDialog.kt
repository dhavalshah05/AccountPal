package dev.cwd.accountpal.accounts.ui

import com.vaadin.flow.component.button.Button
import com.vaadin.flow.component.button.ButtonVariant
import com.vaadin.flow.component.checkbox.Checkbox
import com.vaadin.flow.component.confirmdialog.ConfirmDialog
import com.vaadin.flow.component.dialog.Dialog
import com.vaadin.flow.component.formlayout.FormLayout
import com.vaadin.flow.component.html.Paragraph
import com.vaadin.flow.component.notification.Notification
import com.vaadin.flow.component.notification.NotificationVariant
import com.vaadin.flow.component.select.Select
import com.vaadin.flow.component.textfield.TextField
import dev.cwd.accountpal.accounts.Account
import dev.cwd.accountpal.accounts.AccountConflict
import dev.cwd.accountpal.accounts.AccountService
import dev.cwd.accountpal.accounts.AccountType
import dev.cwd.accountpal.accounts.AccountUsage

internal class AccountDialog(
	private val accountService: AccountService,
	private val account: Account?,
	private val onSaved: () -> Unit,
) : Dialog() {
	private val name = TextField("Account name").apply {
		value = account?.name.orEmpty()
		isReadOnly = account != null
		isRequired = account == null
		isAutofocus = account == null
	}
	private val type = accountTypeSelect().apply { value = account?.accountType }
	private val usage = Select<AccountUsage>().apply {
		label = "Allowed for"
		setItems(AccountUsage.entries)
		setItemLabelGenerator(AccountUsage::label)
		value = account?.usage ?: AccountUsage.CREDIT_AND_DEBIT
	}
	private val enabled = Checkbox("Enabled", account?.enabled ?: true)
	private val error = Paragraph().apply {
		addClassName("form-error")
		element.setAttribute("role", "alert")
		isVisible = false
	}

	init {
		headerTitle = if (account == null) "Add account" else "Edit account"
		width = "min(26rem, calc(100vw - 2rem))"
		isCloseOnOutsideClick = false
		val form = FormLayout(name, type, usage, enabled).apply {
			setResponsiveSteps(FormLayout.ResponsiveStep("0", 1))
		}
		add(form, error)
		val save = Button("Save account") { reviewType() }.apply {
			addThemeVariants(ButtonVariant.PRIMARY)
			addClassName("primary-action")
		}
		footer.add(Button("Cancel") { close() }, save)
	}

	private fun reviewType() {
		val previous = account?.accountType
		val selected = type.value
		if (previous == null || selected == null || previous == selected) {
			saveAccount()
			return
		}
		ConfirmDialog().apply {
			setHeader("Change ${account.name} from ${previous.label()} to ${selected.label()}?")
			setText("This will recalculate past reports. Your transactions will stay unchanged.")
			setCancelable(true)
			setConfirmText("Confirm change")
			addConfirmListener { saveAccount() }
		}.open()
	}

	private fun saveAccount() {
		if (!isOpened) return
		try {
			val selectedType = requireNotNull(type.value) { "Choose an account type." }
			val selectedUsage = requireNotNull(usage.value) { "Choose how this account can be used." }
			if (account == null) {
				accountService.addAccount(name.value, enabled.value, selectedUsage, selectedType)
			} else {
				accountService.updateAccount(account.id, enabled.value, selectedUsage, selectedType, account.accountType)
			}
		} catch (exception: IllegalArgumentException) {
			if (exception is AccountConflict) onSaved()
			error.text = exception.message
			error.isVisible = true
			return
		}

		close()
		onSaved()
		Notification.show("Account saved", 3000, Notification.Position.BOTTOM_END)
			.addThemeVariants(NotificationVariant.SUCCESS)
	}
}

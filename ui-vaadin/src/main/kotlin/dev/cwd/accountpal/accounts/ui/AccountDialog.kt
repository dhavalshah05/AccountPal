package dev.cwd.accountpal.accounts.ui

import com.vaadin.flow.component.button.Button
import com.vaadin.flow.component.button.ButtonVariant
import com.vaadin.flow.component.checkbox.Checkbox
import com.vaadin.flow.component.dialog.Dialog
import com.vaadin.flow.component.formlayout.FormLayout
import com.vaadin.flow.component.html.Paragraph
import com.vaadin.flow.component.notification.Notification
import com.vaadin.flow.component.notification.NotificationVariant
import com.vaadin.flow.component.select.Select
import com.vaadin.flow.component.textfield.TextField
import dev.cwd.accountpal.accounts.Account
import dev.cwd.accountpal.accounts.AccountService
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
		val form = FormLayout(name, usage, enabled).apply {
			setResponsiveSteps(FormLayout.ResponsiveStep("0", 1))
		}
		add(form, error)
		val save = Button("Save account") { saveAccount() }.apply {
			addThemeVariants(ButtonVariant.PRIMARY)
			addClassName("primary-action")
		}
		footer.add(Button("Cancel") { close() }, save)
	}

	private fun saveAccount() {
		if (!isOpened) return
		try {
			val selectedUsage = requireNotNull(usage.value) { "Choose how this account can be used." }
			if (account == null) {
				accountService.addAccount(name.value, enabled.value, selectedUsage)
			} else {
				accountService.updateAccount(account.name, enabled.value, selectedUsage)
			}
		} catch (exception: IllegalArgumentException) {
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

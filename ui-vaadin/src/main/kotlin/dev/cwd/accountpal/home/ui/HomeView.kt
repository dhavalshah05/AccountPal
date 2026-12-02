package dev.cwd.accountpal.home.ui

import com.vaadin.flow.component.html.Div
import com.vaadin.flow.router.BeforeEnterEvent
import com.vaadin.flow.router.BeforeEnterObserver
import com.vaadin.flow.router.Route
import dev.cwd.accountpal.transactions.ui.TransactionsView
import jakarta.annotation.security.PermitAll

@PermitAll
@Route("")
class HomeView : Div(), BeforeEnterObserver {
	override fun beforeEnter(event: BeforeEnterEvent) {
		event.forwardTo(TransactionsView::class.java)
	}
}

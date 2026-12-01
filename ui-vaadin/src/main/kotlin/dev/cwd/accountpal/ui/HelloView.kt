package dev.cwd.accountpal.ui

import com.vaadin.flow.component.html.H1
import com.vaadin.flow.component.orderedlayout.VerticalLayout
import com.vaadin.flow.router.PageTitle
import com.vaadin.flow.router.Route
import dev.cwd.accountpal.greeting.GreetingService

@Route("")
@PageTitle("AccountPal")
class HelloView(greetingService: GreetingService) : VerticalLayout() {
	init {
		add(H1(greetingService.greet()))
	}
}

package dev.cwd.accountpal

import com.vaadin.flow.component.page.AppShellConfigurator
import com.vaadin.flow.component.dependency.StyleSheet
import com.vaadin.flow.theme.aura.Aura
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

@StyleSheet(Aura.STYLESHEET)
@StyleSheet("styles.css")
@SpringBootApplication
class AccountpalApplication : AppShellConfigurator

fun main(args: Array<String>) {
	runApplication<AccountpalApplication>(*args)
}

package dev.cwd.accountpal.mobile

import org.apache.catalina.connector.Connector
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory
import org.springframework.boot.web.server.WebServerFactoryCustomizer
import org.springframework.stereotype.Component

// Use the registered localhost OAuth callback alongside the trial APK's pinned HTTPS port.
@Component
@ConditionalOnProperty(name = ["accountpal.trial.web"], havingValue = "true")
class TrialWebConnector : WebServerFactoryCustomizer<TomcatServletWebServerFactory> {
	override fun customize(factory: TomcatServletWebServerFactory) {
		val web = Connector().apply {
			port = 8080
			setProperty("address", "127.0.0.1")
		}
		factory.addAdditionalConnectors(web)
	}
}

package dev.cwd.accountpal.security

import com.vaadin.flow.spring.security.AuthenticationContext
import com.vaadin.flow.spring.security.VaadinSecurityConfigurer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.oauth2.core.oidc.user.OidcUser
import org.springframework.security.web.SecurityFilterChain

@Configuration
class SecurityConfiguration {
	@Bean
	fun currentLedgerUser(authentication: AuthenticationContext): CurrentLedgerUser {
		return CurrentLedgerUser {
			val user = authentication.getAuthenticatedUser(OidcUser::class.java).orElseThrow()
			checkNotNull(user.subject) { "The Google login is missing a user ID." }
		}
	}

	@Bean
	fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
		http.authorizeHttpRequests { requests ->
			requests.requestMatchers("/styles.css", "/images/google-sign-in.png").permitAll()
		}
		http.with(VaadinSecurityConfigurer.vaadin()) { security ->
			security.oauth2LoginPage("/login", "/login")
		}
		return http.build()
	}
}

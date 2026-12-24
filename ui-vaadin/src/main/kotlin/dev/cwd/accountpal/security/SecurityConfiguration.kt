package dev.cwd.accountpal.security

import org.springframework.security.core.context.SecurityContextHolder
import com.vaadin.flow.spring.security.VaadinSecurityConfigurer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.oauth2.core.user.OAuth2User
import org.springframework.security.web.SecurityFilterChain

@Configuration
class SecurityConfiguration {
	@Bean
	fun currentLedgerUser(): CurrentLedgerUser {
		return CurrentLedgerUser {
			val user = SecurityContextHolder.getContext().authentication?.principal as OAuth2User
			checkNotNull(user.getAttribute<String>("sub")) { "The Google login is missing a user ID." }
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

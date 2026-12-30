package dev.cwd.accountpal.security

import jakarta.servlet.DispatcherType
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.core.context.SecurityContextHolder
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
		val publicFiles = arrayOf("/", "/login", "/index.html", "/assets/**",
			"/logo.svg", "/wallet.svg", "/google-sign-in.png")
		http.authorizeHttpRequests {
			it.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
			it.requestMatchers(HttpMethod.GET, *publicFiles).permitAll()
			it.requestMatchers(HttpMethod.HEAD, *publicFiles).permitAll()
			it.anyRequest().authenticated()
		}
		http.oauth2Login {
			it.loginPage("/login")
			it.defaultSuccessUrl("/", true)
			it.failureUrl("/login?error")
		}
		return http.build()
	}
}

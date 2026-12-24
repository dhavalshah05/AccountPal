package dev.cwd.accountpal.mobile

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.Order
import org.springframework.http.HttpStatus
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.core.OAuth2Error
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult
import org.springframework.security.oauth2.jwt.JwtTimestampValidator
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.HttpStatusEntryPoint
import org.springframework.security.web.context.HttpSessionSecurityContextRepository

@Configuration
class MobileSecurity {
	@Bean
	fun mobileSessions() = HttpSessionSecurityContextRepository()

	@Bean
	@Order(1)
	fun mobileFilterChain(http: HttpSecurity, mobileSessions: HttpSessionSecurityContextRepository): SecurityFilterChain {
		http.securityMatcher("/api/mobile/**")
		http.securityContext { it.securityContextRepository(mobileSessions) }
		http.requestCache { it.disable() }
		http.exceptionHandling {
			it.authenticationEntryPoint(HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
			it.accessDeniedHandler { _, response, _ -> response.status = HttpStatus.FORBIDDEN.value() }
		}
		http.authorizeHttpRequests {
			it.requestMatchers("/api/mobile/csrf", "/api/mobile/login", "/api/mobile/refresh").permitAll()
			it.anyRequest().authenticated()
		}
		return http.build()
	}

	@Bean
	fun googleMobileTokens(clients: ClientRegistrationRepository): NimbusJwtDecoder {
		val google = requireNotNull(clients.findByRegistrationId("google"))
		val decoder = NimbusJwtDecoder.withJwkSetUri(requireNotNull(google.providerDetails.jwkSetUri)).build()
		decoder.setJwtValidator(DelegatingOAuth2TokenValidator<Jwt>(
			JwtTimestampValidator(),
			{ jwt ->
				val validIssuer = jwt.claims["iss"].toString() in setOf("https://accounts.google.com", "accounts.google.com")
				if (validIssuer && jwt.audience.orEmpty().contains(google.clientId) &&
					!jwt.subject.isNullOrBlank() && jwt.expiresAt != null && jwt.issuedAt != null) {
					OAuth2TokenValidatorResult.success()
				} else {
					OAuth2TokenValidatorResult.failure(OAuth2Error("invalid_token"))
				}
			},
		))
		return decoder
	}
}

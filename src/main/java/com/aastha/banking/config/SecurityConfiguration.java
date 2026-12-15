package com.aastha.banking.config;

import java.nio.charset.StandardCharsets;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;

/**
 * HTTP Basic protection for the ledger API.
 *
 * <p>By default every {@code /api/v1/**} endpoint except health and auth status requires the
 * operator credentials ({@code APP_USER} / {@code APP_PASSWORD}, both defaulting to
 * {@code admin}). Setting {@code APP_PASSWORD} to an empty value opens the API for local
 * development and tests. The console itself is always served; it signs in through
 * {@code Authorization: Basic ...} headers.
 *
 * <p>Unauthenticated calls get an RFC 9457 JSON body <em>without</em> a
 * {@code WWW-Authenticate} challenge, so browsers show the console's own sign-in screen
 * instead of a native credential dialog.
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {

	private static final String UNAUTHENTICATED_BODY = """
			{"type":"about:blank","title":"Unauthorized","status":401,\
			"detail":"Sign in with the operator credentials.","code":"UNAUTHENTICATED"}""";

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http,
			@Value("${app.security.password:}") String password) throws Exception {
		http.csrf(AbstractHttpConfigurer::disable)
			.formLogin(AbstractHttpConfigurer::disable)
			.logout(AbstractHttpConfigurer::disable)
			.requestCache(AbstractHttpConfigurer::disable)
			.sessionManagement((session) -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

		if (password.isBlank()) {
			http.httpBasic(AbstractHttpConfigurer::disable)
				.authorizeHttpRequests((auth) -> auth.anyRequest().permitAll());
		} else {
			http.authorizeHttpRequests((auth) -> auth
					.requestMatchers("/api/v1/health", "/api/v1/auth/status").permitAll()
					.requestMatchers("/api/v1/**").hasRole("OPERATOR")
					.anyRequest().permitAll())
				.httpBasic((basic) -> basic.authenticationEntryPoint(problemEntryPoint()))
				.exceptionHandling((exceptions) -> exceptions.authenticationEntryPoint(problemEntryPoint()));
		}
		return http.build();
	}

	private static AuthenticationEntryPoint problemEntryPoint() {
		return (request, response, authException) -> {
			response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
			response.setContentType("application/problem+json");
			response.setCharacterEncoding(StandardCharsets.UTF_8.name());
			response.getWriter().write(UNAUTHENTICATED_BODY);
		};
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return PasswordEncoderFactories.createDelegatingPasswordEncoder();
	}

	@Bean
	UserDetailsService userDetailsService(@Value("${app.security.user:admin}") String user,
			@Value("${app.security.password:}") String password, PasswordEncoder encoder) {
		if (password.isBlank()) {
			// Open mode: an empty user store keeps Spring Boot from logging a generated password.
			return new InMemoryUserDetailsManager();
		}
		UserDetails operator = User.withUsername(user)
			.password(encoder.encode(password))
			.roles("OPERATOR")
			.build();
		return new InMemoryUserDetailsManager(operator);
	}

}

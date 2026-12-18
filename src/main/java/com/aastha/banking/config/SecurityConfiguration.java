package com.aastha.banking.config;

import java.nio.charset.StandardCharsets;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;

import com.aastha.banking.auth.SessionAuthFilter;
import com.aastha.banking.auth.SessionService;

/**
 * Cookie-session security for the ledger console and API.
 *
 * <p>The API is stateless: each request is authenticated from the {@code AASHA_SESSION}
 * cookie by {@link SessionAuthFilter}, backed by the {@code users} / {@code user_sessions}
 * tables. The console HTML/assets, health check and login endpoints are public; everything
 * under {@code /api/v1/**} requires a signed-in operator. {@code /api/v1/users/**} is
 * ADMIN-only, audit logs are readable by ADMIN and AUDITOR, GET endpoints are open to all
 * three roles, and state-changing business endpoints require ADMIN or TELLER.
 *
 * <p>Unauthenticated calls get an RFC 9457 JSON body <em>without</em> a
 * {@code WWW-Authenticate} challenge, so browsers show the console's own sign-in screen
 * instead of a native credential dialog.
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {

	private static final String UNAUTHENTICATED_BODY = """
			{"type":"about:blank","title":"Unauthorized","status":401,\
			"detail":"Sign in to continue.","code":"UNAUTHENTICATED"}""";

	private static final String FORBIDDEN_BODY = """
			{"type":"about:blank","title":"Forbidden","status":403,\
			"detail":"Your role does not allow this action.","code":"FORBIDDEN"}""";

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, SessionService sessions) throws Exception {
		SessionAuthFilter sessionFilter = new SessionAuthFilter(sessions);
		http.csrf(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.formLogin(AbstractHttpConfigurer::disable)
			.logout(AbstractHttpConfigurer::disable)
			.requestCache(AbstractHttpConfigurer::disable)
			.sessionManagement((session) -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests((auth) -> auth
				.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
				.requestMatchers("/", "/index.html", "/assets/**", "/favicon.ico").permitAll()
				.requestMatchers("/api/v1/health", "/api/v1/auth/status", "/api/v1/auth/login",
						"/api/v1/auth/logout")
					.permitAll()
				.requestMatchers("/api/v1/auth/verify", "/api/v1/auth/change-password").authenticated()
				.requestMatchers("/api/v1/users/**").hasRole("ADMIN")
				.requestMatchers(HttpMethod.GET, "/api/v1/audit-logs/**").hasAnyRole("ADMIN", "AUDITOR")
				.requestMatchers(HttpMethod.GET, "/api/v1/**").hasAnyRole("ADMIN", "TELLER", "AUDITOR")
				.requestMatchers("/api/v1/**").hasAnyRole("ADMIN", "TELLER")
				.anyRequest().permitAll())
			.exceptionHandling((exceptions) -> exceptions
				.authenticationEntryPoint(problemEntryPoint())
				.accessDeniedHandler(problemAccessDeniedHandler()))
			.addFilterBefore(sessionFilter, AnonymousAuthenticationFilter.class);
		return http.build();
	}

	private static AuthenticationEntryPoint problemEntryPoint() {
		return (request, response, authException) -> writeProblem(response, HttpServletResponse.SC_UNAUTHORIZED,
				UNAUTHENTICATED_BODY);
	}

	private static AccessDeniedHandler problemAccessDeniedHandler() {
		return (request, response, accessDeniedException) -> writeProblem(response,
				HttpServletResponse.SC_FORBIDDEN, FORBIDDEN_BODY);
	}

	private static void writeProblem(HttpServletResponse response, int status, String body) throws java.io.IOException {
		response.setStatus(status);
		response.setContentType("application/problem+json");
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		response.getWriter().write(body);
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

}

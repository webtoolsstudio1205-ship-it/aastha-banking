package com.aastha.banking.config;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

import javax.sql.DataSource;

import com.zaxxer.hikari.HikariDataSource;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

/**
 * External PostgreSQL for the {@code postgres} profile (docker compose, Render + Neon, ...).
 *
 * <p>Reads {@code DB_URL} (or {@code DATABASE_URL}) and accepts both a plain JDBC URL and
 * the {@code postgresql://user:password@host/db?sslmode=require} URI printed by hosted
 * providers. Credentials embedded in the URI are used when {@code DB_USER} /
 * {@code DB_PASSWORD} are not set, and TLS is enabled for non-local hosts.
 */
@Configuration(proxyBeanMethods = false)
@Profile("postgres")
public class ExternalPostgresConfiguration {

	private static final String LOCAL_DEFAULT = "jdbc:postgresql://localhost:5432/banking";

	@Bean
	DataSource dataSource(Environment environment) {
		String rawUrl = firstNonBlank(environment.getProperty("DB_URL"), environment.getProperty("DATABASE_URL"),
				environment.getProperty("spring.datasource.url"), LOCAL_DEFAULT);
		DatabaseUrl url = DatabaseUrl.parse(rawUrl);

		String username = firstNonBlank(environment.getProperty("DB_USER"), url.username(),
				environment.getProperty("spring.datasource.username"));
		String password = firstNonBlank(environment.getProperty("DB_PASSWORD"), url.password(),
				environment.getProperty("spring.datasource.password"));

		HikariDataSource dataSource = new HikariDataSource();
		dataSource.setPoolName("banking-db");
		dataSource.setJdbcUrl(url.jdbcUrl());
		if (username != null) {
			dataSource.setUsername(username);
		}
		if (password != null) {
			dataSource.setPassword(password);
		}
		// Free hosted Postgres plans allow few connections; the console needs very few.
		dataSource.setMaximumPoolSize(5);
		return dataSource;
	}

	private static String firstNonBlank(String... values) {
		for (String value : values) {
			if (value != null && !value.isBlank()) {
				return value.trim();
			}
		}
		return null;
	}

	/** A normalized JDBC URL plus any credentials that were embedded in the original URL. */
	record DatabaseUrl(String jdbcUrl, String username, String password) {

		static DatabaseUrl parse(String raw) {
			String value = raw == null ? "" : raw.trim();
			boolean jdbc = value.startsWith("jdbc:");
			String schemeStripped = jdbc ? value.substring("jdbc:".length()) : value;
			if (!schemeStripped.startsWith("postgresql://") && !schemeStripped.startsWith("postgres://")) {
				// Already a JDBC URL in an unusual form (e.g. jdbc:postgresql:banking) — trust it.
				return new DatabaseUrl(value, null, null);
			}

			URI uri = URI.create(schemeStripped);
			String host = uri.getHost();
			if (host == null || host.isBlank()) {
				throw new IllegalArgumentException("Database URL has no host: " + redact(value));
			}

			String username = null;
			String password = null;
			String userInfo = uri.getRawUserInfo();
			if (userInfo != null && !userInfo.isEmpty()) {
				int separator = userInfo.indexOf(':');
				username = decode(separator < 0 ? userInfo : userInfo.substring(0, separator));
				password = separator < 0 ? null : decode(userInfo.substring(separator + 1));
			}

			StringBuilder jdbcUrl = new StringBuilder("jdbc:postgresql://").append(host);
			if (uri.getPort() != -1) {
				jdbcUrl.append(':').append(uri.getPort());
			}
			String path = uri.getRawPath();
			if (path != null && !path.isEmpty()) {
				jdbcUrl.append(path);
			}
			String query = uri.getRawQuery();
			if (!isLocal(host) && (query == null || !query.toLowerCase().contains("sslmode="))) {
				query = (query == null || query.isEmpty()) ? "sslmode=require" : query + "&sslmode=require";
			}
			if (query != null && !query.isEmpty()) {
				jdbcUrl.append('?').append(query);
			}
			return new DatabaseUrl(jdbcUrl.toString(), username, password);
		}

		private static boolean isLocal(String host) {
			return host.equalsIgnoreCase("localhost") || host.equals("127.0.0.1") || host.equals("::1")
					|| host.equals("[::1]");
		}

		private static String decode(String value) {
			// URLDecoder turns '+' into a space, which is wrong for URI userinfo.
			return URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8);
		}

		private static String redact(String value) {
			int at = value.indexOf('@');
			int scheme = value.indexOf("://");
			return (at > 0 && scheme > 0) ? value.substring(0, scheme + 3) + "***" + value.substring(at) : value;
		}
	}

}

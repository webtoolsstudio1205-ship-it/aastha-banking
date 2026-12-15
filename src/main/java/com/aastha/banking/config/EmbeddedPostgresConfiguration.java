package com.aastha.banking.config;

import java.io.IOException;

import javax.sql.DataSource;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

/**
 * Local development database.
 *
 * <p>When no {@code spring.datasource.url} is configured (the default), a real
 * PostgreSQL server is started inside the JVM on a free port. Flyway, JPA and
 * every SQL statement therefore run against PostgreSQL exactly like production.
 *
 * <p>Set {@code SPRING_PROFILES_ACTIVE=postgres} to use an external server instead.
 * Data lives in a temporary directory and is discarded when the app stops.
 */
@Configuration(proxyBeanMethods = false)
@Profile("!postgres")
@ConditionalOnProperty(name = "spring.datasource.url", matchIfMissing = true)
public class EmbeddedPostgresConfiguration {

	@Bean(destroyMethod = "close")
	@ConditionalOnMissingBean
	EmbeddedPostgres embeddedPostgres() throws IOException {
		return EmbeddedPostgres.builder().setPort(0).start();
	}

	@Bean
	@ConditionalOnMissingBean
	DataSource dataSource(EmbeddedPostgres embeddedPostgres) {
		return embeddedPostgres.getPostgresDatabase();
	}

}

package com.aastha.banking.config;

import com.aastha.banking.config.ExternalPostgresConfiguration.DatabaseUrl;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class ExternalPostgresConfigurationTests {

	@Test
	void plainJdbcUrlToLocalhostIsKeptAsIs() {
		DatabaseUrl url = DatabaseUrl.parse("jdbc:postgresql://localhost:5432/banking");

		assertThat(url.jdbcUrl()).isEqualTo("jdbc:postgresql://localhost:5432/banking");
		assertThat(url.username()).isNull();
		assertThat(url.password()).isNull();
	}

	@Test
	void neonUriIsConvertedToJdbcWithTlsAndCredentials() {
		DatabaseUrl url = DatabaseUrl.parse(
				"postgresql://neondb_owner:npg%2Bsecret@ep-cool-bird.ap-southeast-1.aws.neon.tech/neondb?sslmode=require");

		assertThat(url.jdbcUrl()).isEqualTo(
				"jdbc:postgresql://ep-cool-bird.ap-southeast-1.aws.neon.tech/neondb?sslmode=require");
		assertThat(url.username()).isEqualTo("neondb_owner");
		assertThat(url.password()).isEqualTo("npg+secret");
	}

	@Test
	void shortPostgresSchemeIsSupported() {
		DatabaseUrl url = DatabaseUrl.parse("postgres://user:pass@db.example.com:6543/banking");

		assertThat(url.jdbcUrl()).isEqualTo("jdbc:postgresql://db.example.com:6543/banking?sslmode=require");
		assertThat(url.username()).isEqualTo("user");
		assertThat(url.password()).isEqualTo("pass");
	}

	@Test
	void remoteJdbcUrlWithoutSslModeGetsRequire() {
		DatabaseUrl url = DatabaseUrl.parse("jdbc:postgresql://db.internal/banking?connectTimeout=10");

		assertThat(url.jdbcUrl())
			.isEqualTo("jdbc:postgresql://db.internal/banking?connectTimeout=10&sslmode=require");
	}

	@Test
	void explicitSslModeIsPreserved() {
		DatabaseUrl url = DatabaseUrl.parse("postgresql://u:p@host.example.com/db?sslmode=verify-full");

		assertThat(url.jdbcUrl()).isEqualTo("jdbc:postgresql://host.example.com/db?sslmode=verify-full");
	}

	@Test
	void passwordWithPlusAndColonIsDecodedWithoutTurningPlusIntoSpace() {
		DatabaseUrl url = DatabaseUrl.parse("postgresql://user:p%40ss%3Aword+with+plus@host.example.com/db");

		assertThat(url.username()).isEqualTo("user");
		assertThat(url.password()).isEqualTo("p@ss:word+with+plus");
	}

	@Test
	void urlWithoutHostIsRejectedWithoutLeakingThePassword() {
		assertThatIllegalArgumentException().isThrownBy(() -> DatabaseUrl.parse("postgresql://user:topsecret@/db"))
			.withMessageNotContaining("topsecret");
	}

}

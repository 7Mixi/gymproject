package com.example.GymProject.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PasswordConfigurationTest {

	@Test
	void hashesAtTheConfiguredCostAndRejectsOverlongLoginInputs() {
		var encoder = new PasswordConfiguration().passwordEncoder();
		String password = "x".repeat(72 / 2);
		String hash = encoder.encode(password);

		assertThat(hash).startsWith("$2a$12$");
		assertThat(encoder.matches(password, hash)).isTrue();
		assertThat(encoder.matches("incorrect-password", hash)).isFalse();
		assertThat(encoder.matches("x".repeat(73), hash)).isFalse();
	}
}

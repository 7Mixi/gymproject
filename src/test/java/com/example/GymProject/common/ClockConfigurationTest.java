package com.example.GymProject.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class ClockConfigurationTest {

	@Test
	void usesUtcForWorkoutDateValidation() {
		var clock = new ClockConfiguration().clock();
		Instant before = Instant.now().minus(Duration.ofSeconds(1));

		assertThat(clock.getZone()).isEqualTo(ZoneOffset.UTC);
		assertThat(clock.instant()).isAfter(before);
	}
}

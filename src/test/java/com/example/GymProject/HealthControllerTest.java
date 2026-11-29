package com.example.GymProject;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class HealthControllerTest {

	@Test
	void reportsApplicationStatus() {
		assertThat(new HealthController().health()).containsOnlyKeys("status").containsEntry("status", "UP");
	}
}

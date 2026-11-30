package com.example.GymProject.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;

class ApiExceptionHandlerTest {

	@Test
	void preservesTheApiStatusAndFieldErrors() {
		var exception = new ApiException(400, "invalid_request", "Invalid input.", Map.of("name", "Required."));

		var response = new ApiExceptionHandler().handleApiException(exception);

		assertThat(response.getStatusCode().value()).isEqualTo(400);
		assertThat(response.getBody()).isEqualTo(exception.error());
		assertThat(response.getBody().fieldErrors()).containsEntry("name", "Required.");
	}

	@Test
	void returnsASafeErrorForMalformedInput() {
		var response = new ApiExceptionHandler().handleUnreadableBody();

		assertThat(response.getStatusCode().value()).isEqualTo(400);
		assertThat(response.getBody()).isEqualTo(new ApiError(400, "invalid_request", "Invalid request body."));
		assertThat(response.getBody().fieldErrors()).isEmpty();
	}
}

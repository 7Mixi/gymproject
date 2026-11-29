package com.example.GymProject.common;

import java.util.Map;

public final class ApiException extends RuntimeException {

	private final ApiError error;

	public ApiException(int status, String code, String message, Map<String, String> fieldErrors) {
		super(message);
		this.error = new ApiError(status, code, message, Map.copyOf(fieldErrors));
	}

	public ApiError error() {
		return error;
	}
}

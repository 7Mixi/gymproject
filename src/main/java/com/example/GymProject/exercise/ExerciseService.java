package com.example.GymProject.exercise;

import java.util.LinkedHashMap;
import java.util.Map;

import com.example.GymProject.common.ApiException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExerciseService {

	private final ExerciseRepository exercises;

	ExerciseService(ExerciseRepository exercises) {
		this.exercises = exercises;
	}

	@PreAuthorize("!#includeArchived || hasRole('ADMIN')")
	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public ExercisePage search(String name, String muscleGroup, String equipment, int page, int size,
			boolean includeArchived) {
		if (page < 0 || size < 1 || size > 100) {
			throw new ApiException(400, "invalid_request",
					"Page must be nonnegative and size must be 1 to 100.",
					Map.of());
		}
		return exercises.search(trim(name), trim(muscleGroup), trim(equipment), page, size, includeArchived);
	}

	Exercise readActive(long id) {
		return exercises.find(id).filter(exercise -> !exercise.archived())
				.orElseThrow(ExerciseService::missing);
	}

	public Exercise requireExisting(long id) {
		return exercises.find(id).orElseThrow(ExerciseService::missing);
	}

	public Exercise requireUsable(long id) {
		Exercise exercise = requireExisting(id);
		if (exercise.archived()) {
			throw new ApiException(400, "exercise_archived",
					"Archived exercise cannot be added.", Map.of());
		}
		return exercise;
	}

	@PreAuthorize("hasRole('ADMIN')")
	public Exercise create(ExerciseRequest request) {
		return exercises.insert(validate(request));
	}

	@PreAuthorize("hasRole('ADMIN')")
	public Exercise update(long id, ExerciseRequest request) {
		return exercises.update(id, validate(request)).orElseThrow(ExerciseService::missing);
	}

	@PreAuthorize("hasRole('ADMIN')")
	public void archive(long id) {
		if (!exercises.archive(id)) {
			throw missing();
		}
	}

	private static ExerciseRequest validate(ExerciseRequest request) {
		var errors = new LinkedHashMap<String, String>();
		String name = required(request.name(), 100, "name", errors);
		String muscle = required(request.muscleGroup(), 50, "muscleGroup", errors);
		String equipment = required(request.equipment(), 50, "equipment", errors);
		if (!errors.isEmpty()) {
			throw new ApiException(400, "invalid_request", "Invalid exercise details.", errors);
		}
		return new ExerciseRequest(name, muscle, equipment);
	}

	private static String required(String value, int max, String field, Map<String, String> errors) {
		String trimmed = trim(value);
		if (trimmed.isEmpty() || trimmed.codePointCount(0, trimmed.length()) > max) {
			errors.put(field, "Use 1 to " + max + " characters.");
		}
		return trimmed;
	}

	private static String trim(String value) {
		if (value != null && value.indexOf(0) >= 0) {
			throw new ApiException(400, "invalid_request",
					"Exercise fields and filters cannot contain NUL characters.", Map.of());
		}
		return value == null ? "" : value.strip();
	}

	private static ApiException missing() {
		return new ApiException(404, "exercise_not_found", "Exercise not found.", Map.of());
	}
}

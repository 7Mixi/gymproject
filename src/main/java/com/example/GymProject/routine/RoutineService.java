package com.example.GymProject.routine;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.example.GymProject.common.ApiException;
import com.example.GymProject.exercise.ExerciseService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class RoutineService {

	private final RoutineRepository routines;
	private final ExerciseService exercises;

	RoutineService(RoutineRepository routines, ExerciseService exercises) {
		this.routines = routines;
		this.exercises = exercises;
	}

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	RoutinePage list(long owner, int page, int size) {
		if (page < 0 || size < 1 || size > 100) {
			throw invalid("Page must be nonnegative and size must be 1 to 100.", Map.of());
		}
		return routines.list(owner, page, size);
	}

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	Routine read(long owner, long id) {
		return routines.find(owner, id, false).orElseThrow(RoutineService::missing);
	}

	@Transactional
	Routine create(long owner, RoutineRequest request) {
		RoutineRequest valid = validate(request, Set.of());
		long id = routines.insert(owner, valid);
		routines.insertEntries(owner, id, valid.exercises());
		return new Routine(id, valid.name(), valid.notes(), valid.exercises());
	}

	@Transactional
	Routine replace(long owner, long id, RoutineRequest request) {
		Routine previous = routines.find(owner, id, true).orElseThrow(RoutineService::missing);
		Set<Long> retained = previous.exercises().stream()
				.map(RoutineEntry::exerciseId).collect(Collectors.toSet());
		RoutineRequest valid = validate(request, retained);
		routines.update(owner, id, valid);
		routines.clearEntries(owner, id);
		routines.insertEntries(owner, id, valid.exercises());
		return new Routine(id, valid.name(), valid.notes(), valid.exercises());
	}

	@Transactional
	void delete(long owner, long id) {
		if (!routines.delete(owner, id)) {
			throw missing();
		}
	}

	private RoutineRequest validate(RoutineRequest request, Set<Long> retained) {
		String name = request.name() == null ? "" : request.name().strip();
		String notes = request.notes();
		var entries = request.exercises();
		if (name.isEmpty() || tooLongOrContainsNul(name, 100)) {
			throw fieldError("name", "Use 1 to 100 characters without NUL.");
		}
		if (notes != null && tooLongOrContainsNul(notes, 2000)) {
			throw fieldError("notes", "Use at most 2000 characters without NUL.");
		}
		if (entries == null || entries.isEmpty() || entries.size() > 50) {
			throw fieldError("exercises", "Use 1 to 50 exercises.");
		}
		Set<Long> seen = new HashSet<>();
		for (RoutineEntry entry : entries) {
			validateEntry(entry, seen);
		}
		for (RoutineEntry entry : entries) {
			if (retained.contains(entry.exerciseId())) {
				exercises.requireExisting(entry.exerciseId());
			}
			else {
				exercises.requireUsable(entry.exerciseId());
			}
		}
		return new RoutineRequest(name, notes, List.copyOf(entries));
	}

	private static void validateEntry(RoutineEntry entry, Set<Long> seen) {
		if (entry == null || entry.exerciseId() <= 0) {
			throw fieldError("exercises", "Every exercise must have a positive ID.");
		}
		if (!seen.add(entry.exerciseId())) {
			throw fieldError("exercises", "Exercise IDs must be distinct.");
		}
		if (entry.targetSets() < 1 || entry.targetSets() > 20
				|| entry.targetReps() < 1 || entry.targetReps() > 100) {
			throw fieldError("exercises", "Use 1 to 20 sets and 1 to 100 reps.");
		}
	}

	private static boolean tooLongOrContainsNul(String value, int max) {
		return value.codePointCount(0, value.length()) > max || value.indexOf(0) >= 0;
	}

	private static ApiException fieldError(String field, String message) {
		return invalid("Invalid routine details.", Map.of(field, message));
	}

	private static ApiException invalid(String message, Map<String, String> fields) {
		return new ApiException(400, "invalid_request", message, fields);
	}

	private static ApiException missing() {
		return new ApiException(404, "routine_not_found", "Routine not found.", Map.of());
	}
}

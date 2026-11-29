package com.example.GymProject.workout;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.example.GymProject.common.ApiException;
import com.example.GymProject.exercise.ExerciseService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class WorkoutService {

	private static final BigDecimal MAX_WEIGHT = BigDecimal.valueOf(1000);
	private static final LocalDate MIN_DATE = LocalDate.of(1, 1, 1);
	private static final LocalDate MAX_FILTER_DATE = LocalDate.of(9999, 12, 31);

	private final WorkoutRepository workouts;
	private final ExerciseService catalogue;
	private final Clock clock;

	WorkoutService(WorkoutRepository workouts, ExerciseService catalogue, Clock clock) {
		this.workouts = workouts;
		this.catalogue = catalogue;
		this.clock = clock;
	}

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	WorkoutPage list(long owner, LocalDate from, LocalDate to, int page, int size) {
		if (page < 0 || size < 1 || size > 100) {
			throw invalid("page", "Page must be nonnegative and size must be 1 to 100.");
		}
		validateFilterDate("from", from);
		validateFilterDate("to", to);
		if (from != null && to != null && from.isAfter(to)) {
			throw invalid("from", "Start date must be on or before the end date.");
		}
		return workouts.list(owner, from, to, page, size);
	}

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	Workout read(long owner, long id) {
		return workouts.find(owner, id, false).orElseThrow(WorkoutService::missing);
	}

	@Transactional
	Workout create(long owner, WorkoutRequest request) {
		List<Workout.Entry> entries = validate(request, Map.of());
		var header = workouts.insert(owner, request);
		workouts.insertEntries(owner, header.id(), entries);
		return header.workout(entries);
	}

	@Transactional
	Workout replace(long owner, long id, WorkoutRequest request) {
		Workout previous = workouts.find(owner, id, true).orElseThrow(WorkoutService::missing);
		var names = new HashMap<Long, String>();
		previous.exercises().forEach(entry -> names.put(entry.exerciseId(), entry.exerciseName()));
		List<Workout.Entry> entries = validate(request, names);
		workouts.replace(owner, id, request);
		workouts.insertEntries(owner, id, entries);
		return new Workout(id, request.performedOn(), request.notes(), previous.createdAt(), entries);
	}

	@Transactional
	void delete(long owner, long id) {
		if (!workouts.delete(owner, id)) {
			throw missing();
		}
	}

	private List<Workout.Entry> validate(WorkoutRequest request, Map<Long, String> snapshots) {
		LocalDate date = request.performedOn();
		if (date == null || date.isBefore(MIN_DATE) || date.isAfter(LocalDate.now(clock))) {
			throw invalid("performedOn", "Use an ISO date from year 0001 through today in UTC.");
		}
		String notes = request.notes();
		if (notes != null && (notes.codePointCount(0, notes.length()) > 2000 || notes.indexOf(0) >= 0)) {
			throw invalid("notes", "Use at most 2000 characters without NUL.");
		}
		var inputs = request.exercises();
		if (inputs == null || inputs.isEmpty() || inputs.size() > 50) {
			throw invalid("exercises", "Use 1 to 50 exercises.");
		}
		var seen = new HashSet<Long>();
		for (WorkoutRequest.ExerciseInput input : inputs) {
			validateEntry(input, seen);
		}
		var entries = new ArrayList<Workout.Entry>();
		for (WorkoutRequest.ExerciseInput input : inputs) {
			String snapshot = snapshots.get(input.exerciseId());
			if (snapshot == null) {
				snapshot = catalogue.requireUsable(input.exerciseId()).name();
			}
			var sets = input.sets().stream()
					.map(set -> new WorkoutSet(set.reps(), set.weightKg().setScale(2)))
					.toList();
			entries.add(new Workout.Entry(input.exerciseId(), snapshot, sets));
		}
		return List.copyOf(entries);
	}

	private static void validateEntry(WorkoutRequest.ExerciseInput entry, Set<Long> seen) {
		if (entry == null || entry.exerciseId() <= 0 || !seen.add(entry.exerciseId())) {
			throw invalid("exercises", "Exercise IDs must be positive and distinct.");
		}
		var sets = entry.sets();
		if (sets == null || sets.isEmpty() || sets.size() > 20) {
			throw invalid("exercises", "Use 1 to 20 sets per exercise.");
		}
		for (WorkoutSet set : sets) {
			if (set == null || set.reps() < 1 || set.reps() > 100) {
				throw invalid("exercises", "Use 1 to 100 reps per set.");
			}
			BigDecimal weight = set.weightKg();
			if (weight == null || weight.signum() < 0
					|| weight.compareTo(MAX_WEIGHT) > 0 || weight.scale() > 2) {
				throw invalid("exercises", "Use 0 to 1000 kg with at most two decimal places.");
			}
		}
	}

	private static void validateFilterDate(String field, LocalDate date) {
		if (date != null && (date.isBefore(MIN_DATE) || date.isAfter(MAX_FILTER_DATE))) {
			throw invalid(field, "Date filters must use years 0001 through 9999.");
		}
	}

	private static ApiException invalid(String field, String detail) {
		return new ApiException(400, "invalid_request", "Invalid workout details.", Map.of(field, detail));
	}

	private static ApiException missing() {
		return new ApiException(404, "workout_not_found", "Workout not found.", Map.of());
	}
}

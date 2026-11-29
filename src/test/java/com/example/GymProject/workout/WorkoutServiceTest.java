package com.example.GymProject.workout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import com.example.GymProject.common.ApiException;
import com.example.GymProject.exercise.Exercise;
import com.example.GymProject.exercise.ExerciseService;
import org.junit.jupiter.api.Test;

class WorkoutServiceTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 11, 16);
	private static final Instant NOW = Instant.parse("2026-11-16T23:59:59Z");
	private final WorkoutRepository repository = mock(WorkoutRepository.class);
	private final ExerciseService catalogue = mock(ExerciseService.class);
	private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
	private final WorkoutService workouts = new WorkoutService(repository, catalogue, clock);

	@Test
	void acceptsTodayInUtcAndPreservesExactWeightsAtTheirLimits() {
		var sets = List.of(new WorkoutSet(1, BigDecimal.ZERO), new WorkoutSet(100, BigDecimal.valueOf(1000)));
		var request = new WorkoutRequest(TODAY, null, List.of(new WorkoutRequest.ExerciseInput(1, sets)));
		when(catalogue.requireUsable(1)).thenReturn(new Exercise(1, "Row", "Back", "Cable", false));
		var header = new WorkoutRepository.Header(42, TODAY, null, timestamp());
		when(repository.insert(7, request)).thenReturn(header);

		var result = workouts.create(7, request);

		assertThat(result.performedOn()).isEqualTo(TODAY);
		assertThat(result.exercises().getFirst().sets())
				.containsExactly(new WorkoutSet(1, new BigDecimal("0.00")),
						new WorkoutSet(100, new BigDecimal("1000.00")));
		verify(repository).insertEntries(7, 42, result.exercises());
	}

	@Test
	void rejectsTomorrowInUtcBeforeLookingUpCatalogueExercises() {
		var request = new WorkoutRequest(TODAY.plusDays(1), null, List.of(input(1)));

		assertThatThrownBy(() -> workouts.create(7, request))
				.isInstanceOfSatisfying(ApiException.class, failure -> {
					var errors = failure.error().fieldErrors();
					assertThat(errors).containsOnlyKeys("performedOn");
				});
		verifyNoInteractions(repository, catalogue);
	}

	@Test
	void keepsTheSavedNameAndTimestampWhenReplacingAWorkout() {
		var oldEntry = new Workout.Entry(1, "Historical row", input(1).sets());
		var previous = new Workout(42, TODAY.minusDays(1), null, timestamp(), List.of(oldEntry));
		when(repository.find(7, 42, true)).thenReturn(Optional.of(previous));
		var request = new WorkoutRequest(TODAY, "Revised", List.of(input(1)));

		var result = workouts.replace(7, 42, request);

		assertThat(result.createdAt()).isEqualTo(previous.createdAt());
		assertThat(result.exercises().getFirst().exerciseName()).isEqualTo("Historical row");
		verifyNoInteractions(catalogue);
		verify(repository).replace(7, 42, request);
	}

	@Test
	void rejectsInvalidWeightsAndRepetitionCountsBeforeAnyDatabaseOperation() {
		for (String invalid : new String[] {"-0.01", "1000.01", "12.251"}) {
			var set = new WorkoutSet(3, new BigDecimal(invalid));
			var entry = new WorkoutRequest.ExerciseInput(1, List.of(set));
			var request = new WorkoutRequest(TODAY, null, List.of(entry));
			assertThatThrownBy(() -> workouts.create(7, request)).isInstanceOf(ApiException.class);
		}
		for (int reps : new int[] {0, 101}) {
			var entry = new WorkoutRequest.ExerciseInput(1, List.of(new WorkoutSet(reps, BigDecimal.ONE)));
			var request = new WorkoutRequest(TODAY, null, List.of(entry));
			assertThatThrownBy(() -> workouts.create(7, request)).isInstanceOf(ApiException.class);
		}
		verifyNoInteractions(repository, catalogue);
	}

	@Test
	void checksOwnershipBeforeValidatingAReplacement() {
		when(repository.find(7, 42, true)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> workouts.replace(7, 42, null))
				.isInstanceOfSatisfying(ApiException.class, failure ->
						assertThat(failure.error().status()).isEqualTo(404));
		verifyNoInteractions(catalogue);
	}

	private static OffsetDateTime timestamp() {
		return OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC);
	}

	private static WorkoutRequest.ExerciseInput input(long id) {
		return new WorkoutRequest.ExerciseInput(id, List.of(new WorkoutSet(3, BigDecimal.ONE)));
	}
}

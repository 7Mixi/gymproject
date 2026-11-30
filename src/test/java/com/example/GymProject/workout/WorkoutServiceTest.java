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
import java.util.Arrays;
import java.util.Collections;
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

	@Test
	void validatesAllMalformedAggregatesBeforeCallingRepositories() {
		var entry = input(1);
		var invalid = List.of(
				new WorkoutRequest(null, null, List.of(entry)),
				new WorkoutRequest(LocalDate.of(0, 12, 31), null, List.of(entry)),
				new WorkoutRequest(TODAY, "x".repeat(2001), List.of(entry)),
				new WorkoutRequest(TODAY, "Note\0", List.of(entry)),
				new WorkoutRequest(TODAY, null, null),
				new WorkoutRequest(TODAY, null, List.of()),
				new WorkoutRequest(TODAY, null, Collections.nCopies(51, entry)),
				new WorkoutRequest(TODAY, null, Arrays.asList((WorkoutRequest.ExerciseInput) null)),
				new WorkoutRequest(TODAY, null, List.of(input(0))),
				new WorkoutRequest(TODAY, null, List.of(entry, entry)),
				new WorkoutRequest(TODAY, null, List.of(new WorkoutRequest.ExerciseInput(1, null))),
				new WorkoutRequest(TODAY, null,
						List.of(new WorkoutRequest.ExerciseInput(1, List.of()))),
				new WorkoutRequest(TODAY, null, List.of(new WorkoutRequest.ExerciseInput(1,
						Collections.nCopies(21, new WorkoutSet(3, BigDecimal.ONE))))),
				new WorkoutRequest(TODAY, null, List.of(new WorkoutRequest.ExerciseInput(1,
						Arrays.asList((WorkoutSet) null)))),
				new WorkoutRequest(TODAY, null, List.of(new WorkoutRequest.ExerciseInput(1,
						List.of(new WorkoutSet(3, null))))));

		for (WorkoutRequest request : invalid) {
			assertThatThrownBy(() -> workouts.create(7, request)).isInstanceOf(ApiException.class);
		}
		verifyNoInteractions(repository, catalogue);
	}

	@Test
	void validatesPageSizesDateOrderAndBothFilterDateBounds() {
		assertThatThrownBy(() -> workouts.list(7, null, null, -1, 20)).isInstanceOf(ApiException.class);
		assertThatThrownBy(() -> workouts.list(7, null, null, 0, 0)).isInstanceOf(ApiException.class);
		assertThatThrownBy(() -> workouts.list(7, null, null, 0, 101)).isInstanceOf(ApiException.class);
		assertThatThrownBy(() -> workouts.list(7, TODAY, TODAY.minusDays(1), 0, 20))
				.isInstanceOf(ApiException.class);
		for (LocalDate unsupported : List.of(LocalDate.of(0, 12, 31), LocalDate.of(10000, 1, 1))) {
			assertThatThrownBy(() -> workouts.list(7, unsupported, null, 0, 20))
					.isInstanceOf(ApiException.class);
			assertThatThrownBy(() -> workouts.list(7, null, unsupported, 0, 20))
					.isInstanceOf(ApiException.class);
		}
		verifyNoInteractions(repository);
	}

	@Test
	void passesOptionalDateFiltersAndTheOwnerToTheRepository() {
		var page = new WorkoutPage(List.of(), 0, 100, 0, 0);
		when(repository.list(7, null, null, 0, 100)).thenReturn(page);
		when(repository.list(7, TODAY, null, 0, 100)).thenReturn(page);
		when(repository.list(7, null, TODAY, 0, 100)).thenReturn(page);

		assertThat(workouts.list(7, null, null, 0, 100)).isEqualTo(page);
		assertThat(workouts.list(7, TODAY, null, 0, 100)).isEqualTo(page);
		assertThat(workouts.list(7, null, TODAY, 0, 100)).isEqualTo(page);
	}

	@Test
	void readsAndDeletesThroughTheOwnerScopedRepository() {
		var workout = new Workout(42, TODAY, null, timestamp(), List.of());
		when(repository.find(7, 42, false)).thenReturn(Optional.of(workout));
		when(repository.find(7, 43, false)).thenReturn(Optional.empty());
		when(repository.delete(7, 42)).thenReturn(true);
		when(repository.delete(7, 43)).thenReturn(false);

		assertThat(workouts.read(7, 42)).isEqualTo(workout);
		assertThatThrownBy(() -> workouts.read(7, 43)).isInstanceOf(ApiException.class);
		workouts.delete(7, 42);
		verify(repository).delete(7, 42);
		assertThatThrownBy(() -> workouts.delete(7, 43)).isInstanceOf(ApiException.class);
	}

	private static OffsetDateTime timestamp() {
		return OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC);
	}

	private static WorkoutRequest.ExerciseInput input(long id) {
		return new WorkoutRequest.ExerciseInput(id, List.of(new WorkoutSet(3, BigDecimal.ONE)));
	}
}

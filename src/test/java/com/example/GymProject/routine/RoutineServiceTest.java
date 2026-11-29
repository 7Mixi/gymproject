package com.example.GymProject.routine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Collections;
import java.util.Optional;

import com.example.GymProject.common.ApiException;
import com.example.GymProject.exercise.ExerciseService;
import org.junit.jupiter.api.Test;

class RoutineServiceTest {

	private final RoutineRepository repository = mock(RoutineRepository.class);
	private final ExerciseService catalogue = mock(ExerciseService.class);
	private final RoutineService routines = new RoutineService(repository, catalogue);

	@Test
	void createsAValidatedRoutineForTheCallerAndPreservesEntryOrder() {
		var entries = List.of(new RoutineEntry(5, 1, 1), new RoutineEntry(3, 20, 100));
		var normalized = new RoutineRequest("Day A", null, entries);
		when(repository.insert(7, normalized)).thenReturn(9L);

		assertThat(routines.create(7, new RoutineRequest(" Day A ", null, entries)))
				.isEqualTo(new Routine(9, "Day A", null, entries));
		verify(catalogue).requireUsable(5);
		verify(catalogue).requireUsable(3);
		verify(repository).insertEntries(7, 9, entries);
	}

	@Test
	void replacesOnlyTheOwnedRoutineAndDistinguishesRetainedExercises() {
		var first = new RoutineEntry(1, 3, 8);
		var second = new RoutineEntry(2, 3, 8);
		var previous = new Routine(9, "Day A", null, List.of(first));
		when(repository.find(7, 9, true)).thenReturn(Optional.of(previous));
		var replacement = new RoutineRequest("Day B", null, List.of(second, first));

		assertThat(routines.replace(7, 9, replacement).exercises()).containsExactly(second, first);
		verify(catalogue).requireUsable(2);
		verify(catalogue).requireExisting(1);
		verify(repository).clearEntries(7, 9);
	}

	@Test
	void rejectsInvalidTextBeforeAnyDatabaseOperation() {
		var entries = List.of(new RoutineEntry(1, 3, 8));
		assertThatThrownBy(() -> routines.create(7, new RoutineRequest(" ", null, entries)))
				.isInstanceOfSatisfying(ApiException.class, failure -> {
					var errors = failure.error().fieldErrors();
					assertThat(errors).containsOnlyKeys("name");
				});
		assertThatThrownBy(() -> routines.create(7, new RoutineRequest("Day A", "x".repeat(2001), entries)))
				.isInstanceOfSatisfying(ApiException.class, failure -> {
					var errors = failure.error().fieldErrors();
					assertThat(errors).containsOnlyKeys("notes");
				});
		verifyNoInteractions(catalogue, repository);
	}

	@Test
	void rejectsInvalidEntryCountsAndTargetsBeforeAnyDatabaseOperation() {
		var entry = new RoutineEntry(1, 3, 8);
		var invalidLists = List.of(
				List.<RoutineEntry>of(),
				Collections.nCopies(51, entry),
				List.of(entry, entry),
				List.of(new RoutineEntry(0, 3, 8)),
				List.of(new RoutineEntry(1, 0, 8)),
				List.of(new RoutineEntry(1, 21, 8)),
				List.of(new RoutineEntry(1, 3, 0)),
				List.of(new RoutineEntry(1, 3, 101)));
		for (var entries : invalidLists) {
			var request = new RoutineRequest("Day A", null, entries);
			assertThatThrownBy(() -> routines.create(7, request)).isInstanceOf(ApiException.class);
		}
		verifyNoInteractions(catalogue, repository);
	}

	@Test
	void reportsMissingOwnershipBeforeValidatingAReplacement() {
		when(repository.find(7, 9, true)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> routines.replace(7, 9, null))
				.isInstanceOfSatisfying(ApiException.class, failure ->
						assertThat(failure.error().status()).isEqualTo(404));
		verifyNoInteractions(catalogue);
	}
}

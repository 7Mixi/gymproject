package com.example.GymProject.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import com.example.GymProject.common.ApiException;
import org.junit.jupiter.api.Test;

class ExerciseServiceTest {

	private final ExerciseRepository repository = mock(ExerciseRepository.class);
	private final ExerciseService exercises = new ExerciseService(repository);

	@Test
	void preservesArchivedReferencesButRejectsThemForNewEntries() {
		var archived = new Exercise(1, "Row", "Back", "Cable", true);
		when(repository.find(1)).thenReturn(Optional.of(archived));

		assertThat(exercises.requireExisting(1)).isEqualTo(archived);
		assertThatThrownBy(() -> exercises.requireUsable(1))
				.isInstanceOfSatisfying(ApiException.class, failure ->
						assertThat(failure.error().code()).isEqualTo("exercise_archived"));
	}

	@Test
	void distinguishesMissingReferencesFromActiveExercises() {
		var active = new Exercise(2, "Row", "Back", "Cable", false);
		when(repository.find(2)).thenReturn(Optional.of(active));
		when(repository.find(3)).thenReturn(Optional.empty());

		assertThat(exercises.requireUsable(2)).isEqualTo(active);
		assertThatThrownBy(() -> exercises.requireUsable(3))
				.isInstanceOfSatisfying(ApiException.class, failure ->
						assertThat(failure.error().status()).isEqualTo(404));
	}

	@Test
	void invalidDetailsNeverReachTheDatabase() {
		var invalid = new ExerciseRequest(" ", "x".repeat(51), null);
		assertThatThrownBy(() -> exercises.create(invalid))
				.isInstanceOfSatisfying(ApiException.class, failure -> {
					var errors = failure.error().fieldErrors();
					assertThat(errors).containsOnlyKeys("name", "muscleGroup", "equipment");
				});
		verifyNoInteractions(repository);
	}

	@Test
	void rejectsNulCharactersBeforePostgresReceivesThem() {
		assertThatThrownBy(() -> exercises.create(new ExerciseRequest("Row\0", "Back", "Cable")))
				.isInstanceOf(ApiException.class);
		assertThatThrownBy(() -> exercises.search("\0", null, null, 0, 20, false))
				.isInstanceOf(ApiException.class);
		verifyNoInteractions(repository);
	}

	@Test
	void rejectsInvalidPaginationBeforeQuerying() {
		assertThatThrownBy(() -> exercises.search(null, null, null, -1, 20, false))
				.isInstanceOf(ApiException.class);
		assertThatThrownBy(() -> exercises.search(null, null, null, 0, 0, false))
				.isInstanceOf(ApiException.class);
		assertThatThrownBy(() -> exercises.search(null, null, null, 0, 101, false))
				.isInstanceOf(ApiException.class);
		verifyNoInteractions(repository);
	}

	@Test
	void trimsFiltersAndAllowsTheMaximumPageSize() {
		var page = new ExercisePage(List.of(), 0, 100, 0, 0);
		when(repository.search("row", "Back", "", 0, 100, false)).thenReturn(page);

		assertThat(exercises.search(" row ", " Back ", null, 0, 100, false)).isEqualTo(page);
	}

	@Test
	void activeReadsHideArchivedAndAbsentExercises() {
		var active = new Exercise(2, "Row", "Back", "Cable", false);
		when(repository.find(2)).thenReturn(Optional.of(active));
		when(repository.find(3)).thenReturn(Optional.of(new Exercise(3, "Old row", "Back", "Cable", true)));
		when(repository.find(4)).thenReturn(Optional.empty());

		assertThat(exercises.readActive(2)).isEqualTo(active);
		assertThatThrownBy(() -> exercises.readActive(3)).isInstanceOf(ApiException.class);
		assertThatThrownBy(() -> exercises.readActive(4)).isInstanceOf(ApiException.class);
	}

	@Test
	void normalizesValidDetailsAndPreservesTheRepositoryArchiveState() {
		var details = new ExerciseRequest("Row", "Back", "Cable");
		var exercise = new Exercise(2, "Row", "Back", "Cable", true);
		when(repository.insert(details)).thenReturn(exercise);
		when(repository.update(2, details)).thenReturn(Optional.of(exercise));
		when(repository.update(3, details)).thenReturn(Optional.empty());
		when(repository.archive(2)).thenReturn(true);
		when(repository.archive(3)).thenReturn(false);

		assertThat(exercises.create(new ExerciseRequest(" Row ", "Back ", " Cable"))).isEqualTo(exercise);
		assertThat(exercises.update(2, details)).isEqualTo(exercise);
		assertThatThrownBy(() -> exercises.update(3, details)).isInstanceOf(ApiException.class);
		exercises.archive(2);
		verify(repository).archive(2);
		assertThatThrownBy(() -> exercises.archive(3)).isInstanceOf(ApiException.class);
	}
}

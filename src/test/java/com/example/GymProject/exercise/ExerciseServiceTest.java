package com.example.GymProject.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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
}

package com.example.GymProject.progress;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.example.GymProject.common.ApiException;
import com.example.GymProject.exercise.ExerciseService;
import org.junit.jupiter.api.Test;

class ProgressServiceTest {

	private static final LocalDate FROM = LocalDate.of(2026, 10, 19);
	private static final LocalDate TO = LocalDate.of(2026, 10, 20);
	private final ProgressRepository repository = mock(ProgressRepository.class);
	private final ExerciseService exercises = mock(ExerciseService.class);
	private final ProgressService progress = new ProgressService(repository, exercises, new ProgressCalculator());

	@Test
	void passesTheCallerAndExactInclusiveRangeToTheRepository() {
		var sets = List.of(new LoggedSet(4, new BigDecimal("12.25"), 3));
		when(repository.findSets(7, 2, FROM, TO)).thenReturn(sets);

		assertThat(progress.summarize(7, 2, FROM, TO))
				.isEqualTo(new ProgressResponse(2, FROM, TO, 1,
						new BigDecimal("36.75"), new BigDecimal("12.25")));
		verify(exercises).requireExisting(2);
		verify(repository).findSets(7, 2, FROM, TO);
	}

	@Test
	void rejectsAbsentReversedAndUnsupportedRangesBeforeQuerying() {
		assertThatThrownBy(() -> progress.summarize(7, 2, null, TO)).isInstanceOf(ApiException.class);
		assertThatThrownBy(() -> progress.summarize(7, 2, FROM, null)).isInstanceOf(ApiException.class);
		assertThatThrownBy(() -> progress.summarize(7, 2, TO, FROM)).isInstanceOf(ApiException.class);
		assertThatThrownBy(() -> progress.summarize(7, 2, LocalDate.of(0, 1, 1), TO))
				.isInstanceOf(ApiException.class);
		assertThatThrownBy(() -> progress.summarize(7, 2, FROM, LocalDate.of(10000, 1, 1)))
				.isInstanceOf(ApiException.class);
		verifyNoInteractions(exercises, repository);
	}

	@Test
	void preservesTheMissingCatalogueErrorWithoutQueryingWorkoutHistory() {
		var missing = new ApiException(404, "exercise_not_found", "Exercise not found.", Map.of());
		when(exercises.requireExisting(2)).thenThrow(missing);

		assertThatThrownBy(() -> progress.summarize(7, 2, FROM, TO)).isSameAs(missing);
		verifyNoInteractions(repository);
	}
}

package com.example.GymProject.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.util.List;

import org.junit.jupiter.api.Test;

class ExerciseControllerTest {

	private final ExerciseService service = mock(ExerciseService.class);
	private final ExerciseController controller = new ExerciseController(service);

	@Test
	void returnsTheRequestedCataloguePageAndExercise() {
		var exercise = new Exercise(4, "Row", "Back", "Cable", false);
		var page = new ExercisePage(List.of(exercise), 2, 10, 21, 3);
		when(service.search("row", "Back", "Cable", 2, 10, true)).thenReturn(page);
		when(service.readActive(4)).thenReturn(exercise);

		assertThat(controller.search("row", "Back", "Cable", 2, 10, true)).isEqualTo(page);
		assertThat(controller.read(4)).isEqualTo(exercise);
	}

	@Test
	void createsTheResourceLocationAndReturnsUpdateAndArchiveResults() {
		var request = new ExerciseRequest("Row", "Back", "Cable");
		var exercise = new Exercise(4, "Row", "Back", "Cable", false);
		when(service.create(request)).thenReturn(exercise);
		when(service.update(4, request)).thenReturn(exercise);

		var created = controller.create(request);
		assertThat(created.getStatusCode().value()).isEqualTo(201);
		assertThat(created.getHeaders().getLocation()).isEqualTo(URI.create("/api/exercises/4"));
		assertThat(created.getBody()).isEqualTo(exercise);
		assertThat(controller.update(4, request)).isEqualTo(exercise);
		assertThat(controller.archive(4).getStatusCode().value()).isEqualTo(204);
		verify(service).archive(4);
	}
}

package com.example.GymProject.workout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import com.example.GymProject.account.AccountPrincipal;
import com.example.GymProject.account.AccountRole;
import com.example.GymProject.account.AccountView;
import org.junit.jupiter.api.Test;

class WorkoutControllerTest {

	@Test
	void propagatesOnlyTheAuthenticatedOwnerAndRequestedDates() {
		var service = mock(WorkoutService.class);
		var principal = mock(AccountPrincipal.class);
		when(principal.account()).thenReturn(new AccountView(7, "owner", AccountRole.USER));
		var controller = new WorkoutController(service);
		var from = LocalDate.of(2026, 10, 1);
		var to = LocalDate.of(2026, 10, 31);
		var sets = List.of(new WorkoutSet(8, new BigDecimal("12.25")));
		var request = new WorkoutRequest(to, "Notes", List.of(new WorkoutRequest.ExerciseInput(4, sets)));
		var workout = new Workout(9, to, "Notes", OffsetDateTime.parse("2026-10-31T12:00:00Z"),
				List.of(new Workout.Entry(4, "Row", sets)));
		var page = new WorkoutPage(List.of(workout), 2, 10, 21, 3);
		when(service.list(7, from, to, 2, 10)).thenReturn(page);
		when(service.read(7, 9)).thenReturn(workout);
		when(service.create(7, request)).thenReturn(workout);
		when(service.replace(7, 9, request)).thenReturn(workout);

		assertThat(controller.list(principal, from, to, 2, 10)).isEqualTo(page);
		assertThat(controller.read(principal, 9)).isEqualTo(workout);
		var created = controller.create(principal, request);
		assertThat(created.getStatusCode().value()).isEqualTo(201);
		assertThat(created.getHeaders().getLocation()).isEqualTo(URI.create("/api/workouts/9"));
		assertThat(created.getBody()).isEqualTo(workout);
		assertThat(controller.replace(principal, 9, request)).isEqualTo(workout);
		assertThat(controller.delete(principal, 9).getStatusCode().value()).isEqualTo(204);
		verify(service).delete(7, 9);
	}
}

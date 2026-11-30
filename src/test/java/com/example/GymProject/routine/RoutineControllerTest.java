package com.example.GymProject.routine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.util.List;

import com.example.GymProject.account.AccountPrincipal;
import com.example.GymProject.account.AccountRole;
import com.example.GymProject.account.AccountView;
import org.junit.jupiter.api.Test;

class RoutineControllerTest {

	@Test
	void takesOwnershipFromThePrincipalForEveryOperation() {
		var service = mock(RoutineService.class);
		var principal = mock(AccountPrincipal.class);
		when(principal.account()).thenReturn(new AccountView(7, "owner", AccountRole.USER));
		var controller = new RoutineController(service);
		var entries = List.of(new RoutineEntry(4, 3, 8));
		var request = new RoutineRequest("Day A", "Notes", entries);
		var routine = new Routine(9, "Day A", "Notes", entries);
		var page = new RoutinePage(List.of(routine), 2, 10, 21, 3);
		when(service.list(7, 2, 10)).thenReturn(page);
		when(service.read(7, 9)).thenReturn(routine);
		when(service.create(7, request)).thenReturn(routine);
		when(service.replace(7, 9, request)).thenReturn(routine);

		assertThat(controller.list(principal, 2, 10)).isEqualTo(page);
		assertThat(controller.read(principal, 9)).isEqualTo(routine);
		var created = controller.create(principal, request);
		assertThat(created.getStatusCode().value()).isEqualTo(201);
		assertThat(created.getHeaders().getLocation()).isEqualTo(URI.create("/api/routines/9"));
		assertThat(created.getBody()).isEqualTo(routine);
		assertThat(controller.replace(principal, 9, request)).isEqualTo(routine);
		assertThat(controller.delete(principal, 9).getStatusCode().value()).isEqualTo(204);
		verify(service).delete(7, 9);
	}
}

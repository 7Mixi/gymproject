package com.example.GymProject.routine;

import java.net.URI;

import com.example.GymProject.account.AccountPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/routines")
class RoutineController {

	private final RoutineService routines;

	RoutineController(RoutineService routines) {
		this.routines = routines;
	}

	@GetMapping
	RoutinePage list(@AuthenticationPrincipal AccountPrincipal principal,
			@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
		return routines.list(principal.account().id(), page, size);
	}

	@PostMapping
	ResponseEntity<Routine> create(@AuthenticationPrincipal AccountPrincipal principal,
			@RequestBody RoutineRequest request) {
		Routine routine = routines.create(principal.account().id(), request);
		return ResponseEntity.created(URI.create("/api/routines/" + routine.id())).body(routine);
	}

	@GetMapping("/{id}")
	Routine read(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long id) {
		return routines.read(principal.account().id(), id);
	}

	@PutMapping("/{id}")
	Routine replace(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long id,
			@RequestBody RoutineRequest request) {
		return routines.replace(principal.account().id(), id, request);
	}

	@DeleteMapping("/{id}")
	ResponseEntity<Void> delete(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long id) {
		routines.delete(principal.account().id(), id);
		return ResponseEntity.noContent().build();
	}
}

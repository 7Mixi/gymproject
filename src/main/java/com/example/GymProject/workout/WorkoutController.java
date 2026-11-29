package com.example.GymProject.workout;

import java.net.URI;
import java.time.LocalDate;

import com.example.GymProject.account.AccountPrincipal;
import org.springframework.format.annotation.DateTimeFormat;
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
@RequestMapping("/api/workouts")
class WorkoutController {

	private final WorkoutService workouts;

	WorkoutController(WorkoutService workouts) {
		this.workouts = workouts;
	}

	@GetMapping
	WorkoutPage list(@AuthenticationPrincipal AccountPrincipal principal,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
		return workouts.list(principal.account().id(), from, to, page, size);
	}

	@PostMapping
	ResponseEntity<Workout> create(@AuthenticationPrincipal AccountPrincipal principal,
			@RequestBody WorkoutRequest request) {
		Workout workout = workouts.create(principal.account().id(), request);
		return ResponseEntity.created(URI.create("/api/workouts/" + workout.id())).body(workout);
	}

	@GetMapping("/{id}")
	Workout read(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long id) {
		return workouts.read(principal.account().id(), id);
	}

	@PutMapping("/{id}")
	Workout replace(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long id,
			@RequestBody WorkoutRequest request) {
		return workouts.replace(principal.account().id(), id, request);
	}

	@DeleteMapping("/{id}")
	ResponseEntity<Void> delete(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long id) {
		workouts.delete(principal.account().id(), id);
		return ResponseEntity.noContent().build();
	}
}

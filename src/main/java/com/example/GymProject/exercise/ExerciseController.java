package com.example.GymProject.exercise;

import java.net.URI;

import org.springframework.http.ResponseEntity;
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
@RequestMapping("/api/exercises")
class ExerciseController {

	private final ExerciseService exercises;

	ExerciseController(ExerciseService exercises) {
		this.exercises = exercises;
	}

	@GetMapping
	ExercisePage search(@RequestParam(required = false) String name,
			@RequestParam(required = false) String muscleGroup,
			@RequestParam(required = false) String equipment,
			@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
			@RequestParam(defaultValue = "false") boolean includeArchived) {
		return exercises.search(name, muscleGroup, equipment, page, size, includeArchived);
	}

	@GetMapping("/{id}")
	Exercise read(@PathVariable long id) {
		return exercises.readActive(id);
	}

	@PostMapping
	ResponseEntity<Exercise> create(@RequestBody ExerciseRequest request) {
		Exercise exercise = exercises.create(request);
		return ResponseEntity.created(URI.create("/api/exercises/" + exercise.id())).body(exercise);
	}

	@PutMapping("/{id}")
	Exercise update(@PathVariable long id, @RequestBody ExerciseRequest request) {
		return exercises.update(id, request);
	}

	@DeleteMapping("/{id}")
	ResponseEntity<Void> archive(@PathVariable long id) {
		exercises.archive(id);
		return ResponseEntity.noContent().build();
	}
}

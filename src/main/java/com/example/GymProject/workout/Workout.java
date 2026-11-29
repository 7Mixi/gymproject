package com.example.GymProject.workout;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

record Workout(long id, LocalDate performedOn, String notes, OffsetDateTime createdAt, List<Entry> exercises) {

	record Entry(long exerciseId, String exerciseName, List<WorkoutSet> sets) {
	}
}

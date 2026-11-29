package com.example.GymProject.workout;

import java.time.LocalDate;
import java.util.List;

record WorkoutRequest(LocalDate performedOn, String notes, List<ExerciseInput> exercises) {

	record ExerciseInput(long exerciseId, List<WorkoutSet> sets) {
	}
}

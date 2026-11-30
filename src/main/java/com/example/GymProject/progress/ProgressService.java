package com.example.GymProject.progress;

import java.time.LocalDate;
import java.util.Map;

import com.example.GymProject.common.ApiException;
import com.example.GymProject.exercise.ExerciseService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class ProgressService {

	private final ProgressRepository progress;
	private final ExerciseService exercises;
	private final ProgressCalculator calculator;

	ProgressService(ProgressRepository progress, ExerciseService exercises, ProgressCalculator calculator) {
		this.progress = progress;
		this.exercises = exercises;
		this.calculator = calculator;
	}

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	ProgressResponse summarize(long owner, long exerciseId, LocalDate from, LocalDate to) {
		if (from == null || to == null || from.getYear() < 1 || to.getYear() > 9999 || from.isAfter(to)) {
			throw new ApiException(400, "invalid_request",
					"Use an ordered date range within years 0001 through 9999.", Map.of());
		}
		exercises.requireExisting(exerciseId);
		var summary = calculator.summarize(progress.findSets(owner, exerciseId, from, to));
		return new ProgressResponse(exerciseId, from, to,
				summary.workoutCount(), summary.totalVolume(), summary.maxWeightKg());
	}
}

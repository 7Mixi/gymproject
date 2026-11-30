package com.example.GymProject.progress;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;

import org.springframework.stereotype.Component;

@Component
class ProgressCalculator {

	ProgressSummary summarize(List<LoggedSet> sets) {
		var workouts = new HashSet<Long>();
		BigDecimal volume = new BigDecimal("0.00");
		BigDecimal maximum = null;
		for (LoggedSet set : sets) {
			workouts.add(set.workoutId());
			volume = volume.add(set.weightKg().multiply(BigDecimal.valueOf(set.reps())));
			if (maximum == null || set.weightKg().compareTo(maximum) > 0) {
				maximum = set.weightKg();
			}
		}
		return new ProgressSummary(workouts.size(), volume.setScale(2), maximum);
	}
}

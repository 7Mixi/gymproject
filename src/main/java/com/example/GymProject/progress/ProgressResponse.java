package com.example.GymProject.progress;

import java.math.BigDecimal;
import java.time.LocalDate;

record ProgressResponse(long exerciseId, LocalDate from, LocalDate to,
		long workoutCount, BigDecimal totalVolume, BigDecimal maxWeightKg) {
}

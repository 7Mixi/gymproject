package com.example.GymProject.workout;

import java.util.List;

record WorkoutPage(List<Workout> content, int page, int size, long totalElements, long totalPages) {
}

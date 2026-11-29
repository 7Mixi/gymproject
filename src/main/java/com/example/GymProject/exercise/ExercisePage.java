package com.example.GymProject.exercise;

import java.util.List;

record ExercisePage(List<Exercise> content, int page, int size, long totalElements, long totalPages) {
}

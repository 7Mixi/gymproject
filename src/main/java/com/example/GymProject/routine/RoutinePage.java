package com.example.GymProject.routine;

import java.util.List;

record RoutinePage(List<Routine> content, int page, int size, long totalElements, long totalPages) {
}

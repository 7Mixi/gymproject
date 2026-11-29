package com.example.GymProject.routine;

import java.util.List;

record Routine(long id, String name, String notes, List<RoutineEntry> exercises) {
}

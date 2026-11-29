package com.example.GymProject.routine;

import java.util.List;

record RoutineRequest(String name, String notes, List<RoutineEntry> exercises) {
}

package com.example.GymProject.progress;

import java.time.LocalDate;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ProgressRepository {

	private final JdbcClient jdbc;

	ProgressRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	List<LoggedSet> findSets(long owner, long exerciseId, LocalDate from, LocalDate to) {
		return jdbc.sql("""
				SELECT w.id AS workout_id, s.weight_kg, s.reps
				FROM workouts w
				JOIN workout_exercises e ON e.workout_id = w.id
				JOIN workout_sets s ON s.workout_exercise_id = e.id
				WHERE w.owner_id = :owner AND e.exercise_id = :exercise
				  AND w.performed_on BETWEEN :from AND :to
				""").param("owner", owner).param("exercise", exerciseId)
				.param("from", from).param("to", to)
				.query((row, index) -> new LoggedSet(row.getLong("workout_id"),
						row.getBigDecimal("weight_kg"), row.getInt("reps"))).list();
	}
}

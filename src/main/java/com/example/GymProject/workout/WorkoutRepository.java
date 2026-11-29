package com.example.GymProject.workout;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class WorkoutRepository {

	private static final String FILTERS = """
			 FROM workouts WHERE owner_id = :owner
			 AND (CAST(:from AS DATE) IS NULL OR performed_on >= CAST(:from AS DATE))
			 AND (CAST(:to AS DATE) IS NULL OR performed_on <= CAST(:to AS DATE))
			""";

	private final JdbcClient jdbc;

	WorkoutRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	WorkoutPage list(long owner, LocalDate from, LocalDate to, int page, int size) {
		long total = filtered("SELECT count(*)" + FILTERS, owner, from, to).query(Long.class).single();
		String select = "SELECT id, performed_on, notes, created_at" + FILTERS
				+ " ORDER BY performed_on DESC, id DESC LIMIT :size OFFSET :offset";
		var headers = filtered(select, owner, from, to).param("size", size).param("offset", (long) page * size)
				.query(Header.class).list();
		return new WorkoutPage(withEntries(owner, headers), page, size, total, Math.ceilDiv(total, size));
	}

	Optional<Workout> find(long owner, long id, boolean lock) {
		String select = """
				SELECT id, performed_on, notes, created_at FROM workouts
				WHERE owner_id = :owner AND id = :id
				""";
		var header = jdbc.sql(lock ? select + " FOR UPDATE" : select)
				.param("owner", owner).param("id", id).query(Header.class).optional();
		return header.map(value -> withEntries(owner, List.of(value)).getFirst());
	}

	Header insert(long owner, WorkoutRequest request) {
		return jdbc.sql("""
				INSERT INTO workouts (owner_id, performed_on, notes) VALUES (:owner, :date, :notes)
				RETURNING id, performed_on, notes, created_at
				""").param("owner", owner).param("date", request.performedOn())
				.param("notes", request.notes())
				.query(Header.class).single();
	}

	void replace(long owner, long id, WorkoutRequest request) {
		jdbc.sql("""
				UPDATE workouts SET performed_on = :date, notes = :notes
				WHERE owner_id = :owner AND id = :id
				""").param("owner", owner).param("id", id).param("date", request.performedOn())
				.param("notes", request.notes()).update();
		jdbc.sql("""
				DELETE FROM workout_exercises e USING workouts w
				WHERE e.workout_id = w.id AND w.owner_id = :owner AND w.id = :id
				""").param("owner", owner).param("id", id).update();
	}

	boolean delete(long owner, long id) {
		return jdbc.sql("DELETE FROM workouts WHERE owner_id = :owner AND id = :id")
				.param("owner", owner).param("id", id).update() == 1;
	}

	void insertEntries(long owner, long id, List<Workout.Entry> exercises) {
		for (int position = 0; position < exercises.size(); position++) {
			Workout.Entry entry = exercises.get(position);
			long entryId = jdbc.sql("""
					INSERT INTO workout_exercises
					    (workout_id, exercise_id, exercise_name_snapshot, position)
					SELECT id, :exercise, :name, :position FROM workouts
					WHERE owner_id = :owner AND id = :id
					RETURNING id
					""").param("owner", owner).param("id", id).param("exercise", entry.exerciseId())
					.param("name", entry.exerciseName()).param("position", position)
					.query(Long.class).single();
			insertSets(entryId, entry.sets());
		}
	}

	private void insertSets(long entryId, List<WorkoutSet> sets) {
		for (int position = 0; position < sets.size(); position++) {
			WorkoutSet set = sets.get(position);
			jdbc.sql("""
					INSERT INTO workout_sets (workout_exercise_id, position, reps, weight_kg)
					VALUES (:exercise, :position, :reps, :weight)
					""").param("exercise", entryId).param("position", position)
					.param("reps", set.reps()).param("weight", set.weightKg()).update();
		}
	}

	private JdbcClient.StatementSpec filtered(String sql, long owner, LocalDate from, LocalDate to) {
		return jdbc.sql(sql).param("owner", owner).param("from", from).param("to", to);
	}

	private List<Workout> withEntries(long owner, List<Header> headers) {
		if (headers.isEmpty()) {
			return List.of();
		}
		var ids = headers.stream().map(Header::id).toList();
		var rows = jdbc.sql("""
				SELECT e.workout_id, e.id AS entry_id, e.exercise_id, e.exercise_name_snapshot,
				       s.reps, s.weight_kg
				FROM workout_exercises e
				JOIN workouts w ON w.id = e.workout_id
				JOIN workout_sets s ON s.workout_exercise_id = e.id
				WHERE w.owner_id = :owner AND e.workout_id IN (:ids)
				ORDER BY e.workout_id, e.position, s.position
				""").param("owner", owner).param("ids", ids)
				.query((row, index) -> new SetRow(row.getLong("workout_id"), row.getLong("entry_id"),
						row.getLong("exercise_id"), row.getString("exercise_name_snapshot"),
						new WorkoutSet(row.getInt("reps"), row.getBigDecimal("weight_kg"))))
				.list();
		var entries = new HashMap<Long, Map<Long, StoredExercise>>();
		for (SetRow row : rows) {
			var workout = entries.computeIfAbsent(row.workoutId(), ignored -> new LinkedHashMap<>());
			var entry = workout.computeIfAbsent(row.entryId(),
					ignored -> new StoredExercise(row.exerciseId(), row.name(), new ArrayList<>()));
			entry.sets().add(row.set());
		}
		return headers.stream().map(header -> header.workout(entries
				.getOrDefault(header.id(), Map.of()).values().stream()
				.map(StoredExercise::snapshot)
				.toList())).toList();
	}

	record Header(long id, LocalDate performedOn, String notes, OffsetDateTime createdAt) {

		Workout workout(List<Workout.Entry> exercises) {
			return new Workout(id, performedOn, notes, createdAt, exercises);
		}
	}

	private record SetRow(long workoutId, long entryId, long exerciseId, String name, WorkoutSet set) {
	}

	private record StoredExercise(long id, String name, List<WorkoutSet> sets) {

		Workout.Entry snapshot() {
			return new Workout.Entry(id, name, List.copyOf(sets));
		}
	}
}

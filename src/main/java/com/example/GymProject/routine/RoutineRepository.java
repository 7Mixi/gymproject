package com.example.GymProject.routine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class RoutineRepository {

	private final JdbcClient jdbc;

	RoutineRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	RoutinePage list(long owner, int page, int size) {
		long total = jdbc.sql("SELECT count(*) FROM routines WHERE owner_id = :owner")
				.param("owner", owner).query(Long.class).single();
		var headers = jdbc.sql("""
				SELECT id, name, notes FROM routines WHERE owner_id = :owner
				ORDER BY id DESC LIMIT :size OFFSET :offset
				""").param("owner", owner).param("size", size).param("offset", (long) page * size)
				.query(Header.class).list();
		return new RoutinePage(withEntries(owner, headers), page, size, total, Math.ceilDiv(total, size));
	}

	Optional<Routine> find(long owner, long id, boolean lock) {
		String query = "SELECT id, name, notes FROM routines WHERE owner_id = :owner AND id = :id";
		var header = jdbc.sql(lock ? query + " FOR UPDATE" : query)
				.param("owner", owner).param("id", id).query(Header.class).optional();
		return header.map(result -> withEntries(owner, List.of(result)).getFirst());
	}

	long insert(long owner, RoutineRequest request) {
		return jdbc.sql("""
				INSERT INTO routines (owner_id, name, notes) VALUES (:owner, :name, :notes) RETURNING id
				""").param("owner", owner).param("name", request.name()).param("notes", request.notes())
				.query(Long.class).single();
	}

	void update(long owner, long id, RoutineRequest request) {
		jdbc.sql("""
				UPDATE routines SET name = :name, notes = :notes WHERE owner_id = :owner AND id = :id
				""").param("owner", owner).param("id", id).param("name", request.name())
				.param("notes", request.notes()).update();
	}

	void clearEntries(long owner, long id) {
		jdbc.sql("""
				DELETE FROM routine_entries
				USING routines
				WHERE routine_entries.routine_id = routines.id
				  AND routines.owner_id = :owner AND routines.id = :id
				""").param("owner", owner).param("id", id).update();
	}

	void insertEntries(long owner, long id, List<RoutineEntry> entries) {
		for (int position = 0; position < entries.size(); position++) {
			RoutineEntry entry = entries.get(position);
			jdbc.sql("""
					INSERT INTO routine_entries
					    (routine_id, exercise_id, position, target_sets, target_reps)
					SELECT id, :exercise, :position, :sets, :reps FROM routines
					WHERE owner_id = :owner AND id = :routine
					""").param("owner", owner).param("routine", id)
					.param("exercise", entry.exerciseId()).param("position", position)
					.param("sets", entry.targetSets()).param("reps", entry.targetReps()).update();
		}
	}

	boolean delete(long owner, long id) {
		return jdbc.sql("DELETE FROM routines WHERE owner_id = :owner AND id = :id")
				.param("owner", owner).param("id", id).update() == 1;
	}

	private List<Routine> withEntries(long owner, List<Header> headers) {
		if (headers.isEmpty()) {
			return List.of();
		}
		var ids = headers.stream().map(Header::id).toList();
		var entries = new HashMap<Long, List<RoutineEntry>>();
		var stored = jdbc.sql("""
				SELECT e.routine_id, e.exercise_id, e.target_sets, e.target_reps
				FROM routine_entries e JOIN routines r ON r.id = e.routine_id
				WHERE r.owner_id = :owner AND e.routine_id IN (:ids)
				ORDER BY e.routine_id, e.position
				""").param("owner", owner).param("ids", ids)
				.query((row, index) -> new StoredEntry(row.getLong("routine_id"),
						new RoutineEntry(row.getLong("exercise_id"), row.getInt("target_sets"),
								row.getInt("target_reps")))).list();
		for (StoredEntry row : stored) {
			entries.computeIfAbsent(row.routineId(), ignored -> new ArrayList<>()).add(row.entry());
		}
		return headers.stream().map(h -> new Routine(h.id, h.name, h.notes,
				List.copyOf(entries.getOrDefault(h.id, List.of())))).toList();
	}

	private record Header(long id, String name, String notes) {
	}

	private record StoredEntry(long routineId, RoutineEntry entry) {
	}
}

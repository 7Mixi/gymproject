package com.example.GymProject.workout;

import static com.example.GymProject.support.JdbcTestSupport.row;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import com.example.GymProject.support.JdbcTestSupport;
import org.junit.jupiter.api.Test;

class WorkoutRepositoryTest {

	private static final LocalDate DAY = LocalDate.of(2026, 10, 20);
	private static final OffsetDateTime CREATED = OffsetDateTime.parse("2026-10-20T12:00:00Z");

	@Test
	void mapsSnapshotsAndOrderedSetsAcrossMultipleExercises() throws SQLException {
		var jdbc = new JdbcTestSupport();
		jdbc.query(row("count", 2L));
		jdbc.query(header(9), header(8));
		jdbc.query(set(9, 20, 7, "Historical row", 8, "12.25"),
				set(9, 20, 7, "Historical row", 10, "0.00"),
				set(9, 21, 6, "Squat", 3, "50.00"));

		var page = new WorkoutRepository(jdbc.client()).list(5, DAY, DAY, 1, 2);

		assertThat(page.totalElements()).isEqualTo(2);
		assertThat(page.totalPages()).isEqualTo(1);
		assertThat(page.content()).hasSize(2);
		assertThat(page.content().getFirst()).isEqualTo(new Workout(9, DAY, null, CREATED,
				List.of(new Workout.Entry(7, "Historical row",
						List.of(new WorkoutSet(8, new BigDecimal("12.25")),
								new WorkoutSet(10, new BigDecimal("0.00")))),
						new Workout.Entry(6, "Squat",
								List.of(new WorkoutSet(3, new BigDecimal("50.00")))))));
		assertThat(page.content().get(1).exercises()).isEmpty();
		assertThat(jdbc.statements().get(1).sql()).contains("ORDER BY performed_on DESC, id DESC");
		assertThat(jdbc.statements().get(1).parameters()).containsEntry(1, 5L)
				.containsEntry(2, DAY).containsEntry(3, DAY).containsEntry(6, 2).containsEntry(7, 2L);
		assertThat(jdbc.statements().get(2).sql()).contains("w.owner_id = ?")
				.contains("ORDER BY e.workout_id, e.position, s.position");
	}

	@Test
	void emptyPageHandlesAbsentDateFiltersAndDoesNotReadSets() throws SQLException {
		var jdbc = new JdbcTestSupport();
		jdbc.query(row("count", 0L));
		jdbc.query();

		var page = new WorkoutRepository(jdbc.client()).list(5, null, null, 0, 20);
		assertThat(page.content()).isEmpty();
		assertThat(jdbc.statements()).hasSize(2);
		assertThat(jdbc.statements().getFirst().parameters()).containsEntry(1, 5L)
				.containsEntry(2, null).containsEntry(4, null);
	}

	@Test
	void scopesReadsToTheOwnerAndLocksTheReplacementSnapshot() throws SQLException {
		var jdbc = new JdbcTestSupport();
		var repository = new WorkoutRepository(jdbc.client());
		jdbc.query(header(9));
		jdbc.query(set(9, 20, 7, "Row", 8, "12.25"));
		jdbc.query();

		var workout = repository.find(5, 9, true).orElseThrow();
		assertThat(workout.createdAt()).isEqualTo(CREATED);
		assertThat(workout.exercises().getFirst().exerciseName()).isEqualTo("Row");
		assertThat(repository.find(6, 9, false)).isEmpty();
		assertThat(jdbc.statements().getFirst().sql()).contains("FOR UPDATE");
		assertThat(jdbc.statements().getFirst().parameters()).containsEntry(1, 5L).containsEntry(2, 9L);
		assertThat(jdbc.statements().get(2).sql()).doesNotContain("FOR UPDATE");
		assertThat(jdbc.statements().get(2).parameters()).containsEntry(1, 6L).containsEntry(2, 9L);
	}

	@Test
	void storesSnapshotNamesAndZeroWeightsAndPositionsWithinOwnedAggregate() throws SQLException {
		var jdbc = new JdbcTestSupport();
		var repository = new WorkoutRepository(jdbc.client());
		var request = new WorkoutRequest(DAY, null, List.of());
		jdbc.query(header(9));
		jdbc.query(row("id", 20L));
		jdbc.update(1);
		jdbc.update(1);
		jdbc.query(row("id", 21L));
		jdbc.update(1);
		var rows = List.of(new Workout.Entry(7, "Historical row",
				List.of(new WorkoutSet(8, new BigDecimal("12.25")),
						new WorkoutSet(10, new BigDecimal("0.00")))),
				new Workout.Entry(6, "Squat", List.of(new WorkoutSet(3, new BigDecimal("50.00")))));

		assertThat(repository.insert(5, request).workout(rows))
				.isEqualTo(new Workout(9, DAY, null, CREATED, rows));
		repository.insertEntries(5, 9, rows);
		assertThat(jdbc.statements().get(1).parameters()).containsEntry(1, 7L)
				.containsEntry(2, "Historical row").containsEntry(3, 0)
				.containsEntry(4, 5L).containsEntry(5, 9L);
		assertThat(jdbc.statements().get(2).parameters()).containsEntry(1, 20L)
				.containsEntry(2, 0).containsEntry(3, 8).containsEntry(4, new BigDecimal("12.25"));
		assertThat(jdbc.statements().get(3).parameters()).containsEntry(2, 1)
				.containsEntry(4, new BigDecimal("0.00"));
		assertThat(jdbc.statements().get(4).parameters()).containsEntry(3, 1).containsEntry(2, "Squat");
	}

	@Test
	void replacesAndDeletesOnlyTheSpecifiedOwnersWorkout() throws SQLException {
		var jdbc = new JdbcTestSupport();
		var repository = new WorkoutRepository(jdbc.client());
		jdbc.update(1);
		jdbc.update(2);
		jdbc.update(1);
		jdbc.update(0);

		repository.replace(5, 9, new WorkoutRequest(DAY, "Changed", List.of()));
		assertThat(repository.delete(5, 9)).isTrue();
		assertThat(repository.delete(6, 9)).isFalse();
		assertThat(jdbc.statements().getFirst().parameters()).containsEntry(1, DAY)
				.containsEntry(2, "Changed").containsEntry(3, 5L).containsEntry(4, 9L);
		assertThat(jdbc.statements().get(1).parameters()).containsEntry(1, 5L).containsEntry(2, 9L);
		assertThat(jdbc.statements().get(2).parameters()).containsEntry(1, 5L).containsEntry(2, 9L);
		assertThat(jdbc.statements().get(3).parameters()).containsEntry(1, 6L).containsEntry(2, 9L);
	}

	private static Map<String, Object> header(long id) {
		return row("id", id, "performed_on", DAY, "notes", null, "created_at", CREATED);
	}

	private static Map<String, Object> set(long workout, long entry, long exercise, String name,
			int reps, String weight) {
		return row("workout_id", workout, "entry_id", entry, "exercise_id", exercise,
				"exercise_name_snapshot", name, "reps", reps, "weight_kg", new BigDecimal(weight));
	}
}

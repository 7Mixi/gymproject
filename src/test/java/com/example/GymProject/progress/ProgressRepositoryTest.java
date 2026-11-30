package com.example.GymProject.progress;

import static com.example.GymProject.support.JdbcTestSupport.row;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;

import com.example.GymProject.support.JdbcTestSupport;
import org.junit.jupiter.api.Test;

class ProgressRepositoryTest {

	@Test
	void mapsExactDecimalWeightsAndBindsOwnerExerciseAndInclusiveDates() throws SQLException {
		var jdbc = new JdbcTestSupport();
		jdbc.query(row("workout_id", 3L, "weight_kg", new BigDecimal("52.50"), "reps", 8),
				row("workout_id", 3L, "weight_kg", new BigDecimal("0.00"), "reps", 10));
		var from = LocalDate.of(2026, 10, 19);
		var to = LocalDate.of(2026, 10, 20);

		assertThat(new ProgressRepository(jdbc.client()).findSets(5, 7, from, to))
				.containsExactly(new LoggedSet(3, new BigDecimal("52.50"), 8),
						new LoggedSet(3, new BigDecimal("0.00"), 10));
		assertThat(jdbc.statements().getFirst().sql()).contains("w.owner_id = ?")
				.contains("e.exercise_id = ?").contains("BETWEEN ? AND ?");
		assertThat(jdbc.statements().getFirst().parameters()).containsEntry(1, 5L).containsEntry(2, 7L)
				.containsEntry(3, from).containsEntry(4, to);
	}

	@Test
	void returnsAnEmptyListWhenNoSetsMatch() throws SQLException {
		var jdbc = new JdbcTestSupport();
		jdbc.query();
		assertThat(new ProgressRepository(jdbc.client()).findSets(5, 7,
				LocalDate.of(2026, 10, 19), LocalDate.of(2026, 10, 20))).isEmpty();
	}
}

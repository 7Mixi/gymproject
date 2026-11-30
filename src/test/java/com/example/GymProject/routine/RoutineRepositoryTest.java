package com.example.GymProject.routine;

import static com.example.GymProject.support.JdbcTestSupport.row;
import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.util.List;

import com.example.GymProject.support.JdbcTestSupport;
import org.junit.jupiter.api.Test;

class RoutineRepositoryTest {

	@Test
	void pagesOnlyTheOwnerAndAssemblesOrderedEntries() throws SQLException {
		var jdbc = new JdbcTestSupport();
		jdbc.query(row("count", 4L));
		jdbc.query(row("id", 9L, "name", "Day B", "notes", null),
				row("id", 8L, "name", "Day A", "notes", "Template"));
		jdbc.query(row("routine_id", 9L, "exercise_id", 7L, "target_sets", 3, "target_reps", 8),
				row("routine_id", 9L, "exercise_id", 6L, "target_sets", 2, "target_reps", 10));

		var page = new RoutineRepository(jdbc.client()).list(5, 1, 2);

		assertThat(page.totalPages()).isEqualTo(2);
		assertThat(page.content()).containsExactly(
				new Routine(9, "Day B", null,
						List.of(new RoutineEntry(7, 3, 8), new RoutineEntry(6, 2, 10))),
				new Routine(8, "Day A", "Template", List.of()));
		assertThat(jdbc.statements()).allSatisfy(statement ->
				assertThat(statement.parameters()).containsEntry(1, 5L));
		assertThat(jdbc.statements().get(1).sql()).contains("ORDER BY id DESC");
		assertThat(jdbc.statements().get(1).parameters()).containsEntry(2, 2).containsEntry(3, 2L);
		assertThat(jdbc.statements().get(2).sql()).contains("ORDER BY e.routine_id, e.position");
	}

	@Test
	void emptyPageDoesNotQueryChildRows() throws SQLException {
		var jdbc = new JdbcTestSupport();
		jdbc.query(row("count", 0L));
		jdbc.query();
		assertThat(new RoutineRepository(jdbc.client()).list(5, 0, 20).content()).isEmpty();
		assertThat(jdbc.statements()).hasSize(2);
	}

	@Test
	void locksAnOwnedRoutineWhenReplacingAndHandlesMissingOwnership() throws SQLException {
		var jdbc = new JdbcTestSupport();
		var repository = new RoutineRepository(jdbc.client());
		jdbc.query(row("id", 9L, "name", "Day A", "notes", null));
		jdbc.query(row("routine_id", 9L, "exercise_id", 7L, "target_sets", 3, "target_reps", 8));
		jdbc.query();

		assertThat(repository.find(5, 9, true))
				.contains(new Routine(9, "Day A", null, List.of(new RoutineEntry(7, 3, 8))));
		assertThat(repository.find(6, 9, false)).isEmpty();
		assertThat(jdbc.statements().getFirst().sql()).contains("FOR UPDATE");
		assertThat(jdbc.statements().getFirst().parameters()).containsEntry(1, 5L).containsEntry(2, 9L);
		assertThat(jdbc.statements().get(2).sql()).doesNotContain("FOR UPDATE");
		assertThat(jdbc.statements().get(2).parameters()).containsEntry(1, 6L).containsEntry(2, 9L);
	}

	@Test
	void writesAggregateChildrenWithTheirPositionsAndScopesMutationsToTheOwner() throws SQLException {
		var jdbc = new JdbcTestSupport();
		var repository = new RoutineRepository(jdbc.client());
		var entries = List.of(new RoutineEntry(7, 3, 8), new RoutineEntry(6, 2, 10));
		var request = new RoutineRequest("Day A", null, entries);
		jdbc.query(row("id", 9L));
		jdbc.update(1);
		jdbc.update(2);
		jdbc.update(1);
		jdbc.update(1);
		jdbc.update(1);
		jdbc.update(0);

		assertThat(repository.insert(5, request)).isEqualTo(9);
		repository.update(5, 9, request);
		repository.clearEntries(5, 9);
		repository.insertEntries(5, 9, entries);
		assertThat(repository.delete(5, 9)).isTrue();
		assertThat(repository.delete(6, 9)).isFalse();
		assertThat(jdbc.statements().get(1).parameters()).containsEntry(1, "Day A")
				.containsEntry(3, 5L).containsEntry(4, 9L);
		assertThat(jdbc.statements().get(2).parameters()).containsEntry(1, 5L).containsEntry(2, 9L);
		assertThat(jdbc.statements().get(3).parameters()).containsEntry(1, 7L).containsEntry(2, 0)
				.containsEntry(3, 3).containsEntry(4, 8).containsEntry(5, 5L).containsEntry(6, 9L);
		assertThat(jdbc.statements().get(4).parameters()).containsEntry(1, 6L).containsEntry(2, 1);
	}
}

package com.example.GymProject.exercise;

import static com.example.GymProject.support.JdbcTestSupport.row;
import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.util.Map;

import com.example.GymProject.support.JdbcTestSupport;
import org.junit.jupiter.api.Test;

class ExerciseRepositoryTest {

	@Test
	void searchMapsThePageAndUsesAllFiltersWithALongOffset() throws SQLException {
		var jdbc = new JdbcTestSupport();
		jdbc.query(row("count", 23L));
		jdbc.query(exercise(true));

		var page = new ExerciseRepository(jdbc.client()).search("Row", "Back", "Cable", 2, 10, true);

		assertThat(page.content()).containsExactly(new Exercise(7, "Row", "Back", "Cable", true));
		assertThat(page.totalElements()).isEqualTo(23);
		assertThat(page.totalPages()).isEqualTo(3);
		assertThat(page.page()).isEqualTo(2);
		assertThat(page.size()).isEqualTo(10);
		assertThat(jdbc.statements().get(1).sql()).contains("ORDER BY name, id");
		assertThat(jdbc.statements().get(1).parameters()).containsEntry(1, true)
				.containsEntry(2, "Row").containsEntry(4, "Back").containsEntry(6, "Cable")
				.containsEntry(8, 10).containsEntry(9, 20L);
	}

	@Test
	void findsAndUpdatesArchivedExerciseWithoutUnarchivingIt() throws SQLException {
		var jdbc = new JdbcTestSupport();
		var repository = new ExerciseRepository(jdbc.client());
		jdbc.query(exercise(true));
		jdbc.query(exercise(true));

		assertThat(repository.find(7)).contains(new Exercise(7, "Row", "Back", "Cable", true));
		assertThat(repository.update(7, new ExerciseRequest("Row", "Back", "Cable")))
				.contains(new Exercise(7, "Row", "Back", "Cable", true));
		assertThat(jdbc.statements().get(1).sql()).doesNotContain("archived =");
		assertThat(jdbc.statements().get(1).parameters()).containsEntry(4, 7L);
	}

	@Test
	void insertsAndReturnsTheNewExercise() throws SQLException {
		var jdbc = new JdbcTestSupport();
		jdbc.query(exercise(false));
		var actual = new ExerciseRepository(jdbc.client()).insert(new ExerciseRequest("Row", "Back", "Cable"));
		assertThat(actual).isEqualTo(new Exercise(7, "Row", "Back", "Cable", false));
		assertThat(jdbc.statements().getFirst().parameters())
				.containsEntry(1, "Row").containsEntry(2, "Back").containsEntry(3, "Cable");
	}

	@Test
	void distinguishesMissingRowsFromAnIdempotentArchive() throws SQLException {
		var jdbc = new JdbcTestSupport();
		var repository = new ExerciseRepository(jdbc.client());
		jdbc.query();
		jdbc.query();
		jdbc.update(1);
		jdbc.update(0);

		assertThat(repository.find(9)).isEmpty();
		assertThat(repository.update(9, new ExerciseRequest("Row", "Back", "Cable"))).isEmpty();
		assertThat(repository.archive(7)).isTrue();
		assertThat(repository.archive(9)).isFalse();
	}

	private static Map<String, Object> exercise(boolean archived) {
		return row("id", 7L, "name", "Row", "muscle_group", "Back", "equipment", "Cable", "archived", archived);
	}
}

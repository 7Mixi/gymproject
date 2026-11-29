package com.example.GymProject.exercise;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ExerciseRepository {

	private static final String COLUMNS = "id, name, muscle_group, equipment, archived";
	private static final String FILTERS = """
			 FROM exercises
			 WHERE (:includeArchived OR NOT archived)
			   AND (:name = '' OR strpos(lower(name), lower(:name)) > 0)
			   AND (:muscleGroup = '' OR muscle_group = :muscleGroup)
			   AND (:equipment = '' OR equipment = :equipment)
			""";

	private final JdbcClient jdbc;

	ExerciseRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	ExercisePage search(String name, String muscleGroup, String equipment, int page, int size,
			boolean includeArchived) {
		var params = Map.of("name", name, "muscleGroup", muscleGroup,
				"equipment", equipment, "includeArchived", includeArchived);
		long total = jdbc.sql("SELECT count(*)" + FILTERS).params(params).query(Long.class).single();
		String query = "SELECT " + COLUMNS + FILTERS + " ORDER BY name, id LIMIT :size OFFSET :offset";
		var exercises = jdbc.sql(query)
				.params(params).param("size", size).param("offset", (long) page * size)
				.query((row, index) -> exercise(row)).list();
		return new ExercisePage(exercises, page, size, total, Math.ceilDiv(total, size));
	}

	Optional<Exercise> find(long id) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM exercises WHERE id = :id")
				.param("id", id).query((row, index) -> exercise(row)).optional();
	}

	Exercise insert(ExerciseRequest details) {
		return details(jdbc.sql("""
				INSERT INTO exercises (name, muscle_group, equipment)
				VALUES (:name, :muscleGroup, :equipment)
				RETURNING
				""" + COLUMNS), details).query((row, index) -> exercise(row)).single();
	}

	Optional<Exercise> update(long id, ExerciseRequest details) {
		return details(jdbc.sql("""
				UPDATE exercises SET name = :name, muscle_group = :muscleGroup, equipment = :equipment
				WHERE id = :id
				RETURNING
				""" + COLUMNS), details)
				.param("id", id).query((row, index) -> exercise(row)).optional();
	}

	boolean archive(long id) {
		return jdbc.sql("UPDATE exercises SET archived = TRUE WHERE id = :id")
				.param("id", id).update() == 1;
	}

	private static JdbcClient.StatementSpec details(JdbcClient.StatementSpec sql, ExerciseRequest details) {
		return sql.param("name", details.name()).param("muscleGroup", details.muscleGroup())
				.param("equipment", details.equipment());
	}

	private static Exercise exercise(ResultSet row) throws SQLException {
		return new Exercise(row.getLong("id"), row.getString("name"), row.getString("muscle_group"),
				row.getString("equipment"), row.getBoolean("archived"));
	}
}

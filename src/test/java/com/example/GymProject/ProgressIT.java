package com.example.GymProject;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import com.example.GymProject.account.AccountPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ProgressIT {

	private final MockMvc mvc;
	private final JdbcClient jdbc;
	private final UserDetailsService accounts;
	private AccountPrincipal owner;
	private long exercise;
	private String url;

	@Autowired
	ProgressIT(WebApplicationContext context, JdbcClient jdbc, UserDetailsService accounts) {
		mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		this.jdbc = jdbc;
		this.accounts = accounts;
	}

	@BeforeEach
	void prepareOwnerAndExercise() {
		owner = account("USER");
		exercise = jdbc.sql("""
				INSERT INTO exercises (name, muscle_group, equipment)
				VALUES ('Bench press', 'Chest', 'Barbell') RETURNING id
				""").query(Long.class).single();
		url = "/api/progress/exercises/" + exercise;
	}

	@Test
	void calculatesInclusiveOwnerScopedProgressIncludingArchivedExercises() throws Exception {
		long first = workout(owner, "2026-10-19", "50.00", 10);
		jdbc.sql("""
				INSERT INTO workout_sets (workout_exercise_id, position, reps, weight_kg)
				SELECT id, 1, 10, 50.00 FROM workout_exercises WHERE workout_id = :id
				""").param("id", first).update();
		workout(owner, "2026-10-20", "52.50", 8);
		workout(owner, "2026-10-21", "1000.00", 100);
		var other = account("USER");
		workout(other, "2026-10-20", "999.00", 100);
		long otherExercise = jdbc.sql("""
				INSERT INTO exercises (name, muscle_group, equipment)
				VALUES ('Squat', 'Legs', 'Barbell') RETURNING id
				""").query(Long.class).single();
		workout(owner, "2026-10-20", "1000.00", 100, otherExercise);
		jdbc.sql("UPDATE exercises SET archived = TRUE WHERE id = :id").param("id", exercise).update();

		mvc.perform(summary(owner))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.exerciseId").value(exercise))
				.andExpect(jsonPath("$.from").value("2026-10-19"))
				.andExpect(jsonPath("$.to").value("2026-10-20"))
				.andExpect(jsonPath("$.workoutCount").value(2))
				.andExpect(jsonPath("$.totalVolume").value(1420.00))
				.andExpect(jsonPath("$.maxWeightKg").value(52.50));
		mvc.perform(summary(other))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.workoutCount").value(1))
				.andExpect(jsonPath("$.totalVolume").value(99900.00));
		mvc.perform(summary(account("ADMIN")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.workoutCount").value(0))
				.andExpect(jsonPath("$.totalVolume").value(0))
				.andExpect(jsonPath("$.maxWeightKg").isEmpty());
	}

	@Test
	void reflectsWorkoutEditsAndDeletionsImmediately() throws Exception {
		long id = workout(owner, "2026-10-20", "52.50", 8);
		String body = "{\"performedOn\":\"2026-10-20\",\"exercises\":[{\"exerciseId\":" + exercise
				+ ",\"sets\":[{\"reps\":10,\"weightKg\":30}]}]}";
		mvc.perform(put("/api/workouts/" + id).with(user(owner)).with(csrf())
				.contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
		mvc.perform(summary(owner))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.workoutCount").value(1))
				.andExpect(jsonPath("$.totalVolume").value(300.00))
				.andExpect(jsonPath("$.maxWeightKg").value(30.00));
		mvc.perform(delete("/api/workouts/" + id).with(user(owner)).with(csrf()))
				.andExpect(status().isNoContent());
		mvc.perform(summary(owner))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.workoutCount").value(0))
				.andExpect(jsonPath("$.totalVolume").value(0))
				.andExpect(jsonPath("$.maxWeightKg").isEmpty());
	}

	@Test
	void validatesDatesAndCatalogueReferencesAndRequiresAuthentication() throws Exception {
		mvc.perform(get(url).param("from", "2026-10-19").param("to", "2026-10-20"))
				.andExpect(status().isUnauthorized());
		mvc.perform(get(url).with(user(owner)).param("from", "2026-10-19"))
				.andExpect(status().isBadRequest());
		mvc.perform(get(url).with(user(owner)).param("from", "2026-10-21").param("to", "2026-10-20"))
				.andExpect(status().isBadRequest());
		mvc.perform(get(url).with(user(owner)).param("from", "invalid").param("to", "2026-10-20"))
				.andExpect(status().isBadRequest());
		mvc.perform(get("/api/progress/exercises/" + Long.MAX_VALUE).with(user(owner))
				.param("from", "2026-10-19").param("to", "2026-10-20"))
				.andExpect(status().isNotFound());
	}

	private MockHttpServletRequestBuilder summary(AccountPrincipal principal) {
		return get(url).with(user(principal)).param("from", "2026-10-19").param("to", "2026-10-20");
	}

	private AccountPrincipal account(String role) {
		String name = "progress_" + UUID.randomUUID().toString().replace("-", "");
		jdbc.sql("INSERT INTO accounts (username, password_hash, role) VALUES (:name, 'unused', :role)")
				.param("name", name).param("role", role).update();
		return (AccountPrincipal) accounts.loadUserByUsername(name);
	}

	private long workout(AccountPrincipal principal, String date, String weight, int reps) {
		return workout(principal, date, weight, reps, exercise);
	}

	private long workout(AccountPrincipal principal, String date, String weight, int reps, long exerciseId) {
		long workout = jdbc.sql("""
				INSERT INTO workouts (owner_id, performed_on)
				VALUES (:owner, CAST(:date AS DATE)) RETURNING id
				""").param("owner", principal.account().id()).param("date", date)
				.query(Long.class).single();
		long entry = jdbc.sql("""
				INSERT INTO workout_exercises
				    (workout_id, exercise_id, exercise_name_snapshot, position)
				VALUES (:workout, :exercise, 'Bench press', 0) RETURNING id
				""").param("workout", workout).param("exercise", exerciseId).query(Long.class).single();
		jdbc.sql("""
				INSERT INTO workout_sets (workout_exercise_id, position, reps, weight_kg)
				VALUES (:entry, 0, :reps, CAST(:weight AS NUMERIC))
				""").param("entry", entry).param("reps", reps).param("weight", weight).update();
		return workout;
	}
}

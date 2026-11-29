package com.example.GymProject;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.StringJoiner;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class WorkoutIT {

	private static final String URL = "/api/workouts";
	private static final String DAY = "2026-10-20";
	private final MockMvc mvc;
	private final JdbcClient jdbc;
	private final UserDetailsService accounts;
	private long row;
	private long press;

	@Autowired
	WorkoutIT(WebApplicationContext context, JdbcClient jdbc, UserDetailsService accounts) {
		this.mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		this.jdbc = jdbc;
		this.accounts = accounts;
	}

	@BeforeEach
	void exercises() {
		row = exercise("Row");
		press = exercise("Press");
	}

	@Test
	void pagesTheOwnersWorkoutsAndDeniesCrossAccountAccess() throws Exception {
		var owner = account("workout_owner", "USER");
		var other = account("workout_other", "USER");
		var admin = account("workout_admin", "ADMIN");
		String older = create(owner, body("2026-10-19", row));
		create(owner, body(DAY, row));
		String newest = create(owner, body(DAY, press, row));
		create(other, body(DAY, row));

		mvc.perform(get(URL)).andExpect(status().isUnauthorized());
		mvc.perform(get(URL).with(user(owner)).param("size", "1").param("from", DAY).param("to", DAY))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(2))
				.andExpect(jsonPath("$.totalPages").value(2))
				.andExpect(jsonPath("$.content[0].exercises[0].exerciseId").value(press));
		mvc.perform(get(URL).with(user(owner)).param("size", "1").param("page", "1")
				.param("from", DAY).param("to", DAY))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].exercises[0].exerciseId").value(row));
		mvc.perform(get(newest).with(user(owner)))
				.andExpect(jsonPath("$.exercises[0].exerciseId").value(press))
				.andExpect(jsonPath("$.exercises[1].exerciseId").value(row))
				.andExpect(jsonPath("$.exercises[0].sets[0].weightKg").value(12.25))
				.andExpect(jsonPath("$.exercises[0].sets[1].weightKg").value(0))
				.andExpect(jsonPath("$.exercises[0].sets[1].reps").value(8));
		for (UserDetails outsider : new UserDetails[] {other, admin}) {
			mvc.perform(get(newest).with(user(outsider))).andExpect(status().isNotFound());
			mvc.perform(put(newest).with(user(outsider)).with(csrf())
					.contentType(MediaType.APPLICATION_JSON).content(body(DAY, row)))
					.andExpect(status().isNotFound());
			mvc.perform(delete(newest).with(user(outsider)).with(csrf()))
					.andExpect(status().isNotFound());
		}
		mvc.perform(delete(older).with(user(owner)).with(csrf())).andExpect(status().isNoContent());
		mvc.perform(get(older).with(user(owner))).andExpect(status().isNotFound());
	}

	@Test
	void keepsExerciseNamesAndWorkoutHistoryWhenTemplatesAndCatalogueChange() throws Exception {
		var owner = account("history_owner", "USER");
		String routine = "{\"name\":\"Template\",\"exercises\":[{\"exerciseId\":" + row
				+ ",\"targetSets\":3,\"targetReps\":8}]}";
		var template = post("/api/routines").with(user(owner)).with(csrf())
				.contentType(MediaType.APPLICATION_JSON).content(routine);
		String routineUrl = mvc.perform(template).andExpect(status().isCreated())
				.andReturn().getResponse().getHeader("Location");
		String workout = create(owner, body(DAY, row));
		mvc.perform(put(routineUrl).with(user(owner)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content(routine.replace("Template", "Updated"))).andExpect(status().isOk());
		mvc.perform(delete(routineUrl).with(user(owner)).with(csrf())).andExpect(status().isNoContent());
		jdbc.sql("UPDATE exercises SET name = 'Renamed', archived = TRUE WHERE id = :id")
				.param("id", row).update();
		mvc.perform(get(workout).with(user(owner)))
				.andExpect(jsonPath("$.exercises[0].exerciseName").value("Row"));
		mvc.perform(put(workout).with(user(owner)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content(body(DAY, row, press))).andExpect(status().isOk())
				.andExpect(jsonPath("$.exercises[0].exerciseName").value("Row"))
				.andExpect(jsonPath("$.exercises[1].exerciseName").value("Press"));
		mvc.perform(write(owner, body(DAY, row))).andExpect(status().isBadRequest());
		long archived = exercise("Archived exercise");
		jdbc.sql("UPDATE exercises SET archived = TRUE WHERE id = :id").param("id", archived).update();
		mvc.perform(put(workout).with(user(owner)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content(body(DAY, row, press, archived))).andExpect(status().isBadRequest());
		mvc.perform(get(workout).with(user(owner)))
				.andExpect(jsonPath("$.exercises.length()").value(2))
				.andExpect(jsonPath("$.exercises[0].exerciseName").value("Row"));
	}

	@Test
	void rejectsInvalidSetsDatesAndOwnershipBeforeAnythingIsSaved() throws Exception {
		var owner = account("validation_workout", "USER");
		mvc.perform(post(URL).with(user(owner)).contentType(MediaType.APPLICATION_JSON)
				.content(body(DAY, row))).andExpect(status().isForbidden());
		mvc.perform(write(owner, body(DAY, row, row))).andExpect(status().isBadRequest());
		mvc.perform(write(owner, body(LocalDate.now(ZoneOffset.UTC).plusDays(1).toString(), row)))
				.andExpect(status().isBadRequest());
		for (String invalid : new String[] {"1000.01", "-0.01", "12.251"}) {
			mvc.perform(write(owner, body(DAY, row).replace("12.25", invalid)))
					.andExpect(status().isBadRequest());
		}
		mvc.perform(write(owner, body(DAY, row).replace("\"reps\":8", "\"reps\":0")))
				.andExpect(status().isBadRequest());
		mvc.perform(write(owner, body(DAY, row).replace("\"performedOn\"", "\"ownerId\":1,\"performedOn\"")))
				.andExpect(status().isBadRequest());
		mvc.perform(get(URL).with(user(owner)).param("from", DAY).param("to", "2026-10-19"))
				.andExpect(status().isBadRequest());
		mvc.perform(get(URL).with(user(owner)).param("size", "101")).andExpect(status().isBadRequest());
		mvc.perform(get(URL).with(user(owner)).param("page", "-1")).andExpect(status().isBadRequest());
		mvc.perform(get(URL).with(user(owner))).andExpect(jsonPath("$.content").isEmpty());
	}

	@Test
	void rollsBackACreateAndAReplacementWhenDatabaseRejectsASet() throws Exception {
		var owner = account("rollback_workout", "USER");
		String original = create(owner, body(DAY, row));
		String failing = body(DAY, press).replace("\"reps\":8", "\"reps\":17");
		jdbc.sql("ALTER TABLE workout_sets ADD CONSTRAINT reject_test_workout_reps CHECK (reps <> 17)")
				.update();
		try {
			assertThatThrownBy(() -> mvc.perform(write(owner, failing)))
					.hasCauseInstanceOf(DataIntegrityViolationException.class);
			var put = put(original).with(user(owner)).with(csrf()).contentType(MediaType.APPLICATION_JSON);
			assertThatThrownBy(() -> mvc.perform(put.content(failing)))
					.hasCauseInstanceOf(DataIntegrityViolationException.class);
		}
		finally {
			jdbc.sql("ALTER TABLE workout_sets DROP CONSTRAINT reject_test_workout_reps").update();
		}
		mvc.perform(get(URL).with(user(owner))).andExpect(jsonPath("$.totalElements").value(1));
		mvc.perform(get(original).with(user(owner)))
				.andExpect(jsonPath("$.exercises[0].exerciseId").value(row));
	}

	private String create(UserDetails owner, String body) throws Exception {
		var response = mvc.perform(write(owner, body)).andExpect(status().isCreated()).andReturn();
		String location = response.getResponse().getHeader("Location");
		assertThat(location).startsWith(URL + "/");
		return location;
	}

	private static MockHttpServletRequestBuilder write(UserDetails owner, String body) {
		return post(URL).with(user(owner)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body);
	}

	private UserDetails account(String name, String role) {
		jdbc.sql("INSERT INTO accounts (username, password_hash, role) VALUES (:name, 'unused', :role)")
				.param("name", name).param("role", role).update();
		return accounts.loadUserByUsername(name);
	}

	private long exercise(String name) {
		return jdbc.sql("""
				INSERT INTO exercises (name, muscle_group, equipment)
				VALUES (:name, 'Back', 'Dumbbell') RETURNING id
				""").param("name", name).query(Long.class).single();
	}

	private static String body(String date, long... exercises) {
		var entries = new StringJoiner(",");
		for (long id : exercises) {
			entries.add("{\"exerciseId\":" + id + ",\"sets\":[{\"reps\":5,\"weightKg\":12.25},"
					+ "{\"reps\":8,\"weightKg\":0}]}");
		}
		return "{\"performedOn\":\"" + date + "\",\"notes\":\"Session\",\"exercises\":[" + entries + "]}";
	}
}

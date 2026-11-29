package com.example.GymProject;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.StringJoiner;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class RoutineIT {

	private static final String URL = "/api/routines";
	private static final String PASSWORD = "example-password-123";
	private final MockMvc mvc;
	private final JdbcClient jdbc;
	private final PasswordEncoder passwords;
	private long row;
	private long squat;

	@Autowired
	RoutineIT(WebApplicationContext context, JdbcClient jdbc, PasswordEncoder passwords) {
		this.mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		this.jdbc = jdbc;
		this.passwords = passwords;
	}

	@BeforeEach
	void prepareExercises() {
		row = exercise("Row");
		squat = exercise("Squat");
	}

	@Test
	void ownerCanReplacePageAndDeleteOrderedRoutines() throws Exception {
		var owner = signIn("routine_owner", "USER");
		var other = signIn("routine_other", "USER");
		var admin = signIn("routine_admin", "ADMIN");
		mvc.perform(get(URL)).andExpect(status().isUnauthorized());
		mvc.perform(post(URL).session(owner).contentType(MediaType.APPLICATION_JSON)
				.content(body("Day A", row)))
				.andExpect(status().isForbidden());

		String first = create(owner, body("Day A", row, squat));
		String second = create(owner, body("Day B", squat));
		create(other, body("Private", row));
		mvc.perform(get(URL).param("size", "1").session(owner))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(2))
				.andExpect(jsonPath("$.totalPages").value(2))
				.andExpect(jsonPath("$.content[0].name").value("Day B"));
		mvc.perform(get(URL).param("size", "1").param("page", "1").session(owner))
				.andExpect(jsonPath("$.content[0].name").value("Day A"));
		mvc.perform(get(first).session(owner))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.exercises[0].exerciseId").value(row))
				.andExpect(jsonPath("$.exercises[1].exerciseId").value(squat))
				.andExpect(jsonPath("$.exercises[1].targetSets").value(3))
				.andExpect(jsonPath("$.exercises[1].targetReps").value(8));
		for (MockHttpSession outsider : new MockHttpSession[] {other, admin}) {
			mvc.perform(get(first).session(outsider)).andExpect(status().isNotFound());
			mvc.perform(put(first).session(outsider).with(csrf()).contentType(MediaType.APPLICATION_JSON)
					.content(body("Intrusion", row))).andExpect(status().isNotFound());
			mvc.perform(delete(first).session(outsider).with(csrf())).andExpect(status().isNotFound());
		}
		mvc.perform(put(first).session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content(body("Day A updated", squat, row)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Day A updated"))
				.andExpect(jsonPath("$.exercises[0].exerciseId").value(squat));
		mvc.perform(delete(second).session(owner).with(csrf())).andExpect(status().isNoContent());
		mvc.perform(get(second).session(owner)).andExpect(status().isNotFound());
	}

	@Test
	void preservesThePreviousRoutineWhenAReplacementIsInvalid() throws Exception {
		var owner = signIn("archive_owner", "USER");
		String original = create(owner, body("Original", row));
		String second = create(owner, body("Second", squat));
		jdbc.sql("update exercises set archived = true where id = :id").param("id", row).update();

		mvc.perform(put(second).session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content(body("Invalid", squat, row))).andExpect(status().isBadRequest());
		mvc.perform(get(second).session(owner)).andExpect(jsonPath("$.name").value("Second"))
				.andExpect(jsonPath("$.exercises.length()").value(1));
		mvc.perform(put(original).session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content(body("Retain archived", row, squat))).andExpect(status().isOk());
		mvc.perform(post(URL).session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content(body("New", row))).andExpect(status().isBadRequest());
	}

	@Test
	void rejectsDuplicatesBadTargetsAndOwnershipFields() throws Exception {
		var owner = signIn("validation_owner", "USER");
		assertInvalid(owner, body("Duplicate", row, row));
		assertInvalid(owner, body("Bad targets", row).replace("\"targetReps\":8", "\"targetReps\":101"));
		assertInvalid(owner, body("Fractional reps", row).replace("\"targetReps\":8", "\"targetReps\":8.5"));
		assertInvalid(owner, body("Bad owner", row).replace("\"name\"", "\"ownerId\":1,\"name\""));
		assertInvalid(owner, body("Bad id", 0));
		assertInvalid(owner, body("No exercise"));
		mvc.perform(post(URL).session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content(body("Missing", Long.MAX_VALUE))).andExpect(status().isNotFound());
		mvc.perform(get(URL).session(owner).param("size", "101")).andExpect(status().isBadRequest());
		mvc.perform(get(URL).session(owner)).andExpect(jsonPath("$.content").isEmpty());
	}

	@Test
	void rollsBackHeaderAndEntriesWhenTheDatabaseRejectsAnEntry() throws Exception {
		var owner = signIn("rollback_owner", "USER");
		String original = create(owner, body("Before rollback", row));
		String failing = body("Rejected", squat).replace("\"targetReps\":8", "\"targetReps\":17");
		jdbc.sql("ALTER TABLE routine_entries ADD CONSTRAINT reject_test_reps CHECK (target_reps <> 17)")
				.update();
		try {
			assertThatThrownBy(() -> create(owner, failing))
					.hasCauseInstanceOf(DataIntegrityViolationException.class);
			var replacement = put(original).session(owner).with(csrf())
					.contentType(MediaType.APPLICATION_JSON);
			assertThatThrownBy(() -> mvc.perform(replacement.content(failing)))
					.hasCauseInstanceOf(DataIntegrityViolationException.class);
		}
		finally {
			jdbc.sql("ALTER TABLE routine_entries DROP CONSTRAINT reject_test_reps").update();
		}
		mvc.perform(get(URL).session(owner)).andExpect(jsonPath("$.totalElements").value(1));
		mvc.perform(get(original).session(owner))
				.andExpect(jsonPath("$.name").value("Before rollback"))
				.andExpect(jsonPath("$.exercises[0].exerciseId").value(row));
	}

	private void assertInvalid(MockHttpSession owner, String body) throws Exception {
		mvc.perform(post(URL).session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content(body)).andExpect(status().isBadRequest());
	}

	private String create(MockHttpSession owner, String body) throws Exception {
		var request = post(URL).session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON);
		var response = mvc.perform(request.content(body)).andExpect(status().isCreated()).andReturn();
		String location = response.getResponse().getHeader("Location");
		assertThat(location).startsWith(URL + "/");
		return location;
	}

	private MockHttpSession signIn(String username, String role) throws Exception {
		jdbc.sql("insert into accounts (username, password_hash, role) values (:name, :hash, :role)")
				.param("name", username).param("hash", passwords.encode(PASSWORD))
				.param("role", role).update();
		var login = post("/api/auth/login").contentType(MediaType.APPLICATION_FORM_URLENCODED)
				.param("username", username).param("password", PASSWORD).with(csrf());
		return (MockHttpSession) mvc.perform(login).andExpect(status().isNoContent())
				.andReturn().getRequest().getSession(false);
	}

	private long exercise(String name) {
		return jdbc.sql("""
				insert into exercises (name, muscle_group, equipment)
				values (:name, 'Back', 'Dumbbell') returning id
				""").param("name", name).query(Long.class).single();
	}

	private static String body(String name, long... ids) {
		var entries = new StringJoiner(",");
		for (long id : ids) {
			entries.add("{\"exerciseId\":" + id + ",\"targetSets\":3,\"targetReps\":8}");
		}
		return "{\"name\":\"" + name + "\",\"notes\":\"Template\",\"exercises\":[" + entries + "]}";
	}
}

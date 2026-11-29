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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.GymProject.exercise.ExerciseRequest;
import com.example.GymProject.exercise.ExerciseService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ExerciseCatalogueIT {

	private static final String URL = "/api/exercises";
	private static final String ROW = """
			{"name":" Cable Row ","muscleGroup":"Back","equipment":"Cable"}
			""";

	private final MockMvc mvc;
	private final JdbcClient jdbc;
	private final ExerciseService exercises;

	@Autowired
	ExerciseCatalogueIT(WebApplicationContext context, JdbcClient jdbc, ExerciseService exercises) {
		this.mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		this.jdbc = jdbc;
		this.exercises = exercises;
	}

	@Test
	@WithMockUser
	void protectsCatalogueWritesEvenWhenCalledOutsideTheController() {
		var request = new ExerciseRequest("Press", "Chest", "Barbell");
		assertThatThrownBy(() -> exercises.create(request)).isInstanceOf(AccessDeniedException.class);
		assertThatThrownBy(() -> exercises.update(1, request)).isInstanceOf(AccessDeniedException.class);
		assertThatThrownBy(() -> exercises.archive(1)).isInstanceOf(AccessDeniedException.class);
	}

	@Test
	void requiresAuthenticationAndReservesWritesAndArchivedReadsForAdministrators() throws Exception {
		mvc.perform(get(URL)).andExpect(status().isUnauthorized());
		mvc.perform(get(URL).with(user("member"))).andExpect(status().isOk());
		mvc.perform(get(URL).param("includeArchived", "true").with(user("member")))
				.andExpect(status().isForbidden());
		mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(ROW)
				.with(user("member")).with(csrf())).andExpect(status().isForbidden());
		mvc.perform(put(URL + "/1").contentType(MediaType.APPLICATION_JSON).content(ROW)
				.with(user("member")).with(csrf())).andExpect(status().isForbidden());
		mvc.perform(delete(URL + "/1").with(user("member")).with(csrf())).andExpect(status().isForbidden());
		mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(ROW)
				.with(user("coach").roles("ADMIN"))).andExpect(status().isForbidden());
	}

	@Test
	void createsUpdatesAndArchivesWithoutDeletingTheExercise() throws Exception {
		String location = mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(ROW)
				.with(user("coach").roles("ADMIN")).with(csrf()))
				.andExpect(status().isCreated())
				.andExpect(header().exists("Location"))
				.andExpect(jsonPath("$.name").value("Cable Row"))
				.andExpect(jsonPath("$.archived").value(false))
				.andReturn().getResponse().getHeader("Location");
		mvc.perform(get(location).with(user("member"))).andExpect(status().isOk());
		mvc.perform(get(URL).param("name", "row").param("muscleGroup", "Back").param("equipment", "Cable")
				.with(user("member")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].name").value("Cable Row"));

		mvc.perform(delete(location).with(user("coach").roles("ADMIN")).with(csrf()))
				.andExpect(status().isNoContent());
		mvc.perform(delete(location).with(user("coach").roles("ADMIN")).with(csrf()))
				.andExpect(status().isNoContent());
		mvc.perform(put(location).contentType(MediaType.APPLICATION_JSON)
				.content(ROW.replace("Cable Row", "Seated Row"))
				.with(user("coach").roles("ADMIN")).with(csrf()))
				.andExpect(status().isOk()).andExpect(jsonPath("$.archived").value(true));
		mvc.perform(get(location).with(user("member"))).andExpect(status().isNotFound());
		mvc.perform(get(URL).param("name", "seated row").with(user("member")))
				.andExpect(jsonPath("$.content").isEmpty());
		mvc.perform(get(URL).param("name", "SEATED").param("includeArchived", "true")
				.with(user("coach").roles("ADMIN")))
				.andExpect(jsonPath("$.content[0].archived").value(true));
		long id = Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
		assertThat(jdbc.sql("select archived from exercises where id = :id")
				.param("id", id).query(Boolean.class).single()).isTrue();
	}

	@Test
	void rejectsInvalidInputAndMissingExerciseIds() throws Exception {
		mvc.perform(get(URL).param("page", "-1").with(user("member")))
				.andExpect(status().isBadRequest());
		mvc.perform(get(URL).param("size", "101").with(user("member")))
				.andExpect(status().isBadRequest());
		mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(ROW.replace(" Cable Row ", " "))
				.with(user("coach").roles("ADMIN")).with(csrf())).andExpect(status().isBadRequest());
		mvc.perform(delete(URL + "/999999").with(user("coach").roles("ADMIN")).with(csrf()))
				.andExpect(status().isNotFound());
	}

	@Test
	void pagesLiteralNameSearchWithStableOrdering() throws Exception {
		var ids = jdbc.sql("""
				INSERT INTO exercises (name, muscle_group, equipment)
				VALUES ('B% Press', 'Chest', 'Barbell'), ('A% Press', 'Chest', 'Barbell'),
				       ('A% Press', 'Chest', 'Barbell'), ('C Press', 'Chest', 'Barbell')
				RETURNING id
				""").query(Long.class).list();

		mvc.perform(get(URL).param("name", "% press").param("page", "0").param("size", "1")
				.with(user("member")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(3))
				.andExpect(jsonPath("$.totalPages").value(3))
				.andExpect(jsonPath("$.content[0].id").value(ids.get(1)));
		mvc.perform(get(URL).param("name", "% press").param("page", "1").param("size", "1")
				.with(user("member")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].id").value(ids.get(2)));
	}
}

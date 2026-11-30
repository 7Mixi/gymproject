package com.example.GymProject;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AccountAuthenticationIT {

	private static final String PASSWORD = "example-password-123";
	private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
	private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();
	private final JsonMapper json = new JsonMapper();

	@LocalServerPort
	private int port;

	@Autowired
	private JdbcClient jdbc;

	@Test
	void servesTheFrontendWithoutExposingPrivateApiRoutes() throws Exception {
		var home = client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/")).build(),
				HttpResponse.BodyHandlers.ofString());
		assertThat(home.statusCode()).isEqualTo(200);
		assertThat(home.body()).contains("GymProject", "/app.css", "/app.js");
		for (String path : new String[] {"/app.css", "/app.js"}) {
			var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build();
			var asset = client.send(request, HttpResponse.BodyHandlers.discarding());
			assertThat(asset.statusCode()).isEqualTo(200);
		}
		assertThat(get("me").statusCode()).isEqualTo(401);
	}

	@Test
	void registersAndAuthenticatesThroughAProtectedSession() throws Exception {
		String username = "user_" + UUID.randomUUID().toString().replace("-", "");
		JsonNode csrf = csrf();
		String originalSession = sessionId();
		String upperUsername = username.toUpperCase(Locale.ROOT);
		String body = credentials(" " + upperUsername + " ", PASSWORD);
		var registration = post("register", "application/json", body, csrf);

		assertThat(registration.statusCode()).isEqualTo(201);
		assertThat(registration.headers().firstValue("Location")).contains("/api/auth/me");
		assertThat(json.readTree(registration.body()).get("username").asString()).isEqualTo(username);
		assertThat(json.readTree(registration.body()).get("role").asString()).isEqualTo("USER");
		assertThat(registration.body()).doesNotContain(PASSWORD, "password");
		String hash = jdbc.sql("select password_hash from accounts where username = :username")
				.param("username", username).query(String.class).single();
		assertThat(hash).startsWith("$2a$12$");
		assertThat(new BCryptPasswordEncoder().matches(PASSWORD, hash)).isTrue();
		assertThat(get("me").statusCode()).isEqualTo(401);
		assertThat(post("register", "application/json", credentials(username, PASSWORD), csrf)
				.statusCode()).isEqualTo(409);
		assertThat(login(username, "incorrect", csrf).statusCode()).isEqualTo(401);
		assertThat(login(username, PASSWORD, null).statusCode()).isEqualTo(403);
		var login = login(upperUsername, PASSWORD, csrf);
		assertThat(login.statusCode()).isEqualTo(204);
		assertThat(login.headers().firstValue("Set-Cookie").orElseThrow()).contains("HttpOnly", "SameSite=Lax");
		assertThat(sessionId()).isNotEqualTo(originalSession);
		assertThat(get("me").body()).isEqualTo(registration.body());
		assertThat(post("logout", "application/json", "", csrf).statusCode()).isEqualTo(403);
		assertThat(post("logout", "application/json", "", csrf()).statusCode()).isEqualTo(204);
		assertThat(get("me").statusCode()).isEqualTo(401);
		assertThat(post("logout", "application/json", "", csrf()).statusCode()).isEqualTo(401);
	}

	@Test
	void rejectsRegistrationWithoutCsrfOrWithAnInjectedRole() throws Exception {
		var csrf = csrf();
		assertThat(post("register", "application/json", credentials("test_user", PASSWORD), null)
				.statusCode()).isEqualTo(403);
		String injected = credentials("test_user", PASSWORD).replace("}", ",\"role\":\"ADMIN\"}");
		assertThat(post("register", "application/json", injected, csrf).statusCode()).isEqualTo(400);
		String owner = credentials("test_user", PASSWORD).replace("}", ",\"ownerId\":123}");
		assertThat(post("register", "application/json", owner, csrf).statusCode()).isEqualTo(400);
		assertThat(post("register", "application/json", credentials("test_user", "界".repeat(25)), csrf)
				.statusCode()).isEqualTo(400);
		assertThat(post("register", "application/json", "{", csrf).statusCode()).isEqualTo(400);
		assertThat(jdbc.sql("select count(*) from accounts where username = 'test_user'")
				.query(Long.class).single()).isZero();
	}

	@Test
	void allowsOnlyOneOfTwoConcurrentRegistrations() throws Exception {
		var csrf = csrf();
		String body = credentials("concurrent_user", PASSWORD);
		var request = postRequest("register", "application/json", body, csrf);
		var first = client.sendAsync(request, HttpResponse.BodyHandlers.discarding());
		var second = client.sendAsync(request, HttpResponse.BodyHandlers.discarding());

		assertThat(new int[] {first.get().statusCode(), second.get().statusCode()})
				.containsExactlyInAnyOrder(201, 409);
	}

	@Test
	void rejectsALoginPasswordThatAppendsToTheBcryptLimit() throws Exception {
		var csrf = csrf();
		String password = "a".repeat(60) + "界".repeat(4);
		assertThat(post("register", "application/json", credentials("bcrypt_limit", password), csrf)
				.statusCode()).isEqualTo(201);
		assertThat(login("bcrypt_limit", password + "a", csrf).statusCode()).isEqualTo(401);
		assertThat(login("bcrypt_limit", password, csrf).statusCode()).isEqualTo(204);
	}

	private String credentials(String username, String password) {
		return json.writeValueAsString(Map.of("username", username, "password", password));
	}

	private String sessionId() {
		return cookies.getCookieStore().getCookies().stream()
				.filter(cookie -> cookie.getName().equals("JSESSIONID"))
				.findFirst().orElseThrow().getValue();
	}

	private JsonNode csrf() throws Exception {
		var response = get("csrf");
		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
		return json.readTree(response.body());
	}

	private HttpResponse<String> login(String username, String password, JsonNode csrf) throws Exception {
		String body = "username=" + URLEncoder.encode(username, StandardCharsets.UTF_8)
				+ "&password=" + URLEncoder.encode(password, StandardCharsets.UTF_8);
		return post("login", "application/x-www-form-urlencoded", body, csrf);
	}

	private HttpResponse<String> get(String path) throws Exception {
		return client.send(request(path).GET().build(), HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> post(String path, String type, String body, JsonNode csrf) throws Exception {
		return client.send(postRequest(path, type, body, csrf), HttpResponse.BodyHandlers.ofString());
	}

	private HttpRequest postRequest(String path, String type, String body, JsonNode csrf) {
		var request = request(path).header("Content-Type", type);
		if (csrf != null) {
			request.header(csrf.get("headerName").asString(), csrf.get("token").asString());
		}
		return request.POST(HttpRequest.BodyPublishers.ofString(body)).build();
	}

	private HttpRequest.Builder request(String path) {
		return HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/" + path));
	}
}

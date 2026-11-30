package com.example.GymProject;

import java.io.IOException;

import com.example.GymProject.common.ApiError;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableMethodSecurity
class SecurityConfiguration {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, JsonMapper json) throws Exception {
		var unauthorized = new ApiError(401, "unauthorized", "Authentication required.");
		var invalidCredentials = new ApiError(401, "invalid_credentials", "Invalid username or password.");
		var forbidden = new ApiError(403, "forbidden", "Request forbidden.");
		AuthenticationEntryPoint entryPoint = (request, response, failure) ->
				writeError(json, response, unauthorized);
		AuthenticationFailureHandler failedLogin = (request, response, failure) ->
				writeError(json, response, invalidCredentials);
		AccessDeniedHandler denied = (request, response, failure) -> writeError(json, response, forbidden);

		http.authorizeHttpRequests(requests -> requests
				.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
				.requestMatchers(HttpMethod.GET, "/", "/index.html", "/app.css", "/app.js").permitAll()
				.requestMatchers(HttpMethod.GET, "/api/health", "/api/auth/csrf").permitAll()
				.requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
				.requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
				.requestMatchers(HttpMethod.GET, "/api/exercises", "/api/exercises/{id}")
						.authenticated()
				.requestMatchers(HttpMethod.POST, "/api/exercises").hasRole("ADMIN")
				.requestMatchers(HttpMethod.PUT, "/api/exercises/{id}").hasRole("ADMIN")
				.requestMatchers(HttpMethod.DELETE, "/api/exercises/{id}").hasRole("ADMIN")
				.requestMatchers(HttpMethod.GET, "/api/routines", "/api/routines/{id}").authenticated()
				.requestMatchers(HttpMethod.POST, "/api/routines").authenticated()
				.requestMatchers(HttpMethod.PUT, "/api/routines/{id}").authenticated()
				.requestMatchers(HttpMethod.DELETE, "/api/routines/{id}").authenticated()
				.requestMatchers(HttpMethod.GET, "/api/workouts", "/api/workouts/{id}")
						.authenticated()
				.requestMatchers(HttpMethod.POST, "/api/workouts").authenticated()
				.requestMatchers(HttpMethod.PUT, "/api/workouts/{id}").authenticated()
				.requestMatchers(HttpMethod.DELETE, "/api/workouts/{id}").authenticated()
				.requestMatchers(HttpMethod.GET, "/api/progress/exercises/{id}").authenticated()
				.anyRequest().denyAll());
		http.requestCache(cache -> cache.disable());
		http.formLogin(form -> form.loginPage("/api/auth/login")
				.successHandler((request, response, authentication) -> response.setStatus(204))
				.failureHandler(failedLogin));
		http.logout(logout -> logout.logoutRequestMatcher(authenticatedLogout())
				.deleteCookies("JSESSIONID")
				.logoutSuccessHandler((request, response, authentication) -> response.setStatus(204)));
		http.exceptionHandling(exceptions -> exceptions
				.authenticationEntryPoint(entryPoint)
				.accessDeniedHandler(denied));
		return http.build();
	}

	private static RequestMatcher authenticatedLogout() {
		var post = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/auth/logout");
		return request -> post.matches(request)
				&& SecurityContextHolder.getContext().getAuthentication() != null;
	}

	private static void writeError(JsonMapper json, HttpServletResponse response, ApiError error)
			throws IOException {
		response.setStatus(error.status());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		json.writeValue(response.getOutputStream(), error);
	}
}

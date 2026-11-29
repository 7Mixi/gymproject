package com.example.GymProject;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

@Configuration(proxyBeanMethods = false)
class SecurityConfiguration {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		var unauthorized = new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED);
		return http.authorizeHttpRequests(requests -> requests
				.requestMatchers(HttpMethod.GET, "/api/health").permitAll()
				.anyRequest().denyAll())
				.exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(unauthorized))
				.build();
	}
}

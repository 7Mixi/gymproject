package com.example.GymProject.account;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration(proxyBeanMethods = false)
class PasswordConfiguration {

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder(12) {
			@Override
			protected boolean matchesNonNull(String rawPassword, String encodedPassword) {
				return AccountService.validPassword(rawPassword)
						&& super.matchesNonNull(rawPassword, encodedPassword);
			}
		};
	}
}

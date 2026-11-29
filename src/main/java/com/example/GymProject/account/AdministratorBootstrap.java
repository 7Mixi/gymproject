package com.example.GymProject.account;

import com.example.GymProject.common.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("bootstrap-admin")
class AdministratorBootstrap implements ApplicationRunner {

	private final AccountService accounts;
	private final String username;
	private final String password;

	AdministratorBootstrap(AccountService accounts,
			@Value("${GYM_ADMIN_USERNAME:}") String username,
			@Value("${GYM_ADMIN_PASSWORD:}") String password) {
		this.accounts = accounts;
		this.username = username;
		this.password = password;
	}

	@Override
	public void run(ApplicationArguments args) {
		try {
			accounts.createAdministrator(username, password);
		}
		catch (ApiException exception) {
			String message = "Administrator creation failed: " + exception.error().message();
			throw new IllegalStateException(message);
		}
	}
}

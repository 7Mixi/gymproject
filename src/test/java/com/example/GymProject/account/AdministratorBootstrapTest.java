package com.example.GymProject.account;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import com.example.GymProject.common.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

class AdministratorBootstrapTest {

	private final AccountService accounts = mock(AccountService.class);

	@Test
	void passesTheExplicitCredentialsToAdministratorCreation() {
		var command = new AdministratorBootstrap(accounts, "coach", "explicit-password");

		command.run(new DefaultApplicationArguments());

		verify(accounts).createAdministrator("coach", "explicit-password");
	}

	@Test
	void refusesAnExistingAccountWithoutExposingItsPassword() {
		when(accounts.createAdministrator("existing", "secret-password")).thenThrow(
				new ApiException(409, "username_taken", "Username already exists.", Map.of()));
		var command = new AdministratorBootstrap(accounts, "existing", "secret-password");

		assertThatThrownBy(() -> command.run(new DefaultApplicationArguments()))
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("Administrator creation failed: Username already exists.")
				.hasMessageNotContaining("secret-password");
	}
}

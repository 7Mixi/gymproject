package com.example.GymProject.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import com.example.GymProject.common.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class AccountServiceTest {

	private final AccountRepository repository = mock(AccountRepository.class);
	private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder(4);
	private final AccountService accounts = new AccountService(repository, passwords);

	@Test
	void normalizesTheUsernameAndHashesTheOriginalPasswordBeforeSavingARegularAccount() {
		String password = "  example-password  ";
		var account = new AccountView(1, "new_user", AccountRole.USER);
		when(repository.insert(eq("new_user"), anyString(), eq(AccountRole.USER))).thenAnswer(call -> {
			String hash = call.getArgument(1);
			assertThat(hash).isNotEqualTo(password);
			assertThat(passwords.matches(password, hash)).isTrue();
			return Optional.of(account);
		});

		assertThat(accounts.register(" NEW_USER ", password)).isEqualTo(account);
	}

	@Test
	void rejectsInvalidCredentialsBeforeWritingAnAccount() {
		assertThatThrownBy(() -> accounts.register(" ", "界".repeat(25)))
				.isInstanceOfSatisfying(ApiException.class, failure -> {
					assertThat(failure.error().status()).isEqualTo(400);
					var errors = failure.error().fieldErrors();
					assertThat(errors).containsOnlyKeys("username", "password");
				});
		verifyNoInteractions(repository);
	}

	@Test
	void reportsAConflictWhenTheUsernameInsertLoses() {
		when(repository.insert(eq("existing_user"), anyString(), eq(AccountRole.USER)))
				.thenReturn(Optional.empty());

		assertThatThrownBy(() -> accounts.register("existing_user", "example-password"))
				.isInstanceOfSatisfying(ApiException.class, failure ->
						assertThat(failure.error().status()).isEqualTo(409));
	}

	@Test
	void rejectsAnUnknownLogin() {
		when(repository.findForLogin("unknown")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> accounts.loadUserByUsername(" UNKNOWN "))
				.isInstanceOf(UsernameNotFoundException.class);
	}
}

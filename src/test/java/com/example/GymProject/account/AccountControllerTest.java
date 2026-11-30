package com.example.GymProject.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.security.web.csrf.DefaultCsrfToken;

class AccountControllerTest {

	private final AccountService accounts = mock(AccountService.class);
	private final AccountController controller = new AccountController(accounts);

	@Test
	void registrationReturnsOnlyThePublicAccountAndLocation() {
		var request = new AccountController.RegistrationRequest("member", "private-password");
		var account = new AccountView(7, "member", AccountRole.USER);
		when(accounts.register("member", "private-password")).thenReturn(account);

		var response = controller.register(request);

		assertThat(response.getStatusCode().value()).isEqualTo(201);
		assertThat(response.getHeaders().getLocation()).hasToString("/api/auth/me");
		assertThat(response.getBody()).isEqualTo(account);
		assertThat(request.toString()).doesNotContain("private-password", "member");
	}

	@Test
	void currentAccountUsesTheAuthenticatedPrincipalAndRole() {
		var account = new AccountView(7, "coach", AccountRole.ADMIN);
		var principal = new AccountPrincipal(account, "hash");

		assertThat(controller.me(principal)).isEqualTo(account);
		assertThat(principal.getAuthorities()).extracting("authority").containsExactly("ROLE_ADMIN");
	}

	@Test
	void csrfResponseSuppliesTheTokenMetadataAndPreventsCaching() {
		var token = new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "session-token");

		var response = controller.csrf(token);

		assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
		var expected = new AccountController.CsrfResponse("session-token", "X-CSRF-TOKEN", "_csrf");
		assertThat(response.getBody()).isEqualTo(expected);
	}
}

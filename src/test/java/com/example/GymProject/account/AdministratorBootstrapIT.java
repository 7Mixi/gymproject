package com.example.GymProject.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.GymProject.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

@ActiveProfiles("bootstrap-admin")
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
		"GYM_ADMIN_USERNAME=starter_admin",
		"GYM_ADMIN_PASSWORD=example-admin-password"
})
class AdministratorBootstrapIT {

	@Autowired
	private AccountService accounts;

	@Autowired
	private PasswordEncoder passwords;

	@Test
	void createsAnAdministratorWhenTheBootstrapProfileIsActive() {
		AccountPrincipal admin = accounts.loadUserByUsername("starter_admin");
		assertThat(admin.account().role()).isEqualTo(AccountRole.ADMIN);
		assertThat(admin.getAuthorities()).extracting(GrantedAuthority::getAuthority)
				.containsExactly("ROLE_ADMIN");
		assertThat(passwords.matches("example-admin-password", admin.getPassword())).isTrue();
	}

	@Test
	void refusesToPromoteOrResetAnExistingUser() {
		accounts.register("existing_user", "original-password");
		var bootstrap = new AdministratorBootstrap(accounts, "EXISTING_USER", "replacement-password");

		assertThatThrownBy(() -> bootstrap.run(new DefaultApplicationArguments()))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("Username already exists")
				.hasMessageNotContaining("replacement-password");
		AccountPrincipal existing = accounts.loadUserByUsername("existing_user");
		assertThat(existing.account().role()).isEqualTo(AccountRole.USER);
		assertThat(passwords.matches("original-password", existing.getPassword())).isTrue();
	}
}

package com.example.GymProject.account;

import static com.example.GymProject.support.JdbcTestSupport.row;
import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;

import com.example.GymProject.support.JdbcTestSupport;
import org.junit.jupiter.api.Test;

class AccountRepositoryTest {

	@Test
	void insertsTheRequestedRoleAndMapsTheReturnedAccount() throws SQLException {
		var jdbc = new JdbcTestSupport();
		jdbc.query(row("id", 7L, "username", "member", "role", "USER"));

		assertThat(new AccountRepository(jdbc.client()).insert("member", "encoded", AccountRole.USER))
				.contains(new AccountView(7, "member", AccountRole.USER));
		assertThat(jdbc.statements().getFirst().parameters()).containsEntry(1, "member")
				.containsEntry(2, "encoded").containsEntry(3, "USER");
	}

	@Test
	void duplicateInsertReturnsEmptyWithoutChangingAnExistingAccount() throws SQLException {
		var jdbc = new JdbcTestSupport();
		jdbc.query();

		var result = new AccountRepository(jdbc.client()).insert("member", "encoded", AccountRole.ADMIN);
		assertThat(result).isEmpty();
		assertThat(jdbc.statements().getFirst().sql()).contains("ON CONFLICT (username) DO NOTHING");
	}

	@Test
	void mapsLoginCredentialsAndAdministratorAuthority() throws SQLException {
		var jdbc = new JdbcTestSupport();
		jdbc.query(row("id", 9L, "username", "admin", "role", "ADMIN", "password_hash", "encoded"));
		var principal = new AccountRepository(jdbc.client()).findForLogin("admin").orElseThrow();

		assertThat(principal.account()).isEqualTo(new AccountView(9, "admin", AccountRole.ADMIN));
		assertThat(principal.getPassword()).isEqualTo("encoded");
		assertThat(principal.getAuthorities()).extracting("authority").containsExactly("ROLE_ADMIN");
		assertThat(jdbc.statements().getFirst().parameters()).containsEntry(1, "admin");
	}

	@Test
	void missingLoginReturnsEmpty() throws SQLException {
		var jdbc = new JdbcTestSupport();
		jdbc.query();
		assertThat(new AccountRepository(jdbc.client()).findForLogin("absent")).isEmpty();
	}
}

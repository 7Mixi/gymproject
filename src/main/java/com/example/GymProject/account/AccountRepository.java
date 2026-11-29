package com.example.GymProject.account;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class AccountRepository {

	private final JdbcClient jdbc;

	AccountRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	Optional<AccountView> insert(String username, String passwordHash, AccountRole role) {
		return jdbc.sql("""
				INSERT INTO accounts (username, password_hash, role)
				VALUES (:username, :passwordHash, :role)
				ON CONFLICT (username) DO NOTHING
				RETURNING id, username, role
				""")
				.param("username", username)
				.param("passwordHash", passwordHash)
				.param("role", role.name())
				.query((row, index) -> view(row))
				.optional();
	}

	Optional<AccountPrincipal> findForLogin(String username) {
		return jdbc.sql("SELECT id, username, password_hash, role FROM accounts WHERE username = :username")
				.param("username", username)
				.query((row, index) -> new AccountPrincipal(view(row), row.getString("password_hash")))
				.optional();
	}

	private static AccountView view(ResultSet row) throws SQLException {
		return new AccountView(row.getLong("id"), row.getString("username"),
				AccountRole.valueOf(row.getString("role")));
	}
}

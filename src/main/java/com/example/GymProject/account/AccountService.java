package com.example.GymProject.account;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import com.example.GymProject.common.ApiException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
class AccountService implements UserDetailsService {

	private static final Pattern USERNAME = Pattern.compile("[a-z0-9_]{3,50}");

	private final AccountRepository accounts;
	private final PasswordEncoder passwords;

	AccountService(AccountRepository accounts, PasswordEncoder passwords) {
		this.accounts = accounts;
		this.passwords = passwords;
	}

	AccountView register(String username, String password) {
		return create(username, password, AccountRole.USER);
	}

	AccountView createAdministrator(String username, String password) {
		return create(username, password, AccountRole.ADMIN);
	}

	@Override
	public AccountPrincipal loadUserByUsername(String username) {
		String normalized = normalize(username);
		if (USERNAME.matcher(normalized).matches()) {
			return accounts.findForLogin(normalized)
					.orElseThrow(() -> new UsernameNotFoundException("Account not found."));
		}
		throw new UsernameNotFoundException("Account not found.");
	}

	private AccountView create(String username, String password, AccountRole role) {
		String normalized = normalize(username);
		Map<String, String> errors = new LinkedHashMap<>();
		if (!USERNAME.matcher(normalized).matches()) {
			errors.put("username", "Use 3 to 50 ASCII letters, digits, or underscores.");
		}
		if (!validPassword(password)) {
			errors.put("password", "Use 12 to 64 characters and at most 72 UTF-8 bytes.");
		}
		if (!errors.isEmpty()) {
			throw new ApiException(400, "invalid_request", "Invalid account details.", errors);
		}
		return accounts.insert(normalized, passwords.encode(password), role)
				.orElseThrow(() -> new ApiException(
						409, "username_taken", "Username already exists.", Map.of()));
	}

	static boolean validPassword(String password) {
		if (password == null || password.length() > 128) {
			return false;
		}
		int characters = password.codePointCount(0, password.length());
		return characters >= 12 && characters <= 64 && password.getBytes(StandardCharsets.UTF_8).length <= 72;
	}

	private static String normalize(String username) {
		return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
	}
}

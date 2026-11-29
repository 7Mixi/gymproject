package com.example.GymProject.account;

import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;

public final class AccountPrincipal extends User {

	private final AccountView account;

	AccountPrincipal(AccountView account, String passwordHash) {
		super(account.username(), passwordHash,
				AuthorityUtils.createAuthorityList("ROLE_" + account.role().name()));
		this.account = account;
	}

	public AccountView account() {
		return account;
	}
}

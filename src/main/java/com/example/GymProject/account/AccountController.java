package com.example.GymProject.account;

import java.net.URI;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
class AccountController {

	private final AccountService accounts;

	AccountController(AccountService accounts) {
		this.accounts = accounts;
	}

	@PostMapping("/register")
	ResponseEntity<AccountView> register(@RequestBody RegistrationRequest body) {
		AccountView account = accounts.register(body.username(), body.password());
		return ResponseEntity.created(URI.create("/api/auth/me")).body(account);
	}

	@GetMapping("/me")
	AccountView me(@AuthenticationPrincipal AccountPrincipal principal) {
		return principal.account();
	}

	@GetMapping("/csrf")
	ResponseEntity<CsrfResponse> csrf(CsrfToken csrf) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
				.body(new CsrfResponse(csrf.getToken(), csrf.getHeaderName(), csrf.getParameterName()));
	}

	record RegistrationRequest(String username, String password) {
		@Override
		public String toString() {
			return "RegistrationRequest[credentials redacted]";
		}
	}

	record CsrfResponse(String token, String headerName, String parameterName) {
	}
}

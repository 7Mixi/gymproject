package com.example.GymProject.progress;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.example.GymProject.account.AccountPrincipal;
import com.example.GymProject.account.AccountRole;
import com.example.GymProject.account.AccountView;
import org.junit.jupiter.api.Test;

class ProgressControllerTest {

	@Test
	void scopesTheSummaryToTheAuthenticatedOwnerAndInclusiveRange() {
		var service = mock(ProgressService.class);
		var principal = mock(AccountPrincipal.class);
		when(principal.account()).thenReturn(new AccountView(7, "owner", AccountRole.USER));
		var from = LocalDate.of(2026, 10, 1);
		var to = LocalDate.of(2026, 10, 31);
		var response = new ProgressResponse(4, from, to, 1,
				new BigDecimal("100.00"), new BigDecimal("10.00"));
		when(service.summarize(7, 4, from, to)).thenReturn(response);

		assertThat(new ProgressController(service).summarize(principal, 4, from, to)).isEqualTo(response);
	}
}

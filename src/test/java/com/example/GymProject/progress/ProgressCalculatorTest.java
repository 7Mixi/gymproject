package com.example.GymProject.progress;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

class ProgressCalculatorTest {

	private final ProgressCalculator calculator = new ProgressCalculator();

	@Test
	void countsDistinctWorkoutsAndAddsVolumeAcrossTheirSets() {
		var sets = List.of(new LoggedSet(1, new BigDecimal("50.00"), 10),
				new LoggedSet(1, new BigDecimal("50.00"), 10),
				new LoggedSet(2, new BigDecimal("52.50"), 8));

		assertThat(calculator.summarize(sets))
				.isEqualTo(new ProgressSummary(2, new BigDecimal("1420.00"), new BigDecimal("52.50")));
	}

	@Test
	void returnsZeroVolumeAndNoMaximumForAnEmptyHistory() {
		assertThat(calculator.summarize(List.of()))
				.isEqualTo(new ProgressSummary(0, new BigDecimal("0.00"), null));
	}

	@Test
	void distinguishesARecordedZeroWeightFromAnEmptyHistory() {
		assertThat(calculator.summarize(List.of(new LoggedSet(1, new BigDecimal("0.00"), 8))))
				.isEqualTo(new ProgressSummary(1, new BigDecimal("0.00"), new BigDecimal("0.00")));
	}

	@Test
	void preservesDecimalPrecisionAndFindsTheMaximumRegardlessOfOrder() {
		var sets = List.of(new LoggedSet(1, new BigDecimal("0.20"), 2),
				new LoggedSet(1, new BigDecimal("0.10"), 3));

		assertThat(calculator.summarize(sets))
				.isEqualTo(new ProgressSummary(1, new BigDecimal("0.70"), new BigDecimal("0.20")));
	}
}

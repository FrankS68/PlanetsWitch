package de.witchcafe.planets.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class GraphViewTests {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 28);

	@Test
	void testGamesAreLoadedForSixToTwelveMonths() {
		assertEquals(LocalDate.of(2026, 6, 28), GraphView.loadSince(null, TODAY));
		assertEquals(LocalDate.of(2026, 6, 28), GraphView.loadSince(LocalDate.of(2026, 12, 1), TODAY));
		assertEquals(LocalDate.of(2026, 3, 1), GraphView.loadSince(LocalDate.of(2026, 3, 1), TODAY));
		assertEquals(LocalDate.of(2025, 12, 28), GraphView.loadSince(LocalDate.of(2020, 1, 1), TODAY));
	}
}

package de.witchcafe.planets.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;

import org.junit.jupiter.api.Test;

class GameDetailsPanelTests {

	@Test
	void testText() {
		Map<String, Object> values = Map.of("raceid", 11.0, "difficulty", 1.5, "name", "Colony 7 Sector", "isprivate", false);
		assertEquals("11", GameDetailsPanel.text(values, "raceid"));
		assertEquals("1.5", GameDetailsPanel.text(values, "difficulty"));
		assertEquals("Colony 7 Sector", GameDetailsPanel.text(values, "name"));
		assertEquals("false", GameDetailsPanel.text(values, "isprivate"));
		assertEquals("", GameDetailsPanel.text(values, "missing"));
	}
}

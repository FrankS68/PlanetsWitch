package de.witchcafe.planets.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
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

	@Test
	void testSlotUsernames() {
		assertEquals(Map.of("4", "lomize", "7", "second player"), GameDetailsPanel.slotUsernames(List.of(
				Map.of("turn", 9.0, "id", 3.0, "eventtype", 3.0, "description", "second player has joined the game in slot 7"),
				Map.of("turn", 1.0, "id", 1.0, "eventtype", 3.0, "description", "lomize has joined the game in slot 4"),
				Map.of("turn", 1.0, "id", 2.0, "eventtype", 3.0, "description", "first player has joined the game in slot 7"),
				Map.of("turn", 9.0, "id", 4.0, "eventtype", 8.0, "description", "lomize has resigned"))));
	}
}

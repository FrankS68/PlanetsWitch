package de.witchcafe.planets.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import de.witchcafe.planets.SlotOccupancy;
import de.witchcafe.planets.ui.GameDetailsPanel.PlayerRow;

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
	void testCreateRows() {
		SlotOccupancy first = new SlotOccupancy(6, "1", "anna", "6", 1, 9, "aufgegeben");
		SlotOccupancy lobby = new SlotOccupancy(6, "2", "bert", "6", 12, 12, "aufgegeben");
		SlotOccupancy back = new SlotOccupancy(6, "1", "anna", "6", 17, 37, null);
		List<PlayerRow> rows = GameDetailsPanel.createRows(List.of(Map.of("id", 6.0), Map.of("id", 7.0)),
				Map.of(6, List.of(first, lobby, back)));
		assertEquals(Arrays.asList(first, back, null), rows.stream().map(PlayerRow::stay).toList());
		assertEquals(List.of(false, true, true), rows.stream().map(PlayerRow::last).toList());
		assertEquals(List.of(false, true, true), rows.stream().map(PlayerRow::lastOfName).toList());
		assertEquals(List.of("anna"), GameDetailsPanel.usernames(rows));
	}

	@Test
	void racesHaveNameAndId() {
		assertEquals("Privateer Bands (5)", PlayerMatrixPanel.race("5"));
		assertEquals("unbekannt (99)", PlayerMatrixPanel.race("99"));
		assertEquals("", PlayerMatrixPanel.race(null));
	}
}

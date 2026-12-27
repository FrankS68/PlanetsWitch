package de.witchcafe.planets.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.google.gson.internal.LinkedTreeMap;
import com.vaadin.flow.component.Html;
import com.vaadin.flow.component.html.Span;

import de.witchcafe.planets.Event;
import de.witchcafe.planets.SlotOccupancy;
import de.witchcafe.planets.SlotSeries;

/** The contents that the game details share with the pages events, rawscores and shipscores. */
class GameTabsTests {

	@Test
	void noEventsAreSaid() {
		assertEquals("Keine Ereignisse vorhanden.", ((Span) GameEventsView.createEvents(List.of()).get(0)).getText());
	}

	@Test
	void eventsAreATable() {
		LinkedTreeMap<String, Object> data = new LinkedTreeMap<>();
		data.putAll(Map.of("accountid", 175747.0, "dateadded", "8/8/2025 6:50:41 PM", "id", 1.0, "targetid", 11.0, "playerid", 11.0,
				"description", "lomize has joined the game", "turn", 112.0, "eventtype", 3.0));
		Event event = Event.parse(data);
		assertEquals(112, event.getTurn());
		assertEquals(11, event.getSlot());
		assertEquals(LocalDateTime.of(2025, 8, 8, 18, 50, 41),
				LocalDateTime.ofInstant(event.getDateadded().toInstant(), ZoneId.systemDefault()));
		EventGrid grid = (EventGrid) GameEventsView.createEvents(List.of(event)).get(0);
		assertEquals(List.of("turn", "type", "description", "slot", "date"),
				grid.getColumns().stream().map(column -> column.getKey()).toList());
	}

	@Test
	void eventTexts() {
		assertEquals("Beitritt", EventGrid.type(3));
		assertEquals("Art 99", EventGrid.type(99));
		assertEquals("captain ray and caveguard have won", EventGrid.description("@captain+ray and @caveguard have won"));
	}

	@Test
	void chartHasTitleAndLegend() {
		SlotSeries series = new SlotSeries(6, "5", List.of(new SlotOccupancy(6, "1", "anna", "5", 1, 9, null)),
				new TreeMap<>(Map.of(1, 1.0, 2, 3.0)));
		var chart = ScoreChartView.createChart(List.of(series), "capitalships");
		assertTrue(((Html) chart.get(0)).getInnerHtml().contains("Kriegsschiffe je Zug"));
		assertEquals(SlotChart.legend(), ((Span) chart.get(1)).getText());
	}

	@Test
	void scoreGridHasPlayerBesideSlot() {
		assertEquals(List.of("turn", "slot", "player", "name", "planets", "starbases", "capitalships", "freighters"),
				new ScoreGrid().getColumns().stream().map(column -> column.getKey()).toList());
	}
}

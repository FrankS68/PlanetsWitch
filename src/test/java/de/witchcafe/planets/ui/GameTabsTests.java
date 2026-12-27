package de.witchcafe.planets.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.vaadin.flow.component.Html;
import com.vaadin.flow.component.html.Span;

import de.witchcafe.planets.SlotOccupancy;
import de.witchcafe.planets.SlotSeries;

/** The contents that the game details share with the pages events, rawscores and shipscores. */
class GameTabsTests {

	@Test
	void noEventsAreSaid() {
		assertEquals("Keine Ereignisse vorhanden.", ((Span) GameEventsView.createEvents(List.of()).get(0)).getText());
	}

	@Test
	void chartHasTitleAndLegend() {
		SlotSeries series = new SlotSeries(6, "5", List.of(new SlotOccupancy(6, "1", "anna", "5", 1, 9, null)),
				new TreeMap<>(Map.of(1, 1.0, 2, 3.0)));
		var chart = ScoreChartView.createChart(List.of(series), "capitalships");
		assertTrue(((Html) chart.get(0)).getInnerHtml().contains("Kriegsschiffe je Zug"));
		assertEquals(SlotChart.LEGEND, ((Span) chart.get(1)).getText());
	}

	@Test
	void scoreGridHasPlayerBesideSlot() {
		assertEquals(List.of("turn", "slot", "player", "name", "planets", "starbases", "capitalships", "freighters"),
				new ScoreGrid().getColumns().stream().map(column -> column.getKey()).toList());
	}
}

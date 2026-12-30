package de.witchcafe.planets.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;

import de.witchcafe.planets.GameAnalysis;

class GameAnalysisTabsTests {

	private static final GameAnalysis ANALYSIS = new Gson().fromJson("""
			{"gameId":42,"slot":2,"username":"anna","trades":[
			{"turn":5,"shipId":1,"hull":"A","direction":"out","kind":"übergeben","slot":9,"username":"bert","race":"Robotic Imperium (9)"},
			{"turn":6,"shipId":2,"hull":"B","direction":"in","kind":"gekapert","slot":9,"username":"bert","race":"Robotic Imperium (9)"},
			{"turn":7,"shipId":3,"hull":"C","direction":"in","kind":"übergeben","slot":9,"username":"bert","race":"Robotic Imperium (9)"},
			{"turn":8,"shipId":4,"hull":"D","direction":"in","kind":"übergeben","slot":9,"username":"carl","race":"Robotic Imperium (9)"}],
			"victory":{"needed":300,"neededTwo":400,"pointsPerTitle":50,
			"players":[{"slot":9,"username":"carl","race":"Robotic Imperium (9)","points":90,"peakPoints":120,"peakTurn":7,"curve":[{"turn":1,"points":3}]},
			{"slot":2,"username":"anna","race":"Lizard Alliance (2)","points":80,"peakPoints":80,"peakTurn":8,"curve":[{"turn":1,"points":2},{"turn":2,"points":4}]}],
			"titles":[{"title":"Happy Beings","slot":9,"username":"bert","race":"Robotic Imperium (9)","from":3,"to":5},
			{"title":"Tech Accumulator","slot":9,"username":"carl","race":"Robotic Imperium (9)","from":7,"to":8}]}}""", GameAnalysis.class);

	@Test
	void partnersCountOnlyShipsHandedOver() {
		assertEquals(List.of(
				new ShipTradesTab.Partner("bert", "Robotic Imperium (9)", 1, 1, 5, 7),
				new ShipTradesTab.Partner("carl", "Robotic Imperium (9)", 0, 1, 8, 8)), ShipTradesTab.partners(ANALYSIS.trades()));
	}

	@Test
	void analysedPlayerIsTheFirstLine() {
		List<SlotChart.Line> lines = VictoryScoreTab.lines(ANALYSIS.victory(), 2);
		assertEquals(4.0, lines.get(0).values().get(2));
		assertEquals(3.0, lines.get(1).values().get(1));
	}

	/** titles of the predecessor on the same slot do not count */
	@Test
	void turnsWithATitle() {
		assertEquals(2, VictoryScoreTab.titleTurns(ANALYSIS.victory(), ANALYSIS.victory().players().get(0)));
		assertEquals(0, VictoryScoreTab.titleTurns(ANALYSIS.victory(), ANALYSIS.victory().players().get(1)));
	}

	@Test
	void tabsCanBeBuilt() {
		assertEquals(4, new ShipTradesTab(ANALYSIS.trades()).getComponentCount() - 1);
		assertEquals(1, new ShipTradesTab(null).getComponentCount());
		assertEquals(6, new VictoryScoreTab(ANALYSIS.victory(), 2).getComponentCount());
		assertNull(new Gson().fromJson("{\"gameId\":1}", GameAnalysis.class).trades());
	}
}

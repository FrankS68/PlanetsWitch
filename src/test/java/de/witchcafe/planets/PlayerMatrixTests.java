package de.witchcafe.planets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;
import com.google.gson.internal.LinkedTreeMap;

import de.witchcafe.planets.PlayerMatrix.Participant;
import de.witchcafe.planets.PlayerMatrix.SharedGame;

/** made-up api answers, no network and no database */
class PlayerMatrixTests {

	private static final Participant ANNA = new Participant("1", "anna", "9");
	private static final Participant BERT = new Participant("2", "bert", "2");

	private static String entry(int game, int race, int rank, int joined, int left, int status, int turn, String created) {
		return String.format("""
				{"gameid":%d,"raceid":%d,"finishrank":%d,"turnjoined":%d,"turnleft":%d,"game":{"id":%d,"name":"Sector %d",
				"turn":%d,"status":%d,"statusname":"x","datecreated":"%sT00:00:00","dateended":"0001-01-01T00:00:00"}}""",
				game, race, rank, joined, left, game, game, turn, status, created);
	}

	private static LinkedTreeMap<String, Object> json(String text) {
		return new Gson().fromJson(text, LinkedTreeMap.class);
	}

	private static List<GameHistory> history(String... entries) {
		return PlayerMatrixService.parseHistory(json("{\"history\":[" + String.join(",", entries) + "]}"));
	}

	private static PlayerMatrix matrix(List<GameHistory> anna, List<GameHistory> bert) {
		return new PlayerMatrix("100", "Now", List.of(ANNA, BERT), Map.of("1", anna, "2", bert), 0);
	}

	@Test
	void sharedGamesNewestFirstAndSeenFromBothSides() {
		PlayerMatrix matrix = matrix(
				history(entry(10, 9, 1, 1, 0, 3, 80, "2024-01-01"), entry(11, 3, 2, 1, 0, 2, 20, "2026-01-01"),
						entry(12, 3, 2, 1, 0, 3, 50, "2025-01-01")),
				history(entry(10, 2, 4, 1, 30, 3, 80, "2024-01-01"), entry(11, 5, 0, 5, 0, 2, 20, "2026-01-01")));
		List<SharedGame> games = matrix.sharedGames(ANNA, BERT);
		assertEquals(List.of("11", "10"), games.stream().map(SharedGame::gameId).toList());
		assertEquals(16, games.get(0).turnsTogether());
		assertFalse(games.get(0).finished());
		assertNull(games.get(0).rankA());
		SharedGame old = games.get(1);
		assertEquals(30, old.turnsTogether());
		assertTrue(old.finished());
		assertEquals(List.of("9", "2", 1, 4), List.of(old.raceA(), old.raceB(), old.rankA(), old.rankB()));
		SharedGame mirrored = matrix.sharedGames(BERT, ANNA).get(1);
		assertEquals(List.of("2", "9", 4, 1), List.of(mirrored.raceA(), mirrored.raceB(), mirrored.rankA(), mirrored.rankB()));
	}

	@Test
	void replacementAfterTheOtherLeftDoesNotCount() {
		assertEquals(0, matrix(history(entry(10, 9, 5, 1, 10, 3, 80, "2024-01-01")),
				history(entry(10, 2, 1, 11, 0, 3, 80, "2024-01-01"))).sharedGames(ANNA, BERT).size());
	}

	@Test
	void theGameItselfDoesNotCount() {
		List<GameHistory> now = history(entry(100, 9, 0, 1, 0, 2, 12, "2026-11-01"));
		assertEquals(0, matrix(now, now).sharedGames(ANNA, BERT).size());
	}

	@Test
	void playerWhoCameBackCountsOnce() {
		List<SharedGame> games = matrix(
				history(entry(10, 9, 0, 1, 10, 3, 80, "2024-01-01"), entry(10, 4, 3, 21, 0, 3, 80, "2024-01-01")),
				history(entry(10, 2, 1, 1, 0, 3, 80, "2024-01-01"))).sharedGames(ANNA, BERT);
		assertEquals(1, games.size());
		assertEquals(70, games.get(0).turnsTogether());
		assertEquals("4", games.get(0).raceA());
	}

	@Test
	void brokenEntryIsSkippedButMissingHistoryIsAnError() {
		assertEquals(1, history("{\"gameid\":1}", entry(10, 9, 1, 1, 0, 3, 80, "2024-01-01")).size());
		assertThrows(IllegalStateException.class, () -> PlayerMatrixService.parseHistory(json("{\"success\":false}")));
	}

	private static List<String> winners(String event) {
		return PlayerMatrixService.parseWinners(json("""
				{"players":[{"accountid":1,"username":"anna","finishrank":2},{"accountid":2,"username":"bert","finishrank":1},
				{"accountid":0,"username":"dead","finishrank":1}],"events":[{"eventtype":5,"description":"x has won"}%s]}""".formatted(event)));
	}

	@Test
	void winnersComeFromTheEventAndOnlyWithoutItFromTheRank() {
		assertEquals(List.of("king greg vii", "bert"), winners(
				",{\"eventtype\":6,\"description\":\"@king+greg+vii and @bert have won  after 109 turns. Congratulations!\"}"));
		assertEquals(List.of("emir", "redwolfe", "maktub"), winners(
				",{\"eventtype\":6,\"description\":\"emir and redwolfe and maktub have won.The game has ended.\"}"));
		assertEquals(List.of("anna"), winners(",{\"eventtype\":6,\"description\":\"anna has won. The game has ended.\"}"));
		assertEquals(List.of("bert"), winners(""));
		assertThrows(IllegalStateException.class, () -> PlayerMatrixService.parseWinners(json("{\"success\":false}")));
	}

	@Test
	void slotsWithoutAccountAreSkipped() {
		List<?> slots = (List<?>) json("""
				{"players":[{"accountid":1,"username":"anna","raceid":9},{"accountid":0,"username":"open","raceid":1},
				{"accountid":7,"username":"dead","raceid":3},{"accountid":2,"username":"bert","raceid":2}]}""").get("players");
		assertEquals(List.of(ANNA, BERT), PlayerMatrixService.parseParticipants(slots, Map.of()));
	}

	@Test
	void eliminatedAndReplacedPlayersTakePart() {
		List<?> slots = (List<?>) json("{\"players\":[{\"id\":6,\"accountid\":0,\"username\":\"dead\",\"raceid\":6}]}").get("players");
		assertEquals(List.of(new Participant("1", "anna", "6"), new Participant("2", "bert", "6")),
				PlayerMatrixService.parseParticipants(slots, Map.of(6, List.of(
						new SlotOccupancy(6, "1", "anna", "6", 1, 9, "aufgegeben"),
						new SlotOccupancy(6, "3", "short visit", "6", 12, 12, "aufgegeben"),
						new SlotOccupancy(6, "2", "bert", "6", 17, 37, "ausgeschieden")))));
	}
}

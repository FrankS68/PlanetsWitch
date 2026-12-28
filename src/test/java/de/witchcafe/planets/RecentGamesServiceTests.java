package de.witchcafe.planets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.google.gson.Gson;
import com.google.gson.internal.LinkedTreeMap;

class RecentGamesServiceTests {

	private static final String GAME = """
			{"id": 668737, "name": "%s", "turn": %d, "status": %d, "statusname": "%s", "datecreated": "2026-01-28T10:59:38"}""";
	private static final LocalDate SINCE = LocalDate.of(2026, 6, 24);

	private final GamesService gamesService = mock(GamesService.class);
	private final PlayerRepository players = mock(PlayerRepository.class);
	private final RecentGamesService service = new RecentGamesService(gamesService, players);

	@BeforeEach
	void setUp() {
		when(gamesService.getPlanetsTemplate()).thenReturn(new AuthenticatedPlanetsRestTemplate("", ""));
		when(gamesService.saveOrUpdate(any())).thenAnswer(call -> call.getArgument(0));
		when(players.save(any())).thenAnswer(call -> call.getArgument(0));
		answer("account/history", String.format("{\"history\": [%s, %s, %s]}",
				entry(1, "2026-06-23T23:59:00"), entry(2, "2026-06-24T00:00:00"), entry(3, "2026-12-13T10:00:00")));
	}

	@Test
	void testOnlyRecentGamesAreLinked() {
		Player player = player("lomize", "42");
		when(players.findByName("lomize")).thenReturn(List.of(player));

		assertEquals(2, service.load(List.of("lomize"), List.of(), SINCE).newGames());
		assertEquals(List.of("2", "3"), player.getGamesPlayed().stream().map(link -> link.getGame().getGameId()).sorted().toList());
	}

	@Test
	void testNewStatusReplacesTheOldCopyOfTheGame() {
		Player player = player("lomize", "42");
		when(players.findByName("lomize")).thenReturn(List.of(player));
		service.load(List.of("lomize"), List.of(), SINCE);

		answer("account/history", String.format("{\"history\": [%s, %s]}", entry(2, "2026-06-24T00:00:00")
				.replace("\"Running\"", "\"Finished\"").replace("\"status\": 2", "\"status\": 3"), entry(3, "2026-12-13T10:00:00")));
		// a new instance, the first one does not ask again within the hour
		RecentGamesService.Result result = new RecentGamesService(gamesService, players).load(List.of("lomize"), List.of(), SINCE);

		assertEquals(0, result.newGames());
		assertEquals(1, result.newStatus());
		assertEquals(List.of("Finished", "Running"), player.getGamesPlayed().stream().map(link -> link.getGame().getStatusname()).sorted().toList());
	}

	@Test
	void testKnownOlderGameGetsItsNewStatus() {
		Player player = player("lomize", "42");
		Game old = Game.parse(new Gson().fromJson(GAME.formatted("Game 1", 4, 2, "Joining").replace("668737", "1"), LinkedTreeMap.class));
		player.linkGame(old, "7");
		when(players.findByName("lomize")).thenReturn(List.of(player));

		RecentGamesService.Result result = service.load(List.of("lomize"), List.of(), SINCE);
		assertEquals(2, result.newGames());
		assertEquals(1, result.newStatus());
		assertEquals(3, player.getGamesPlayed().size());
		assertTrue(player.getGamesPlayed().stream().allMatch(link -> "Running".equals(link.getGame().getStatusname())));
	}

	@Test
	void testUpdateFromTakesStatusAndTurnOnly() {
		Game stored = Game.parse(new Gson().fromJson(GAME.formatted("Old", 58, 2, "Running"), LinkedTreeMap.class));
		Game loaded = Game.parse(new Gson().fromJson(GAME.formatted("New", 78, 3, "Finished"), LinkedTreeMap.class));

		assertTrue(stored.updateFrom(loaded));
		assertEquals("Finished", stored.getStatusname());
		assertEquals("3.0", stored.status);
		assertEquals("78.0", stored.getTurn());
		assertEquals("Old", stored.getName());
		assertFalse(stored.updateFrom(loaded));
	}

	@Test
	void testFreshPlayerIsNotRequestedAgain() {
		Player player = player("lomize", "42");
		when(players.findByName("lomize")).thenReturn(List.of(player));
		when(players.findByAccountid("42")).thenReturn(player);

		assertEquals(2, service.load(List.of("lomize"), List.of("42"), SINCE).newGames());
		verify(gamesService, times(1)).getLinkedTreeMapFromUrl(contains("account/history"));
	}

	@Test
	void testEarlierDateIsLoadedInSpiteOfFreshPlayer() {
		Player player = player("lomize", "42");
		when(players.findByName("lomize")).thenReturn(List.of(player));

		assertEquals(2, service.load(List.of("lomize"), List.of(), SINCE).newGames());
		assertEquals(1, service.load(List.of("lomize"), List.of(), SINCE.minusMonths(6)).newGames());
		assertEquals(0, service.load(List.of("lomize"), List.of(), SINCE).newGames());
		verify(gamesService, times(2)).getLinkedTreeMapFromUrl(contains("account/history"));
	}

	@Test
	void testExactNameOfStoredPlayer() {
		when(players.findByNameIgnoreCase("lomize")).thenReturn(List.of(player("LoMize", "42")));

		assertEquals(Optional.of("LoMize"), service.exactName("lomize"));
		verify(gamesService, never()).getLinkedTreeMapFromUrl(any());
	}

	@Test
	void testExactNameFromPlanetsNu() {
		answer("username=lomize", "{\"account\": {\"id\": 175747, \"username\": \"LoMize\"}}");
		when(gamesService.getLinkedTreeMapFromUrl(contains("username=down"))).thenThrow(new IllegalStateException("down"));

		assertEquals(Optional.of("LoMize"), service.exactName("lomize"));
		assertEquals(Optional.empty(), service.exactName("nobody"));
		assertEquals(Optional.empty(), service.exactName("down"));
		verify(players, never()).save(any());
	}

	@Test
	void testUnknownPlayerIsLookedUpAtPlanetsNu() {
		when(players.findByName(any())).thenReturn(List.of());
		answer("loadprofile", "{\"account\": {\"id\": 175747, \"username\": \"lomize\"}}");

		RecentGamesService.Result result = service.load(List.of("lomize", "nobody"), List.of(), SINCE);
		assertEquals(2, result.newGames());
		assertEquals(List.of("nobody"), result.unknown());
		verify(gamesService).getLinkedTreeMapFromUrl(contains("accountid=175747"));
	}

	@Test
	void testFailureIsReported() {
		when(players.findByAccountid("42")).thenReturn(player("lomize", "42"));
		when(gamesService.getLinkedTreeMapFromUrl(any())).thenThrow(new IllegalStateException("down"));

		RecentGamesService.Result result = service.load(List.of(), List.of("42"), SINCE);
		assertEquals(List.of("42"), result.failed());
		assertTrue(result.unknown().isEmpty());
		verify(players, never()).save(any());
	}

	private void answer(String url, String json) {
		when(gamesService.getLinkedTreeMapFromUrl(contains(url))).thenReturn(new Gson().fromJson(json, LinkedTreeMap.class));
	}

	private static Player player(String name, String accountId) {
		Player player = new Player();
		player.setName(name);
		player.setAccountId(accountId);
		return player;
	}

	private static String entry(int gameId, String created) {
		return String.format("""
				{"gameid": %d, "raceid": 7, "finishrank": 0, "turnjoined": 1, "turnleft": 0,
				 "game": {"id": %d, "name": "Game %d", "turn": 5, "status": 2, "statusname": "Running",
				 "datecreated": "%s", "dateended": "0001-01-01T00:00:00"}}""", gameId, gameId, gameId, created);
	}
}

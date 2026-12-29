package de.witchcafe.planets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;

/** the events are shortened from real games; tools/occupancy.py follows the same rules */
class SlotOccupancyTests {

	private int id;

	private String event(int turn, int type, int slot, int account, String text) {
		return String.format("{\"id\":%d,\"turn\":%d,\"eventtype\":%d,\"playerid\":%d,\"accountid\":%d,\"description\":\"%s\"}",
				++id, turn, type, slot, account, text);
	}

	private static List<SlotOccupancy> parse(int slot, Map<?, ?> turnFile, String... events) {
		Map<?, ?> info = new Gson().fromJson("{\"game\":{\"turn\":68},\"players\":[{\"id\":6,\"raceid\":6,\"accountid\":0,\"username\":\"dead\"}],"
				+ "\"events\":[" + String.join(",", events) + "]}", Map.class);
		return SlotOccupancy.parse(info, turn -> turnFile).getOrDefault(slot, List.of());
	}

	private static String at(List<SlotOccupancy> stays, int turn) {
		return SlotOccupancy.reported(stays, turn).map(SlotOccupancy::username).orElse("-");
	}

	@Test
	void lastPlayedStayOfAPlayer() {
		SlotOccupancy first = new SlotOccupancy(6, "1", "anna", "6", 1, 9, "aufgegeben");
		SlotOccupancy back = new SlotOccupancy(3, "1", "anna", "3", 17, 37, null);
		SlotOccupancy lobby = new SlotOccupancy(4, "1", "anna", "4", 40, 40, "aufgegeben");
		SlotOccupancy other = new SlotOccupancy(6, "2", "bert", "6", 10, 50, null);
		Map<Integer, List<SlotOccupancy>> all = Map.of(6, List.of(first, other), 3, List.of(back), 4, List.of(lobby));
		assertEquals(back, SlotOccupancy.lastOf("Anna", all).orElseThrow());
		assertEquals(true, SlotOccupancy.lastOf("carl", all).isEmpty());
	}

	@Test
	void threePlayersOnOneSlot() {
		List<SlotOccupancy> stays = parse(6, null,
				event(1, 3, 6, 1, "spin has joined the game in slot 6 as The Cyborg."),
				event(23, 8, 6, 1, "spin has resigned from The Cyborg."),
				event(23, 3, 6, 2, "grobhammer  has joined the game in slot 6 as The Cyborg."),
				event(30, 10, 6, 2, "grobhammer  has been dropped from The Cyborg after missing three turns."),
				event(34, 3, 6, 3, "rend draget has joined the game in slot 6 as The Cyborg."));
		assertEquals("spin 1–23, grobhammer 23–30, rend draget 34–68", SlotOccupancy.describe(stays));
		assertEquals("6", stays.get(1).raceid());
		// a change shows one turn later in the scores
		assertEquals(List.of("spin", "spin", "grobhammer", "grobhammer", "-", "-", "rend draget"),
				List.of(at(stays, 1), at(stays, 23), at(stays, 24), at(stays, 30), at(stays, 31), at(stays, 34), at(stays, 35)));
	}

	@Test
	void eliminatedPlayerKeepsTheSlot() {
		List<SlotOccupancy> stays = parse(6, null, event(1, 3, 6, 1, "anna has joined the game in slot 6 as The Cyborg."),
				event(39, 7, 6, 1, "The Cyborg in slot 6 are now dead."));
		assertEquals("ausgeschieden", stays.get(0).end());
		assertEquals("anna", at(stays, 50));
		assertEquals("anna", SlotOccupancy.describe(stays));
	}

	@Test
	void backWithinTheSameTurnIsOneStay() {
		List<SlotOccupancy> stays = parse(6, null, event(1, 3, 6, 1, "anna has joined the game in slot 6 as The Cyborg."),
				event(5, 8, 6, 1, "anna has resigned from The Cyborg."), event(5, 3, 6, 1, "anna has joined the game in slot 6 as The Cyborg."));
		assertEquals(1, stays.size());
		assertEquals("anna", SlotOccupancy.describe(stays));
	}

	@Test
	void oldGamesNameTheSlotOnlyInTheText() {
		List<SlotOccupancy> stays = parse(4, null, event(1, 3, 0, 1, "tom has joined the game in slot 4 as The Fascist Empire."),
				event(39, 8, 0, 1, "tom has resigned from The Fascist Empire."));
		assertEquals(List.of(new SlotOccupancy(4, "1", "tom", "4", 1, 39, "aufgegeben")), stays);
	}

	@Test
	void teamMemberIsNamedByTheTurnFile() {
		String join = event(1, 3, 6, 7, "The Black Beasts have joined the game in slot 6.");
		Map<?, ?> turnFile = new Gson().fromJson("{\"rst\":{\"players\":[{\"accountid\":7,\"username\":\"robber baron\"}]}}", Map.class);
		assertEquals("robber baron", parse(6, turnFile, join).get(0).username());
		assertEquals("The Black Beasts", parse(6, null, join).get(0).username());
		assertEquals("6", parse(6, null, join).get(0).raceid());
	}
}

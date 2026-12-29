package de.witchcafe.planets;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * One player on one slot of a game from turn "from" to turn "to". A slot can have several players
 * one after the other, and a player can come back. Same rules as tools/occupancy.py: a change in
 * turn T shows in the scores and reports of turn T+1 for the first time.
 *
 * @param end why the stay ended, null if the player stayed until the end or still plays
 */
public record SlotOccupancy(int slot, String accountid, String username, String raceid, int from, int to, String end) {

	private static final int JOINED = 3, SLOT_DEAD = 7, RESIGNED = 8, DROPPED = 10;
	private static final String ELIMINATED = "ausgeschieden";
	private static final Map<Integer, String> ENDS = Map.of(RESIGNED, "aufgegeben", DROPPED, "entfernt", SLOT_DEAD, ELIMINATED);
	/** teams "have joined", without race */
	private static final Pattern JOIN_TEXT = Pattern.compile("(.+?) ha(?:s|ve) joined the game in slot (\\d+)(?: as (?:The )?(.+?)\\.?$)?");
	/** names in the events; "Fascist Empire" is from older games */
	private static final Map<String, String> RACE_IDS = Map.ofEntries(Map.entry("Solar Federation", "1"),
			Map.entry("Lizard Alliance", "2"), Map.entry("Empire of the Birds", "3"), Map.entry("Hordes of Fury", "4"),
			Map.entry("Fascist Empire", "4"), Map.entry("Privateer Bands", "5"), Map.entry("Cyborg", "6"),
			Map.entry("Crystal Confederation", "7"), Map.entry("Evil Empire", "8"), Map.entry("Robotic Imperium", "9"),
			Map.entry("Rebel Confederation", "10"), Map.entry("Missing Colonies of Man", "11"), Map.entry("Horwasp Plague", "12"));

	/** gave orders for at least one turn */
	public boolean played() {
		return end == null || to > from;
	}

	/** where this player played last; a player can come back, also on another slot */
	public static Optional<SlotOccupancy> lastOf(String username, Map<Integer, List<SlotOccupancy>> occupancies) {
		return occupancies.values().stream().flatMap(List::stream)
				.filter(stay -> stay.played() && username.equalsIgnoreCase(stay.username()))
				.max(Comparator.comparingInt(SlotOccupancy::to));
	}

	/** e.g. "1–9" */
	public String turns() {
		return from == to ? String.valueOf(from) : from + "–" + to;
	}

	private SlotOccupancy until(int turn, String reason) {
		return new SlotOccupancy(slot, accountid, username, raceid, from, turn, reason);
	}

	/**
	 * All stays by slot, also those without a played turn, in order.
	 *
	 * @param info     answer of game/loadinfo
	 * @param turnFile returns the answer of game/loadturn for a turn. The events of team games only name
	 *                 the team; members no longer in the game are looked up there. May be null
	 */
	public static Map<Integer, List<SlotOccupancy>> parse(Map<?, ?> info, IntFunction<Map<?, ?>> turnFile) {
		int lastTurn = info.get("game") instanceof Map<?, ?> game ? number(game, "turn") : 0;
		Map<Integer, String> raceBySlot = new HashMap<>();
		Map<String, String> current = new HashMap<>();
		for (Map<?, ?> player : maps(info.get("players"))) {
			raceBySlot.put(number(player, "id"), String.valueOf(number(player, "raceid")));
			current.putAll(username(player));
		}
		Map<Integer, List<SlotOccupancy>> stays = new TreeMap<>();
		Map<Integer, Map<String, String>> turnNames = new HashMap<>();
		List<Map<?, ?>> events = new ArrayList<>(maps(info.get("events")));
		events.sort(Comparator.comparingInt((Map<?, ?> event) -> number(event, "turn")).thenComparingInt(event -> number(event, "id")));
		for (Map<?, ?> event : events) {
			int type = number(event, "eventtype");
			int turn = number(event, "turn");
			String account = String.valueOf(number(event, "accountid"));
			if (type != JOINED && !ENDS.containsKey(type)) {
				continue;
			}
			Matcher join = JOIN_TEXT.matcher(String.valueOf(event.get("description")));
			boolean joined = type == JOINED && join.find();
			if (type == JOINED && !joined) {
				continue;
			}
			int slot = number(event, "playerid");
			if (slot == 0) {
				// the oldest games name the slot only in the text, and only when somebody joins
				slot = joined ? Integer.parseInt(join.group(2)) : stays.values().stream().map(SlotOccupancy::last)
						.filter(stay -> stay.end == null && stay.accountid.equals(account)).map(SlotOccupancy::slot).findFirst().orElse(0);
				if (slot == 0) {
					continue;
				}
			}
			List<SlotOccupancy> ofSlot = stays.get(slot);
			SlotOccupancy last = ofSlot == null ? null : last(ofSlot);
			if (!joined) {
				if (last != null && last.end == null) {
					ofSlot.set(ofSlot.size() - 1, last.until(turn, ENDS.get(type)));
				}
				continue;
			}
			if (last != null && last.accountid.equals(account) && (last.end == null || last.to == turn)) {
				// left and came back within one turn
				ofSlot.set(ofSlot.size() - 1, last.until(lastTurn, null));
				continue;
			}
			if (last != null && last.end == null) {
				ofSlot.set(ofSlot.size() - 1, last.until(turn, "abgelöst"));
			}
			String name = join.group(1);
			if (String.valueOf(event.get("description")).contains(" have joined ")) {
				name = current.get(account);
				if (name == null && turnFile != null) {
					name = turnNames.computeIfAbsent(turn, key -> usernames(turnFile.apply(key + 1))).get(account);
				}
				name = name == null ? join.group(1) : name;
			}
			String race = join.group(3) == null ? null : RACE_IDS.get(join.group(3));
			stays.computeIfAbsent(slot, key -> new ArrayList<>()).add(new SlotOccupancy(slot, account, name.strip(),
					race != null ? race : raceBySlot.getOrDefault(slot, "0"), turn, lastTurn, null));
		}
		return stays;
	}

	private static Map<String, String> usernames(Map<?, ?> turnFile) {
		Map<String, String> names = new HashMap<>();
		if (turnFile != null && turnFile.get("rst") instanceof Map<?, ?> data) {
			maps(data.get("players")).forEach(player -> names.putAll(username(player)));
		}
		return names;
	}

	/** account id to name, empty for eliminated players and open slots */
	private static Map<String, String> username(Map<?, ?> player) {
		String name = String.valueOf(player.get("username"));
		int account = number(player, "accountid");
		return account == 0 || List.of("dead", "open", "").contains(name) ? Map.of() : Map.of(String.valueOf(account), name);
	}

	/** whose orders led to the scores of this turn, empty if nobody played the slot; an eliminated player keeps the rest of it */
	public static Optional<SlotOccupancy> reported(List<SlotOccupancy> stays, int turn) {
		List<SlotOccupancy> before = stays.stream().filter(SlotOccupancy::played).filter(stay -> stay.from < Math.max(turn, 2)).toList();
		return before.isEmpty() ? Optional.empty()
				: Optional.of(last(before)).filter(stay -> stay.end == null || ELIMINATED.equals(stay.end) || turn <= stay.to);
	}

	/** e.g. "spin 1–23, grobhammer 23–30"; only the name if one player had the slot all the time */
	public static String describe(List<SlotOccupancy> stays) {
		List<SlotOccupancy> played = stays.stream().filter(SlotOccupancy::played).toList();
		if (played.size() == 1 && played.get(0).from <= 1 && (played.get(0).end == null || ELIMINATED.equals(played.get(0).end))) {
			return played.get(0).username;
		}
		return played.stream().map(stay -> stay.username + " " + stay.turns()).collect(Collectors.joining(", "));
	}

	private static SlotOccupancy last(List<SlotOccupancy> stays) {
		return stays.get(stays.size() - 1);
	}

	private static List<Map<?, ?>> maps(Object list) {
		return list instanceof List<?> entries
				? entries.stream().filter(Map.class::isInstance).<Map<?, ?>>map(Map.class::cast).toList() : List.of();
	}

	/** gson reads every number as double */
	private static int number(Map<?, ?> values, String key) {
		return values.get(key) instanceof Number number ? number.intValue() : 0;
	}
}

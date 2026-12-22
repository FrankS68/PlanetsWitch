package de.witchcafe.planets;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Who of the players of one game has played with whom before.
 *
 * @param histories    account id to account history; players whose history could not be loaded are missing
 * @param skippedSlots slots without a known account (eliminated, open or anonymous)
 */
public record PlayerMatrix(String gameId, String gameName, List<Participant> participants,
		Map<String, List<GameHistory>> histories, int skippedSlots) {

	public record Participant(String accountid, String username, String raceid) {
	}

	/** ranks are null unless the game is finished: the api also sends interim ranks of running games */
	public record SharedGame(String gameId, String name, Date created, boolean finished, int turnsTogether,
			String raceA, String raceB, Integer rankA, Integer rankB) {
	}

	public boolean hasHistory(Participant player) {
		return histories.containsKey(player.accountid());
	}

	/**
	 * Other games both players were in during the same turns, newest first. A replacement who joined
	 * after the other one left does not count, nor does the game of the matrix itself.
	 */
	public List<SharedGame> sharedGames(Participant a, Participant b) {
		Map<String, List<GameHistory>> gamesOfB = histories.getOrDefault(b.accountid(), List.of()).stream()
				.collect(Collectors.groupingBy(GameHistory::getGameid));
		// a player who left and came back has several entries for one game
		Map<String, List<GameHistory>> gamesOfA = histories.getOrDefault(a.accountid(), List.of()).stream()
				.collect(Collectors.groupingBy(GameHistory::getGameid));
		List<SharedGame> shared = new ArrayList<>();
		gamesOfA.forEach((id, entriesA) -> {
			List<GameHistory> entriesB = gamesOfB.get(id);
			if (entriesB == null || id.equals(gameId)) {
				return;
			}
			TreeSet<Integer> turns = turns(entriesA);
			turns.retainAll(turns(entriesB));
			if (turns.isEmpty()) {
				return;
			}
			GameHistory lastA = last(entriesA);
			GameHistory lastB = last(entriesB);
			boolean finished = Integer.valueOf(3).equals(lastA.gameStatus);
			shared.add(new SharedGame(id, lastA.game.getName(), lastA.game.getDatecreated(), finished, turns.size(),
					lastA.raceid, lastB.raceid, finished ? rank(lastA) : null, finished ? rank(lastB) : null));
		});
		shared.sort(Comparator.comparing(SharedGame::created, Comparator.nullsFirst(Comparator.naturalOrder())).reversed());
		return shared;
	}

	private static GameHistory last(List<GameHistory> entries) {
		return entries.stream().max(Comparator.comparing(entry -> entry.turnjoined)).orElseThrow();
	}

	private static Integer rank(GameHistory entry) {
		return entry.finishrank != null && entry.finishrank > 0 ? entry.finishrank : null;
	}

	/** turnleft is 0 for players who stayed */
	private static TreeSet<Integer> turns(List<GameHistory> entries) {
		TreeSet<Integer> turns = new TreeSet<>();
		for (GameHistory entry : entries) {
			int end = entry.turnleft > 0 ? entry.turnleft : (int) Double.parseDouble(entry.game.getTurn());
			for (int turn = Math.max(1, entry.turnjoined); turn <= end; turn++) {
				turns.add(turn);
			}
		}
		return turns;
	}
}

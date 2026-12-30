package de.witchcafe.planets;

import java.util.List;
import java.util.Map;

/**
 * Analysis of one player (slot) in a game archive, written by tools/game_analysis.py
 * as data/analysis/game{gameId}-slot{slot}.json; further players of the slot get their account id appended.
 */
public record GameAnalysis(
		long gameId,
		String gameName,
		int slot,
		String username,
		String race,
		int turns,
		Integer finishRank,
		String generated,
		Milestones milestones,
		List<EconomyTurn> economy,
		List<TechChange> tech,
		List<ShipBuild> builds,
		List<Contact> contacts,
		List<Message> messages,
		List<ShipTrade> trades,
		VictoryScore victory) {

	/**
	 * A ship that changed hands between the analysed player and another one. direction is "in" or "out", kind is
	 * "übergeben" (given away on purpose) or "gekapert". The list is null in files written before 2026-12-30.
	 */
	public record ShipTrade(int turn, int shipId, String name, String hull, String engine, boolean warship,
			String direction, String kind, int slot, String username, String race) {

		public boolean given() {
			return "übergeben".equals(kind);
		}

		public boolean incoming() {
			return "in".equals(direction);
		}
	}

	/** null if the game has another win condition; needed: points to win alone, neededTwo: as a team of two */
	public record VictoryScore(int needed, int neededTwo, int pointsPerTitle, List<VictoryPlayer> players, List<TitleSpan> titles) {
	}

	/** points at the end; the name is the last player of the slot */
	public record VictoryPlayer(int slot, String username, String race, int points, int peakPoints, int peakTurn, List<PointsTurn> curve) {
	}

	public record PointsTurn(int turn, int points) {
	}

	/** who held a title in the turns from to to */
	public record TitleSpan(String title, int slot, String username, String race, int from, int to) {
	}

	public record Milestones(
			Integer firstWarshipTurn,
			String firstWarship,
			int freightersBeforeFirstWarship,
			Integer firstOwnMessageTurn,
			int contactsWritten,
			Map<String, EconomyTurn> opening) {
	}

	public record EconomyTurn(
			int turn, int planets, long clans, int mines, int factories, int defense,
			long megacredits, long supplies, long neutronium, long duranium, long tritanium, long molybdenum,
			double colonistTaxAvg, int ships, int warships, int freighters, int starbases) {
	}

	public record TechChange(int turn, int starbaseId, int planetId, int hull, int engine, int beam, int torpedo) {
	}

	/** origin is "start", "gebaut" (appeared at an own starbase) or "übernommen" (captured or given) */
	public record ShipBuild(
			int turn, int shipId, String name, String hull, String engine,
			int beams, String beam, int launchers, String torpedo, int bays, boolean warship, String origin) {
	}

	public record Contact(
			int slot, String username, String race, Integer firstMessageTurn, int sent, int received,
			Integer ambassadorSentTurn, Integer ambassadorReceivedTurn) {
	}

	/**
	 * direction is "out" (written by the analysed player) or "in", recipients are the others in both cases. The
	 * messages are in the order of writing; id is null in files written before 2026-12-25, there the incoming
	 * messages of a turn come first
	 */
	public record Message(Long id, int turn, String direction, int slot, String username, String text, List<String> recipients) {
	}

	public String getLabel() {
		return String.format("%s [%d] – %s (%s)", gameName, gameId, username, race);
	}
}

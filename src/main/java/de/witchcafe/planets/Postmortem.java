package de.witchcafe.planets;

import java.util.List;

/**
 * Post mortem of one player in one finished game, written by tools/postmortem.py as
 * data/analysis/postmortem-game{gameId}-slot{slot}.json (further players of the slot get
 * their account id appended). The text comes from Claude
 * (tools/dossier_run.py) and is null until that run has finished.
 */
public record Postmortem(
		long gameId,
		String gameName,
		String gameType,
		int slot,
		String username,
		String race,
		String outcome,
		List<String> winners,
		int players,
		int turns,
		int turnJoined,
		int lastTurn,
		Integer turnsMissed,
		String generated,
		int peakPlanets,
		Integer peakPlanetsTurn,
		int mineHits,
		List<Opponent> opponents,
		List<Partnership> partnerships,
		List<Loss> losses,
		List<PlanetChange> planetChanges,
		List<Scores> scores,
		Text text) {

	public record Opponent(int slot, String username, String race, int battles, Integer firstBattleTurn, int shipsLost,
			int shipsDestroyed, int planetsLost, int planetsWon) {
	}

	/**
	 * Two players who had granted each other safe passage or more; own: the analysed player was one of them,
	 * attackers: who of the two fought the analysed player meanwhile, end: null if it lasted until the end.
	 * The list is null in files written before 2026-12-29.
	 */
	public record Partnership(List<String> players, boolean own, List<Step> steps, Integer end, List<String> attackers) {
	}

	public record Step(int turn, String level) {
	}

	/** opponent and opponentName are empty if no opponent was involved */
	public record Loss(int turn, int shipId, String hull, boolean warship, String cause, String opponentName) {
	}

	public record PlanetChange(int turn, int planetId, String planet, boolean won, String opponentName) {
	}

	/** occupants is null in files written before 2026-12-24 */
	public record Scores(int slot, String username, String race, boolean winner, List<Occupant> occupants, List<Point> curve) {
	}

	/** end is null if the player stayed until the end */
	public record Occupant(String username, int from, int to, String end) {
	}

	public record Point(int turn, int planets, int warships, int starbases, long military) {
	}

	/** developments, opponents and coalitions are null in texts written before 2026-12-29 */
	public record Text(List<String> summary, List<String> developments, List<OpponentText> opponents, Coalitions coalitions,
			List<TurningPoint> turningPoints, List<String> strengths, List<String> mistakes, List<String> lessons, String written) {
	}

	/** how an opponent worked */
	public record OpponentText(String username, String text) {
	}

	/** whether others stood together against the player; verdict: belegt, wahrscheinlich or nicht erkennbar */
	public record Coalitions(String verdict, List<String> text) {
	}

	public record TurningPoint(int turn, String title, String text) {
	}
}

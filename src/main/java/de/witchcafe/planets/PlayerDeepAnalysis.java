package de.witchcafe.planets;

import java.util.List;

/**
 * Deeper analysis of a player's communication and play style, written by
 * tools/player_deep_analysis.py as data/analysis/player-{username}-deep.json from the player's
 * own turn files (game/loadturn). notes are paragraphs written by Aletheia.
 */
public record PlayerDeepAnalysis(
		String username,
		String generated,
		List<String> notes,
		List<DeepGame> games,
		List<StrategyQuote> strategyQuotes,
		int strategyQuotesTotal) {

	public record DeepGame(
			long gameId,
			String gameName,
			int slot,
			String race,
			String outcome,
			String category,
			int players,
			int turnsAnalysed,
			Communication communication,
			Behaviour behaviour) {

		public String getLabel() {
			return String.format("%s [%d]", gameName, gameId);
		}
	}

	/** initiated: personal contacts where the player wrote first; answeredShare: share of writers who got an answer */
	public record Communication(
			int sent,
			int received,
			int contactsWritten,
			int otherPlayers,
			Integer firstOwnMessageTurn,
			int initiated,
			int contacts,
			Double answeredShare,
			double wordsPerMessage,
			int broadcasts,
			int sentEarly,
			List<Recipient> topRecipients) {
	}

	public record Recipient(String username, int messages) {
	}

	public record Behaviour(
			Integer firstWarshipTurn,
			String firstWarship,
			int freightersBeforeFirstWarship,
			int warshipsBuilt,
			int freightersBuilt,
			int captured,
			List<HullCount> topHulls,
			Double taxAt20,
			Integer planetsAt30,
			Integer starbasesAt30,
			Integer factoriesAt30,
			Integer hullTech10Turn,
			Integer engineTech10Turn,
			Integer beamTech10Turn,
			Integer torpedoTech10Turn) {
	}

	public record HullCount(String hull, int count) {
	}

	/** direction is "out" (written by the player) or "in"; with are the recipients or the sender */
	public record StrategyQuote(
			long gameId, String gameName, int turn, String direction, List<String> with, List<String> keywords, String text) {
	}
}

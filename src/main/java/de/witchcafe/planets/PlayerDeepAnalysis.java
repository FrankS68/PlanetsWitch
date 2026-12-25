package de.witchcafe.planets;

import java.util.List;

/**
 * Deeper analysis of a player's communication and play style, written by
 * tools/player_deep_analysis.py as data/analysis/player-{username}-deep.json from the player's
 * own turn files (game/loadturn). notes are paragraphs written by Aletheia, answers her answers
 * to the questions of {@link DeepQuestionService}. dataSince is when the set of games last changed.
 */
public record PlayerDeepAnalysis(
		String username,
		String generated,
		String dataSince,
		List<String> notes,
		String notesDataSince,
		List<Answer> answers,
		List<DeepGame> games,
		List<StrategyQuote> strategyQuotes,
		int strategyQuotesTotal) {

	/** Aletheia's answer to a question; outdated when its dataSince differs from the dossier's */
	public record Answer(String questionId, String text, String answered, String dataSince) {
	}

	/** the answer to the question, if Aletheia wrote one */
	public java.util.Optional<Answer> answer(String questionId) {
		return answers == null ? java.util.Optional.empty()
				: answers.stream().filter(answer -> questionId.equals(answer.questionId())).findFirst();
	}

	public boolean isCurrent(Answer answer) {
		return answer.dataSince() != null && answer.dataSince().equals(dataSince);
	}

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

	/** a message that mentions plans and strategies; direction is "out" (written by the player) or "in"; with are the recipients or the sender */
	public record StrategyQuote(
			long gameId, String gameName, int turn, String direction, List<String> with, List<String> keywords, String text) {
	}
}

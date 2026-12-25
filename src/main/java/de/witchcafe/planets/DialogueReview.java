package de.witchcafe.planets;

import java.util.List;

/**
 * Review of the messages one player exchanged in one finished game, written by tools/dialogue.py as
 * data/analysis/dialogue-game{gameId}-slot{slot}.json (further players of the slot get their account id
 * appended). review comes from Claude (tools/dossier_run.py) and is null until that run has finished.
 * The messages themselves are in the {@link GameAnalysis}.
 */
public record DialogueReview(long gameId, int slot, String username, String generated, Review review) {

	public record Review(List<String> summary, List<Finding> findings, String written) {
	}

	/**
	 * kind is Widerspruch, Wort und Tat, Kurswechsel or Auffälligkeit, confidence is belegt, wahrscheinlich or
	 * unsicher; messages are the ids of the messages it is based on, turn is that of the last one
	 */
	public record Finding(String kind, String player, String confidence, String title, String text, int turn,
			List<Long> messages) {
	}
}

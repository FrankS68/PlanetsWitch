package de.witchcafe.planets;

/**
 * A question the deep player analyses (dossiers) answer, kept in data/analysis/deep-questions.json.
 * kind "auto": answered by the numbers of tools/player_deep_analysis.py, section names where;
 * kind "aletheia": answered by Aletheia per dossier in the "answers" of player-{name}-deep.json.
 * origin is "standard" (built in) or "frank" (added on the questions page).
 */
public record DeepQuestion(
		String id,
		String text,
		String kind,
		String origin,
		String section,
		String added,
		boolean active) {

	public static final String AUTO = "auto";
	public static final String ALETHEIA = "aletheia";

	public boolean isAuto() {
		return AUTO.equals(kind);
	}

	public DeepQuestion withActive(boolean value) {
		return new DeepQuestion(id, text, kind, origin, section, added, value);
	}
}

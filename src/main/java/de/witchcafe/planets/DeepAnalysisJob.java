package de.witchcafe.planets;

import java.util.Set;
import java.util.TreeSet;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Keeps the player analyses current: once a day it reruns tools/player_analysis.py for every
 * analysed player and tools/player_deep_analysis.py for every player with a dossier. Games
 * analysed before come from their files, so only newly finished games are loaded from planets.nu.
 * Aletheia's assessment, notes and answers are kept by the scripts; when new games come in, the
 * dossier's dataSince changes and Aletheia renews her answers. Time: planets.deep-analysis.cron
 * (default 05:30, before Aletheia's run at 09:30).
 */
@Component
public class DeepAnalysisJob {

	private final GameAnalysisService analysisService;

	DeepAnalysisJob(GameAnalysisService analysisService) {
		this.analysisService = analysisService;
	}

	@Scheduled(cron = "${planets.deep-analysis.cron:0 30 5 * * *}")
	public void refreshDaily() {
		Set<String> deep = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		analysisService.findAllDeep().forEach(analysis -> deep.add(analysis.username()));
		Set<String> players = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		analysisService.findAllPlayers().forEach(analysis -> players.add(analysis.username()));
		players.addAll(deep);
		for (String username : players) {
			try {
				analysisService.runPlayerAnalysis(username);
				if (deep.contains(username)) {
					analysisService.runPlayerDeepAnalysis(username);
				}
				System.out.println(String.format("refreshed player analysis of %s%s", username,
						deep.contains(username) ? " with dossier" : ""));
			}
			catch (Exception exc) {
				System.err.println(String.format("refreshing player analysis of %s failed: %s", username, exc.getMessage()));
			}
		}
	}
}

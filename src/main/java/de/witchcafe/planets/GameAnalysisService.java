package de.witchcafe.planets;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.google.gson.Gson;

/**
 * Reads the analyses of the game archives that tools/game_analysis.py writes to data/analysis.
 */
@Service
public class GameAnalysisService {

	private final Path analysisDir;
	private final String python;
	private final Gson gson = new Gson();

	GameAnalysisService(@Value("${planetswitch.analysis-dir:data/analysis}") String analysisDir,
			@Value("${planetswitch.python:python}") String python) {
		this.analysisDir = Path.of(analysisDir);
		this.python = python;
	}

	/**
	 * Runs tools/player_analysis.py for the player (needs only api.planets.nu) and returns its output.
	 * An assessment already written into the player's file is kept by the script.
	 */
	public String runPlayerAnalysis(String username) throws IOException, InterruptedException {
		Process process = new ProcessBuilder(python, "-I", "tools/player_analysis.py", username)
				.redirectErrorStream(true).start();
		process.getOutputStream().close();
		String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
		if (!process.waitFor(5, TimeUnit.MINUTES) || process.exitValue() != 0) {
			throw new IOException(String.format("player analysis of %s failed: %s", username, output));
		}
		return output;
	}

	/**
	 * Runs tools/player_deep_analysis.py (loads the player's own turn files of the last games from
	 * api.planets.nu, about a minute) and returns its output. Needs the player analysis first;
	 * Aletheia's notes in the deep file are kept by the script.
	 */
	public String runPlayerDeepAnalysis(String username) throws IOException, InterruptedException {
		Process process = new ProcessBuilder(python, "-I", "tools/player_deep_analysis.py", username)
				.redirectErrorStream(true).start();
		process.getOutputStream().close();
		String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
		if (!process.waitFor(15, TimeUnit.MINUTES) || process.exitValue() != 0) {
			throw new IOException(String.format("deep player analysis of %s failed: %s", username, output));
		}
		return output;
	}

	/** the deep analysis of the player (tools/player_deep_analysis.py), empty if it was not run yet */
	public Optional<PlayerDeepAnalysis> findDeep(String username) {
		Path file = analysisDir.resolve(String.format("player-%s-deep.json",
				username.toLowerCase().replaceAll("[^a-z0-9_-]+", "_")));
		if (!Files.isRegularFile(file)) {
			return Optional.empty();
		}
		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			return Optional.ofNullable(gson.fromJson(reader, PlayerDeepAnalysis.class));
		}
		catch (Exception exc) {
			System.err.println(String.format("reading deep player analysis %s failed: %s", file, exc.getMessage()));
			return Optional.empty();
		}
	}

	/** all deep player analyses (dossiers), sorted by username */
	public List<PlayerDeepAnalysis> findAllDeep() {
		List<PlayerDeepAnalysis> analyses = new ArrayList<>();
		if (!Files.isDirectory(analysisDir)) {
			return analyses;
		}
		try (Stream<Path> files = Files.list(analysisDir)) {
			files.filter(file -> file.getFileName().toString().matches("player-.+-deep\\.json")).forEach(file -> {
				try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
					analyses.add(gson.fromJson(reader, PlayerDeepAnalysis.class));
				}
				catch (Exception exc) {
					System.err.println(String.format("reading deep player analysis %s failed: %s", file, exc.getMessage()));
				}
			});
		}
		catch (IOException exc) {
			System.err.println(String.format("listing %s failed: %s", analysisDir, exc.getMessage()));
		}
		analyses.sort(Comparator.comparing(PlayerDeepAnalysis::username, String.CASE_INSENSITIVE_ORDER));
		return analyses;
	}

	/** the analysis of one player on a slot of a game, from an archive or from the deep player analysis */
	public Optional<GameAnalysis> find(long gameId, int slot, String username) {
		return read(String.format("game%d-slot%d", gameId, slot), GameAnalysis.class).stream()
				.filter(analysis -> isSame(username, analysis.username())).findFirst();
	}

	/** the post mortem of one player on a slot of a finished game, empty if there is none yet */
	public Optional<Postmortem> findPostmortem(long gameId, int slot, String username) {
		return read(String.format("postmortem-game%d-slot%d", gameId, slot), Postmortem.class).stream()
				.filter(post -> isSame(username, post.username())).findFirst();
	}

	/** ids of the games with a post mortem of this player */
	public Set<String> findPostmortemGames(String username) {
		return read("postmortem-game\\d+-slot\\d+", Postmortem.class).stream()
				.filter(post -> isSame(username, post.username())).map(post -> String.valueOf(post.gameId()))
				.collect(Collectors.toSet());
	}

	/** the review of a player's messages in a finished game, empty if there is none yet */
	public Optional<DialogueReview> findDialogue(long gameId, int slot, String username) {
		return read(String.format("dialogue-game%d-slot%d", gameId, slot), DialogueReview.class).stream()
				.filter(dialogue -> isSame(username, dialogue.username())).findFirst();
	}

	/** the analyses of all players in a game, sorted by slot */
	public List<GameAnalysis> findByGame(long gameId) {
		return read(String.format("game%d-slot\\d+", gameId), GameAnalysis.class).stream()
				.sorted(Comparator.comparingInt(GameAnalysis::slot)).toList();
	}

	private static boolean isSame(String username, String other) {
		return username != null && other != null && username.strip().equalsIgnoreCase(other.strip());
	}

	/** the files whose name matches; further players of the same slot have their account id appended */
	private <T> List<T> read(String name, Class<T> type) {
		if (!Files.isDirectory(analysisDir)) {
			return List.of();
		}
		Pattern pattern = Pattern.compile(name + "(-\\d+)?\\.json");
		List<T> results = new ArrayList<>();
		try (Stream<Path> files = Files.list(analysisDir)) {
			files.filter(file -> pattern.matcher(file.getFileName().toString()).matches()).sorted().forEach(file -> {
				try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
					results.add(gson.fromJson(reader, type));
				}
				catch (Exception exc) {
					System.err.println(String.format("reading %s failed: %s", file, exc.getMessage()));
				}
			});
		}
		catch (IOException exc) {
			System.err.println(String.format("listing %s failed: %s", analysisDir, exc.getMessage()));
		}
		return results;
	}

	public Path getAnalysisDir() {
		return analysisDir;
	}

	/** all analyses, newest game first */
	public List<GameAnalysis> findAll() {
		return read("game\\d+-slot\\d+", GameAnalysis.class).stream()
				.sorted(Comparator.comparingLong(GameAnalysis::gameId).reversed().thenComparingInt(GameAnalysis::slot)).toList();
	}

	/** the analysis of one player (upper and lower case do not matter), empty if there is none yet */
	public Optional<PlayerAnalysis> findPlayer(String username) {
		return findAllPlayers().stream().filter(analysis -> isSame(username, analysis.username())).findFirst();
	}

	/** all player analyses (tools/player_analysis.py), sorted by username */
	public List<PlayerAnalysis> findAllPlayers() {
		List<PlayerAnalysis> analyses = new ArrayList<>();
		if (!Files.isDirectory(analysisDir)) {
			return analyses;
		}
		try (Stream<Path> files = Files.list(analysisDir)) {
			files.filter(file -> file.getFileName().toString().matches("player-.+\\.json")
					&& !file.getFileName().toString().endsWith("-deep.json")).forEach(file -> {
				try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
					analyses.add(gson.fromJson(reader, PlayerAnalysis.class));
				}
				catch (Exception exc) {
					System.err.println(String.format("reading player analysis %s failed: %s", file, exc.getMessage()));
				}
			});
		}
		catch (IOException exc) {
			System.err.println(String.format("listing %s failed: %s", analysisDir, exc.getMessage()));
		}
		analyses.sort(Comparator.comparing(PlayerAnalysis::username, String.CASE_INSENSITIVE_ORDER));
		return analyses;
	}
}

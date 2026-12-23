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
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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

	/** the analysis of one slot in a game, from an archive or from the deep player analysis */
	public Optional<GameAnalysis> find(long gameId, int slot) {
		Path file = analysisDir.resolve(String.format("game%d-slot%d.json", gameId, slot));
		if (!Files.isRegularFile(file)) {
			return Optional.empty();
		}
		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			return Optional.ofNullable(gson.fromJson(reader, GameAnalysis.class));
		}
		catch (Exception exc) {
			System.err.println(String.format("reading analysis %s failed: %s", file, exc.getMessage()));
			return Optional.empty();
		}
	}

	/** the post mortem of one slot in a finished game, empty if there is none yet */
	public Optional<Postmortem> findPostmortem(long gameId, int slot) {
		Path file = analysisDir.resolve(String.format("postmortem-game%d-slot%d.json", gameId, slot));
		if (!Files.isRegularFile(file)) {
			return Optional.empty();
		}
		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			return Optional.ofNullable(gson.fromJson(reader, Postmortem.class));
		}
		catch (Exception exc) {
			System.err.println(String.format("reading post mortem %s failed: %s", file, exc.getMessage()));
			return Optional.empty();
		}
	}

	/** the analyses of all slots in a game, sorted by slot */
	public List<GameAnalysis> findByGame(long gameId) {
		if (!Files.isDirectory(analysisDir)) {
			return List.of();
		}
		Pattern name = Pattern.compile(String.format("game%d-slot(\\d+)\\.json", gameId));
		try (Stream<Path> files = Files.list(analysisDir)) {
			return files.map(file -> name.matcher(file.getFileName().toString())).filter(Matcher::matches)
					.map(matcher -> Integer.parseInt(matcher.group(1))).sorted()
					.flatMap(slot -> find(gameId, slot).stream()).toList();
		}
		catch (IOException exc) {
			System.err.println(String.format("listing %s failed: %s", analysisDir, exc.getMessage()));
			return List.of();
		}
	}

	public Path getAnalysisDir() {
		return analysisDir;
	}

	/** all analyses, newest game first */
	public List<GameAnalysis> findAll() {
		List<GameAnalysis> analyses = new ArrayList<>();
		if (!Files.isDirectory(analysisDir)) {
			return analyses;
		}
		try (Stream<Path> files = Files.list(analysisDir)) {
			files.filter(file -> file.getFileName().toString().matches("game\\d+-slot\\d+\\.json")).forEach(file -> {
				try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
					analyses.add(gson.fromJson(reader, GameAnalysis.class));
				}
				catch (Exception exc) {
					System.err.println(String.format("reading analysis %s failed: %s", file, exc.getMessage()));
				}
			});
		}
		catch (IOException exc) {
			System.err.println(String.format("listing %s failed: %s", analysisDir, exc.getMessage()));
		}
		analyses.sort(Comparator.comparingLong(GameAnalysis::gameId).reversed().thenComparingInt(GameAnalysis::slot));
		return analyses;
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

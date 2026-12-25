package de.witchcafe.planets;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;

/**
 * Asks for a run on one player dossier, one post mortem or one review of messages. The app cannot start Claude itself (it runs in a container),
 * so it files a request in data/dossier-requests; tools/dossier_run.py on the host works it off and
 * writes the state back into the same file.
 */
@Service
public class DossierRequestService {

	/**
	 * state is waiting, running, done or failed; message says what came out of the run. kind is
	 * "postmortem" or "dialogue" with gameId, slot and username, or null for a dossier
	 */
	public record Request(String username, @SerializedName("all") boolean everything, String trigger, String state,
			String requested, String started, String finished, String message, String kind, Long gameId, Integer slot) {

		public boolean isOpen() {
			return "waiting".equals(state) || "running".equals(state);
		}
	}

	private static final String POSTMORTEM = "postmortem";
	private static final String DIALOGUE = "dialogue";

	private final Path directory;
	private final boolean adminOnly;
	private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	DossierRequestService(@Value("${planetswitch.dossier-requests-dir:data/dossier-requests}") String directory,
			@Value("${planetswitch.dossier-requests-admin-only:false}") boolean adminOnly) {
		this.directory = Path.of(directory);
		this.adminOnly = adminOnly;
	}

	/**
	 * whether a user may start runs: they cost Claude tokens, so on the public server only admins get
	 * the buttons. The views leave them out for all others.
	 */
	public boolean mayRequest(boolean admin) {
		return admin || !adminOnly;
	}

	private Path file(String username) {
		return directory.resolve(username.toLowerCase().replaceAll("[^a-z0-9_-]+", "_") + ".json");
	}

	private Path file(String kind, long gameId, int slot, String username) {
		return directory.resolve(String.format("%s-%d-%d-%s", kind, gameId, slot, file(username).getFileName()));
	}

	/** the last request for the player, if there was one */
	public Optional<Request> find(String username) {
		return read(file(username));
	}

	/** the last request for the post mortem, if there was one */
	public Optional<Request> findPostmortem(long gameId, int slot, String username) {
		return read(file(POSTMORTEM, gameId, slot, username));
	}

	/** the last request for the review of the player's messages, if there was one */
	public Optional<Request> findDialogue(long gameId, int slot, String username) {
		return read(file(DIALOGUE, gameId, slot, username));
	}

	private Optional<Request> read(Path file) {
		if (!Files.isRegularFile(file)) {
			return Optional.empty();
		}
		try {
			return Optional.ofNullable(gson.fromJson(Files.readString(file, StandardCharsets.UTF_8), Request.class));
		}
		catch (Exception exc) {
			System.err.println(String.format("reading dossier request %s failed: %s", file, exc.getMessage()));
			return Optional.empty();
		}
	}

	/**
	 * files a request unless one is open; everything renews the current answers, too
	 */
	public synchronized Request request(String username, boolean everything) throws IOException {
		return write(file(username), new Request(username, everything, "app", "waiting", now(), null, null, "", null, null, null));
	}

	/** files a request for a post mortem unless one is open */
	public synchronized Request requestPostmortem(long gameId, int slot, String username) throws IOException {
		return requestGame(POSTMORTEM, gameId, slot, username);
	}

	/** files a request for the review of the player's messages unless one is open */
	public synchronized Request requestDialogue(long gameId, int slot, String username) throws IOException {
		return requestGame(DIALOGUE, gameId, slot, username);
	}

	private Request requestGame(String kind, long gameId, int slot, String username) throws IOException {
		return write(file(kind, gameId, slot, username),
				new Request(username, false, "app", "waiting", now(), null, null, "", kind, gameId, slot));
	}

	private static String now() {
		return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString();
	}

	private Request write(Path file, Request request) throws IOException {
		Optional<Request> open = read(file).filter(Request::isOpen);
		if (open.isPresent()) {
			return open.get();
		}
		Files.createDirectories(directory);
		Path temp = file.resolveSibling(file.getFileName() + ".new");
		Files.writeString(temp, gson.toJson(request), StandardCharsets.UTF_8);
		Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		return request;
	}
}

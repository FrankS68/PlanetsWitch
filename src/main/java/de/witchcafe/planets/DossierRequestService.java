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
 * Asks for a run on one player dossier. The app cannot start Claude itself (it runs in a container),
 * so it files a request in data/dossier-requests; tools/dossier_run.py on the host works it off and
 * writes the state back into the same file.
 */
@Service
public class DossierRequestService {

	/** state is waiting, running, done or failed; message says what came out of the run */
	public record Request(String username, @SerializedName("all") boolean everything, String trigger, String state,
			String requested, String started, String finished, String message) {

		public boolean isOpen() {
			return "waiting".equals(state) || "running".equals(state);
		}
	}

	private final Path directory;
	private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	DossierRequestService(@Value("${planetswitch.dossier-requests-dir:data/dossier-requests}") String directory) {
		this.directory = Path.of(directory);
	}

	private Path file(String username) {
		return directory.resolve(username.toLowerCase().replaceAll("[^a-z0-9_-]+", "_") + ".json");
	}

	/** the last request for the player, if there was one */
	public Optional<Request> find(String username) {
		Path file = file(username);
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
		Optional<Request> open = find(username).filter(Request::isOpen);
		if (open.isPresent()) {
			return open.get();
		}
		Request request = new Request(username, everything, "app", "waiting",
				LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString(), null, null, "");
		Files.createDirectories(directory);
		Path file = file(username);
		Path temp = file.resolveSibling(file.getFileName() + ".new");
		Files.writeString(temp, gson.toJson(request), StandardCharsets.UTF_8);
		Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		return request;
	}
}

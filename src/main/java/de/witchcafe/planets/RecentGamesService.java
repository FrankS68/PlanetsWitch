package de.witchcafe.planets;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.google.gson.internal.LinkedTreeMap;

/**
 * Loads the recent games of single players from planets.nu into the graph. Older games of their
 * account history are skipped: saving a whole history takes many seconds.
 */
@Service
public class RecentGamesService {

	/** a player loaded within this time is not requested again */
	private static final Duration FRESH = Duration.ofHours(1);

	/**
	 * @param newGames number of games the players were not linked to before
	 * @param unknown  names or account ids without a player, neither stored nor at planets.nu
	 * @param failed   names or account ids whose games could not be loaded
	 */
	public record Result(int newGames, List<String> unknown, List<String> failed) {
	}

	private final GamesService gamesService;
	private final PlayerRepository playerRepository;
	/** account id to the time of the last load */
	private final Map<String, Instant> loaded = new HashMap<>();

	RecentGamesService(GamesService gamesService, PlayerRepository playerRepository) {
		this.gamesService = gamesService;
		this.playerRepository = playerRepository;
	}

	/**
	 * Loads the games created on or after the given day. One call at a time, so two views never link
	 * the same game twice.
	 */
	public synchronized Result load(List<String> names, List<String> accountIds, LocalDate since) {
		int newGames = 0;
		List<String> unknown = new ArrayList<>();
		List<String> failed = new ArrayList<>();
		List<String> all = new ArrayList<>(names);
		all.addAll(accountIds);
		for (int i = 0; i < all.size(); i++) {
			String key = all.get(i);
			try {
				Player player = i < names.size() ? findByName(key) : playerRepository.findByAccountid(key);
				if (player == null) {
					unknown.add(key);
				} else {
					newGames += loadGames(player, since);
				}
			}
			catch (Exception exc) {
				System.err.println(String.format("loading recent games of %s failed: %s", key, exc.getMessage()));
				failed.add(key);
			}
		}
		return new Result(newGames, unknown, failed);
	}

	private int loadGames(Player player, LocalDate since) {
		String accountId = player.getAccountid().replace(".0", "");
		Instant last = loaded.get(accountId);
		if (last != null && last.plus(FRESH).isAfter(Instant.now())) {
			return 0;
		}
		List<GameHistory> history = PlayerMatrixService.parseHistory(gamesService.getLinkedTreeMapFromUrl(
				gamesService.getPlanetsTemplate().accountHistoryByAccountId(accountId)));
		int newGames = 0;
		boolean changed = false;
		for (GameHistory entry : history) {
			if (!isCreatedSince(entry.game, since)) {
				continue;
			}
			Game game = gamesService.saveOrUpdate(entry.game);
			if (!player.isLinkedTo(game)) {
				newGames++;
			}
			player.linkGame(game, entry.raceid, entry.turnjoined, entry.turnleft, entry.finishrank);
			changed = true;
		}
		if (changed) {
			playerRepository.save(player);
		}
		loaded.put(accountId, Instant.now());
		return newGames;
	}

	private static boolean isCreatedSince(Game game, LocalDate since) {
		return game.getDatecreated() != null
				&& !game.getDatecreated().toInstant().atZone(ZoneId.systemDefault()).toLocalDate().isBefore(since);
	}

	/** the stored player, otherwise the one planets.nu knows by this name (stored then) */
	private Player findByName(String name) {
		List<Player> players = playerRepository.findByName(name);
		if (!players.isEmpty()) {
			return players.get(0);
		}
		LinkedTreeMap<String, Object> profile = gamesService.getLinkedTreeMapFromUrl(
				gamesService.getPlanetsTemplate().profileByUsername(name));
		// the filter compares exactly, so a name in other upper/lower case would not be shown anyway
		if (profile == null || !(profile.get("account") instanceof Map<?, ?> account)
				|| !name.equals(account.get("username"))) {
			return null;
		}
		String accountId = String.valueOf(((Number) account.get("id")).longValue());
		Player player = playerRepository.findByAccountid(accountId);
		if (player == null) {
			player = new Player();
			player.setAccountId(accountId);
		}
		// a known account with another name was renamed
		player.setName(name);
		return playerRepository.save(player);
	}
}

package de.witchcafe.planets;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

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
	 * @param newStatus number of games known before whose status changed, e.g. to finished
	 * @param unknown  names or account ids without a player, neither stored nor at planets.nu
	 * @param failed   names or account ids whose games could not be loaded
	 */
	public record Result(int newGames, int newStatus, List<String> unknown, List<String> failed) {
	}

	private final GamesService gamesService;
	private final PlayerRepository playerRepository;
	/** account id to the last load */
	private final Map<String, Load> loaded = new HashMap<>();

	/** when the games were loaded, and from which creation date on */
	private record Load(Instant time, LocalDate since) {
	}

	RecentGamesService(GamesService gamesService, PlayerRepository playerRepository) {
		this.gamesService = gamesService;
		this.playerRepository = playerRepository;
	}

	/**
	 * The name in the upper/lower case planets.nu uses, which is not the one typed at the login: from
	 * the stored players, otherwise from planets.nu. Stores nothing. Empty when there is no such
	 * account or planets.nu does not answer.
	 */
	public Optional<String> exactName(String name) {
		try {
			List<Player> players = playerRepository.findByNameIgnoreCase(name);
			return players.isEmpty() ? account(name).map(account -> String.valueOf(account.get("username")))
					: Optional.of(players.get(0).getName());
		}
		catch (Exception exc) {
			System.err.println(String.format("looking up player %s failed: %s", name, exc.getMessage()));
			return Optional.empty();
		}
	}

	/** the current name of a stored player by the account id, empty when the player is not stored */
	public Optional<String> nameOfAccount(long accountId) {
		try {
			return Optional.ofNullable(playerRepository.findByAccountid(String.valueOf(accountId))).map(Player::getName);
		}
		catch (Exception exc) {
			System.err.println(String.format("looking up account %d failed: %s", accountId, exc.getMessage()));
			return Optional.empty();
		}
	}

	/**
	 * Loads the games created on or after the given day. One call at a time, so two views never link
	 * the same game twice.
	 */
	public synchronized Result load(List<String> names, List<String> accountIds, LocalDate since) {
		Counts counts = new Counts();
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
					loadGames(player, since, counts);
				}
			}
			catch (Exception exc) {
				System.err.println(String.format("loading recent games of %s failed: %s", key, exc.getMessage()));
				failed.add(key);
			}
		}
		return new Result(counts.newGames, counts.newStatus, unknown, failed);
	}

	private static class Counts {
		int newGames;
		int newStatus;
	}

	private void loadGames(Player player, LocalDate since, Counts counts) {
		String accountId = player.getAccountid().replace(".0", "");
		Load last = loaded.get(accountId);
		if (last != null && !last.since().isAfter(since) && last.time().plus(FRESH).isAfter(Instant.now())) {
			return;
		}
		List<GameHistory> history = PlayerMatrixService.parseHistory(gamesService.getLinkedTreeMapFromUrl(
				gamesService.getPlanetsTemplate().accountHistoryByAccountId(accountId)));
		boolean changed = false;
		for (GameHistory entry : history) {
			String statusBefore = player.linkedStatus(entry.game);
			// older games are not added, but known ones still get their new status
			boolean outdated = statusBefore != null && !statusBefore.equals(entry.game.getStatusname());
			if (!isCreatedSince(entry.game, since) && !outdated) {
				continue;
			}
			Game game = gamesService.saveOrUpdate(entry.game);
			if (!player.isLinkedTo(game)) {
				counts.newGames++;
			} else if (!Objects.equals(statusBefore, game.getStatusname())) {
				counts.newStatus++;
			}
			player.linkGame(game, entry.raceid, entry.turnjoined, entry.turnleft, entry.finishrank);
			changed = true;
		}
		if (changed) {
			playerRepository.save(player);
		}
		loaded.put(accountId, new Load(Instant.now(), since));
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
		Map<?, ?> account = account(name).orElse(null);
		// the filter compares exactly, so a name in other upper/lower case would not be shown anyway
		if (account == null || !name.equals(account.get("username"))) {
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

	/** the account planets.nu knows by this name, in any upper/lower case */
	private Optional<Map<?, ?>> account(String name) {
		LinkedTreeMap<String, Object> profile = gamesService.getLinkedTreeMapFromUrl(
				gamesService.getPlanetsTemplate().profileByUsername(name));
		return profile != null && profile.get("account") instanceof Map<?, ?> account && account.get("username") != null
				? Optional.of(account) : Optional.empty();
	}
}

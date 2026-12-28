package de.witchcafe.planets;

import de.witchcafe.i18n.TextException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;

import com.google.gson.Gson;
import com.google.gson.internal.LinkedTreeMap;

import de.witchcafe.planets.PlayerMatrix.Participant;

/**
 * Loads the players of a game and their account histories from the public api. Nothing is stored
 * in the database, so any game can be looked up, not only the known ones.
 */
@Service
public class PlayerMatrixService {

	private static final int PARALLEL_REQUESTS = 3;
	private static final int GAME_WON = 6;
	/** "@king+greg+vii and @zart have won  after 109 turns", in old games "mip40 and emir have won.The game has ended." */
	private static final Pattern WON = Pattern.compile("(.+?) ha(?:s|ve) won\\b");

	/** winners by game id; the result of a finished game does not change any more */
	private final Map<String, List<String>> winners = new ConcurrentHashMap<>();

	private final PlanetsRestTemplate template = new PlanetsRestTemplate();

	PlayerMatrixService() {
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(10_000);
		factory.setReadTimeout(30_000);
		template.setRequestFactory(factory);
	}

	/** @param progress called with the number of finished and of all histories, from other threads */
	public PlayerMatrix load(String gameId, BiConsumer<Integer, Integer> progress) {
		LinkedTreeMap<String, Object> info = fetch(template.loadGameInfo(gameId));
		if (!(info.get("game") instanceof Map<?, ?> game) || !(info.get("players") instanceof List<?> slots)) {
			throw new TextException("matrix.gameNotFound", gameId);
		}
		Map<Integer, List<SlotOccupancy>> occupancies = SlotOccupancy.parse(info, turn -> {
			try {
				return fetch(template.loadTurn(gameId, turn, 1));
			}
			catch (Exception exc) {
				// the turns of running games are locked: the name of the team has to do
				return null;
			}
		});
		List<Participant> participants = parseParticipants(slots, occupancies);
		Map<String, List<GameHistory>> histories = new ConcurrentHashMap<>();
		progress.accept(0, participants.size());
		int[] done = { 0 };
		ExecutorService pool = Executors.newFixedThreadPool(PARALLEL_REQUESTS);
		try {
			participants.stream().map(player -> pool.submit(() -> {
				try {
					histories.put(player.accountid(), parseHistory(
							fetch(template.accountHistoryByAccountId(player.accountid()))));
				}
				catch (Exception exc) {
					// the view marks players without history
					System.err.println(String.format("no history for %s: %s", player.username(), exc.getMessage()));
				}
				synchronized (done) {
					progress.accept(++done[0], participants.size());
				}
			})).toList().forEach(PlayerMatrixService::await);
		}
		finally {
			pool.shutdownNow();
		}
		return new PlayerMatrix(gameId, String.valueOf(game.get("name")), participants, histories,
				countUnknown(slots, participants, occupancies));
	}

	/**
	 * Looks up who won these finished games and returns when all are done.
	 *
	 * @param result called with game id and winners, from other threads; the winners are null if the game could not be loaded
	 */
	public void loadWinners(List<String> gameIds, BiConsumer<String, List<String>> result) {
		ExecutorService pool = Executors.newFixedThreadPool(PARALLEL_REQUESTS);
		try {
			gameIds.stream().map(id -> pool.submit(() -> {
				List<String> names = null;
				try {
					names = winners.computeIfAbsent(id, key -> parseWinners(fetch(template.loadGameInfo(key))));
				}
				catch (Exception exc) {
					System.err.println(String.format("no winners of game %s: %s", id, exc.getMessage()));
				}
				result.accept(id, names);
			})).toList().forEach(PlayerMatrixService::await);
		}
		finally {
			pool.shutdownNow();
		}
	}

	/** all members of a winning alliance; only one of them has rank 1, so the rank is just the fallback */
	static List<String> parseWinners(Map<?, ?> info) {
		if (!(info.get("players") instanceof List<?> slots)) {
			throw new IllegalStateException("response without players");
		}
		if (info.get("events") instanceof List<?> events) {
			for (Object entry : events) {
				Map<?, ?> event = (Map<?, ?>) entry;
				Matcher won = WON.matcher(String.valueOf(event.get("description")));
				if (wholeNumber(event.get("eventtype")).equals(String.valueOf(GAME_WON)) && won.find()) {
					return Stream.of(won.group(1).split(" and "))
							.map(name -> name.startsWith("@") ? name.substring(1).replace('+', ' ') : name)
							.map(String::strip).toList();
				}
			}
		}
		return slots.stream().map(slot -> (Map<?, ?>) slot).filter(player -> wholeNumber(player.get("finishrank")).equals("1")
				&& !wholeNumber(player.get("accountid")).equals("0")).map(player -> String.valueOf(player.get("username"))).toList();
	}

	/** slots nobody with a known account ever played */
	private static int countUnknown(List<?> slots, List<Participant> participants, Map<Integer, List<SlotOccupancy>> occupancies) {
		return (int) slots.stream().map(slot -> (Map<?, ?>) slot).filter(player -> participants.stream().map(Participant::accountid)
				.noneMatch(account -> account.equals(wholeNumber(player.get("accountid"))) || occupancies
						.getOrDefault(Integer.valueOf(wholeNumber(player.get("id"))), List.of()).stream().anyMatch(stay -> stay.accountid().equals(account))))
				.count();
	}

	/** everybody with an account who played, in slot order: also eliminated and replaced players */
	static List<Participant> parseParticipants(List<?> slots, Map<Integer, List<SlotOccupancy>> occupancies) {
		List<Participant> participants = new ArrayList<>();
		for (Object slot : slots) {
			Map<?, ?> player = (Map<?, ?>) slot;
			for (SlotOccupancy stay : occupancies.getOrDefault(Integer.valueOf(wholeNumber(player.get("id"))), List.of())) {
				if (stay.played() && !stay.accountid().equals("0")
						&& participants.stream().noneMatch(known -> known.accountid().equals(stay.accountid()))) {
					participants.add(new Participant(stay.accountid(), stay.username(), stay.raceid()));
				}
			}
			// eliminated ones are called "dead" here
			String accountid = wholeNumber(player.get("accountid"));
			if (!accountid.equals("0") && !"dead".equals(player.get("username"))
					&& participants.stream().noneMatch(known -> known.accountid().equals(accountid))) {
				participants.add(new Participant(accountid, String.valueOf(player.get("username")),
						wholeNumber(player.get("raceid"))));
			}
		}
		return participants;
	}

	static List<GameHistory> parseHistory(LinkedTreeMap<String, Object> response) {
		if (!(response.get("history") instanceof List<?> entries)) {
			throw new IllegalStateException("response without history");
		}
		List<GameHistory> games = new ArrayList<>();
		for (Object entry : entries) {
			try {
				games.add(GameHistory.parse((LinkedTreeMap) entry));
			}
			catch (Exception exc) {
				System.err.println(String.format("Error: %s\nparsing gamehistory\n%s", exc.getMessage(), entry));
			}
		}
		return games;
	}

	/** gson reads numbers as double, e.g. 7.0 */
	private static String wholeNumber(Object value) {
		return value instanceof Number number ? String.valueOf(number.longValue()) : "0";
	}

	private LinkedTreeMap<String, Object> fetch(String url) {
		LinkedTreeMap<String, Object> result = new Gson().fromJson(new String(template.getBytesFromUrl(url),
				StandardCharsets.UTF_8), LinkedTreeMap.class);
		if (result == null) {
			throw new TextException("matrix.emptyAnswer");
		}
		return result;
	}

	private static void await(Future<?> task) {
		try {
			task.get();
		}
		catch (InterruptedException exc) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(exc);
		}
		catch (ExecutionException exc) {
			throw new IllegalStateException(exc.getCause());
		}
	}
}

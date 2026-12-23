package de.witchcafe.planets;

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
			throw new IllegalArgumentException(String.format("Kein Spiel mit ID %s gefunden", gameId));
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
			throw new IllegalStateException("Leere Antwort von planets.nu");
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

package de.witchcafe.planets;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.SortedMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Pageable;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import com.google.gson.internal.LinkedTreeMap;

@Service
public class GamesService {

    private final GamesRepository gamesRepository;
    private final PlayerRepository playerRepository;
    private final OfficerRepository officerRepository;
    private final OfficerSnapshotRepository snapshotRepository;
	AuthenticatedPlanetsRestTemplate apTemplate;
	PlanetsRestTemplate pTemplate = new PlanetsRestTemplate();

	String[] mypois = new String[] {
			"lomize","moulliez d","gráinne","hawkeye418"		
	};
	
	String[] pois = new String[] {
			"strixy",
			"sualtim",
			"jabbapapa",
			"zalrik",
			"haler garog",
			"edama",
			"pivekop",
			"jollyroger"
	};
	
    GamesService(
    		GamesRepository gamesRepository,
    		PlayerRepository playerRepository,
    		OfficerRepository officerRepository,
    		OfficerSnapshotRepository snapshotRepository,
    		@Value("${planets.username:}") String planetsUsername,
    		@Value("${planets.password:}") String planetsPassword) {
        this.gamesRepository = gamesRepository;
        this.playerRepository = playerRepository;
        this.officerRepository = officerRepository;
        this.snapshotRepository = snapshotRepository;
        // without timeouts a hanging request would block the background loads of the graph view
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(30_000);
        this.pTemplate.setRequestFactory(factory);
        this.apTemplate = new AuthenticatedPlanetsRestTemplate(planetsUsername, planetsPassword);
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional("neo4jTransactionManager")
    public void initDatabaseData() {
    	try {
	        for (String poi : pois) {
	            ArrayList<Game> games = getActiveGamesByUsername(poi);
	            System.out.println(String.format("adding %s games for %s",games.size(),poi));
	            games.forEach(game -> {
	            	saveOrUpdate(game);
	            });
	
	        } 
	        for (String poi : mypois) {
	            ArrayList<Game> games = getActiveGamesByUsername(poi);
	            System.out.println(String.format("adding %s games for %s",games.size(),poi));
	            games.forEach(game -> {
	            	saveOrUpdate(game);
	            });
	
	        } 
    	}
    	catch (Exception exc) {
    		exc.printStackTrace();
    	}
    }

	private Player saveOrUpdatePlayer(LinkedTreeMap<String, Object> playerData) {
		Player player = new Player();
		player.setName(playerData.get("username").toString());
		player.setAccountId(playerData.get("accountid").toString());
		return saveOrUpdate(player);
    }

	private Player saveOrUpdate(Player player) {
		if (!playerRepository.existsByAccountid(player.getAccountid())){
			player = playerRepository.save(player);
			System.out.println(player.getId());
		}
		return player;
    }

	Game saveOrUpdate(Game game) {
		Game storedGame = gamesRepository.findByGameId(game.getGameId());
		if (storedGame == null) {
			System.out.println(String.format("looking up gameid [%s]. returned game list is null.",game.getGameId()));
			gamesRepository.save(game);					
		} else if (storedGame.getDatecreated() == null && game.getDatecreated() != null) {
			// games stored from the account history before its date format was understood
			storedGame.setDatecreated(game.getDatecreated());
			gamesRepository.save(storedGame);
		}
		return gamesRepository.findByGameId(game.getGameId());
	}
    
    @Transactional(transactionManager = "neo4jTransactionManager", readOnly = true)
    public List<Game> list(Pageable pageable) {
        return gamesRepository.findAllBy(pageable).toList();
    }

    public List<Game> findAll() {
        return gamesRepository.findAll();
    }

    /** games the player with this account id is linked to via playedIn */
    public List<Game> findByPlayer(String accountid) {
        return gamesRepository.findByPlayer(accountid);
    }

    public Game getGame(String id) {
        return gamesRepository.findByGameId(id);
    }
	
	/** the scores of one kind per slot and turn, sorted by slot. Eliminated players share a name, so the slot is the key */
	public List<SlotSeries> getScoreSeries(String gameId, String scoreType) {
		LinkedTreeMap<String, Object> info = loadGameDetails(gameId);
		Map<Integer, List<SlotOccupancy>> occupancies = getOccupancies(gameId, info);
		Map<Integer, String> races = new HashMap<>();
		if (info.get("players") instanceof List<?> players) {
			for (Object player : players) {
				Map<?, ?> values = (Map<?, ?>) player;
				races.put(((Number) values.get("id")).intValue(), String.valueOf(((Number) values.get("raceid")).intValue()));
			}
		}
		Map<Integer, SortedMap<Integer, Double>> values = new TreeMap<>();
		getScoresByGameid(gameId).forEach(score -> values.computeIfAbsent(score.getSlot(), slot -> new TreeMap<>()).put(
				(int) Double.parseDouble(score.getTurn()), Double.valueOf(switch (scoreType) {
				case "freighters" -> score.getFreighters();
				case "capitalships" -> score.getCapitalships();
				case "starbases" -> score.getStarbases();
				default -> score.getPlanets();
				})));
		return values.entrySet().stream().map(entry -> new SlotSeries(entry.getKey(), races.getOrDefault(entry.getKey(), "0"),
				occupancies.getOrDefault(entry.getKey(), List.of()), entry.getValue())).toList();
	}

	/** who played which slot when; info is the answer of {@link #loadGameDetails} */
	public Map<Integer, List<SlotOccupancy>> getOccupancies(String gameId, Map<?, ?> info) {
		return SlotOccupancy.parse(info, turn -> {
			try {
				return getLinkedTreeMapFromUrl(getPlanetsTemplate().loadTurn(gameId, turn, 1));
			}
			catch (Exception exc) {
				// the turns of running games are locked: the name of the team has to do
				System.err.println(String.format("no turn file of game %s: %s", gameId, exc.getMessage()));
				return null;
			}
		});
	}

	public LinkedTreeMap<String, Object> getLinkedTreeMapFromUrl(String requestUrl) {
		LinkedTreeMap<String, Object> result = new Gson().fromJson(
				new String(pTemplate.getBytesFromUrl(requestUrl)), LinkedTreeMap.class);
		return result;
	}

	public ArrayList<Map> getArrayListFromUrl(String requestUrl) {
		ArrayList<Map> result = new Gson().fromJson(
				new String(apTemplate.getBytesFromUrl(requestUrl)), ArrayList.class);
		return result;
	}

	public Object getObjectFromUrl(String requestUrl) {
		Object result = new Gson().fromJson(
				new String(apTemplate.getBytesFromUrl(requestUrl)), Object.class);
		return result;
	}

	public ArrayList<Score> getScoresByGameid(String gameid) {
		ArrayList<Score> allScores = new ArrayList<Score>();
		LinkedTreeMap<String, Object> scoreMap = getLinkedTreeMapFromUrl(apTemplate.scoresByGameid(gameid));
		((ArrayList<LinkedTreeMap<String, Object>>)scoreMap.get("scores")).forEach(scoreData -> {
			Score score = Score.parse(scoreData);
			allScores.add(score);
			// System.out.println(score);
		});
		Game game = getGame(gameid);
		// the details can be opened for games that are not in the database
		if (game != null) {
			game.setScoresLoaded(true);
			gamesRepository.save(game);
		}
		return allScores;
	}

	public ArrayList<Event> getEventsByGameid(String gameid) {
		ArrayList<Event> allEvents = new ArrayList<Event>();
		LinkedTreeMap<String, Object> eventMap = getLinkedTreeMapFromUrl(apTemplate.eventsByGameid(gameid));
		((ArrayList<LinkedTreeMap<String, Object>>)eventMap.get("events")).forEach(eventData -> {
			Event event = Event.parse(eventData);
			allEvents.add(event);
			// System.out.println(score);
		});
		return allEvents;
	}
	
	public ArrayList<Game> getActiveGamesByUsername(String username) {
		String requestUrl = apTemplate.activeGamesByUsername(username);
		try {
			ArrayList<Map> result = getArrayListFromUrl(requestUrl);
			ArrayList<Game> games = new ArrayList<Game>();
	        
	        result.forEach(gameToken -> {
	        	Game retrievedGame = Game.parse(gameToken);
	        	saveOrUpdate(retrievedGame);
				games.add(retrievedGame);	        	
        	});
	        List<Player> players = playerRepository.findByName(username);
	        if (players.size() > 1) {
				System.err.println(String.format("Search for username %s resultet in %s players.", username,players.size()));
	        }
			Player player = players.size() == 0 ? null : players.iterator().next();
			if (player != null) {
				if (player.getAccountid().endsWith(".0")) {
					player.setAccountId(player.getAccountid().replace(".0", ""));
				}
				player.setActiveGamesLoaded(new Date());
				playerRepository.save(player);
			}

	        return games; 
		}
		catch (JsonSyntaxException exc) {
			System.err.println(getObjectFromUrl(requestUrl).getClass().getName());
			return null;
		}
	}
	
	
	public ArrayList<GameHistory> getAccountHistory(String accountid) {

		String requestUrl = apTemplate.accountHistoryByAccountId(accountid);
		try {
			LinkedTreeMap<String, Object> result = getLinkedTreeMapFromUrl(requestUrl);
			ArrayList<LinkedTreeMap> gameJSons = (ArrayList<LinkedTreeMap>) result.get("history");
			ArrayList<GameHistory> games = new ArrayList<GameHistory>();
			
			if (gameJSons.size() == 0) {
				throw new RuntimeException("Result seems empty");
			}
	        
			gameJSons.forEach(game -> {
				try {
					GameHistory gameHistory = GameHistory.parse(game);
					gameHistory.game = saveOrUpdate(gameHistory.game);
					games.add(gameHistory);
				} catch (Exception exc) {
					System.err.println(String.format("Error: %s\nparsing gamehistory\n%s", exc.getMessage(), game));
				}
			});
	        Player player = null;
			try{
				player = playerRepository.findByAccountid(accountid);
			}
			catch (Exception exc){
				player = playerRepository.findByAccountid(accountid+".0");				
				player.setAccountId(accountid);
			}
			if (player != null) {
				for (GameHistory gameHistory : games) {
					player.linkGame(gameHistory.game, gameHistory.raceid,
							gameHistory.turnjoined, gameHistory.turnleft, gameHistory.finishrank);
				}
				player.setHistoryLoaded(new Date());
				playerRepository.save(player);
			}
	        return games;
		}
		catch (JsonSyntaxException exc) {
			System.err.println(getObjectFromUrl(requestUrl).getClass().getName());
			return null;
		}
        
    }

	/** the game with its players as planets.nu returns it, only for display: nothing is stored */
	public LinkedTreeMap<String, Object> loadGameDetails(String gameId) {
		return getLinkedTreeMapFromUrl(getPlanetsTemplate().loadGameInfo(gameId));
	}

	public LinkedTreeMap<String, Object> getGameInfo(String gameId) {
		LinkedTreeMap<String, Object> gameInfo = getLinkedTreeMapFromUrl(getPlanetsTemplate().loadGameInfo(gameId));
		if (gameInfo == null) {
			System.err.println(String.format("no game info returned for gameid [%s]", gameId));
			return null;
		}
		ArrayList<LinkedTreeMap<String, Object>> players = (ArrayList<LinkedTreeMap<String, Object>>) gameInfo.get("players");
		if (players != null && players.size() > 0) {
			players.forEach(playerData -> {
				if (!playerData.get("accountid").toString().equals("0.0") && !playerData.get("username").toString().equals("dead")) {
					Player player = saveOrUpdatePlayer(playerData);

					Player foundPlayer = playerRepository.findByAccountid(player.getAccountid());

					Game foundGame = gamesRepository.findByGameId(gameId);
					String raceId = playerData.get("raceid").toString();
					foundPlayer.linkGame(foundGame, raceId);
					playerRepository.save(foundPlayer);
				}
			});
			
		}
		Game game = getGame(gameId);
		game.setDetailsLoaded(true);
		gamesRepository.save(game);
		return gameInfo;
	}

	/**
	 * Loads the leaderboard and stores the top officers of every race,
	 * each linked to its player (created if not yet known) via "officerOf".
	 * Also keeps one snapshot per officer and day for the history chart.
	 */
	@Transactional("neo4jTransactionManager")
	public ArrayList<Officer> loadTopOfficers() {
		ArrayList<Officer> officers = new ArrayList<Officer>();
		Date loaded = new Date();
		LocalDate today = LocalDate.now();
		LinkedTreeMap<String, Object> leaderboard = getLinkedTreeMapFromUrl(pTemplate.leaderboard());
		// one list per race, index = raceid (index 0 is empty)
		ArrayList<ArrayList<LinkedTreeMap<String, Object>>> topOfficers =
				(ArrayList<ArrayList<LinkedTreeMap<String, Object>>>) leaderboard.get("topofficers");
		topOfficers.forEach(raceOfficers -> {
			for (int rank = 0; rank < raceOfficers.size(); rank++) {
				LinkedTreeMap<String, Object> officerData = raceOfficers.get(rank);
				Officer parsed = Officer.parse(officerData);
				Officer officer = officerRepository.findByOfficerId(parsed.getOfficerId());
				if (officer == null) {
					officer = parsed;
				} else {
					officer.update(parsed);
				}
				officer.setRank(rank + 1);
				officer.setTopOfficerLoaded(loaded);
				saveOrUpdatePlayer(officerData);
				officer.setPlayer(playerRepository.findByAccountid(officer.getAccountid()));
				officer = officerRepository.save(officer);
				OfficerSnapshot snapshot = snapshotRepository.findByOfficerIdAndDay(officer.getOfficerId(), today);
				if (snapshot == null) {
					snapshot = OfficerSnapshot.of(officer, today);
				} else {
					snapshot.update(officer);
				}
				snapshotRepository.save(snapshot);
				officers.add(officer);
			}
		});
		return officers;
	}

	public AuthenticatedPlanetsRestTemplate getPlanetsTemplate() {
		return apTemplate;
	}

}

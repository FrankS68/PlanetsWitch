package de.witchcafe.planets;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.stereotype.Service;

/**
 * Who won the finished games of the graph. The histories only tell a rank, and only one member of a winning
 * alliance gets rank 1, so planets.nu is asked for each game once; the names are stored with the game.
 */
@Service
public class GameWinnersService {

	/** per call; the rest follows when the graph is drawn the next time */
	private static final int MAX_GAMES = 200;

	private final Neo4jClient neo4jClient;
	private final PlayerMatrixService matrixService;

	GameWinnersService(Neo4jClient neo4jClient, PlayerMatrixService matrixService) {
		this.neo4jClient = neo4jClient;
		this.matrixService = matrixService;
	}

	/**
	 * Loads and stores the missing winners of these games. Games nobody in the graph played to the end
	 * are left out: all their players are defeated, whoever won.
	 *
	 * @return the winners by game id, without the games that could not be loaded
	 */
	public Map<String, List<String>> loadMissing(Collection<String> gameIds) {
		List<String> missing = List.copyOf(neo4jClient.query("""
				MATCH (:Player)-[r:playedIn]->(g:Game {statusname: 'Finished'})
				WHERE g.gameId IN $ids AND g.winners IS NULL AND coalesce(r.ends, 0) = 0
				WITH DISTINCT g ORDER BY g.datecreated DESC LIMIT $max
				RETURN g.gameId""")
				.bind(List.copyOf(gameIds)).to("ids").bind(MAX_GAMES).to("max")
				.fetchAs(String.class).all());
		if (missing.isEmpty()) {
			return Map.of();
		}
		Map<String, List<String>> winners = new ConcurrentHashMap<>();
		matrixService.loadWinners(missing, (id, names) -> {
			if (names != null) {
				winners.put(id, names);
			}
		});
		neo4jClient.query("UNWIND $games AS game MATCH (g:Game {gameId: game.id}) SET g.winners = game.winners")
				.bind(winners.entrySet().stream().map(game -> Map.of("id", game.getKey(), "winners", game.getValue())).toList())
				.to("games").run();
		return new HashMap<>(winners);
	}
}

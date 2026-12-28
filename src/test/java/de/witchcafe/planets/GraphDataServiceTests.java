package de.witchcafe.planets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.neo4j.driver.types.Node;
import org.neo4j.driver.types.Path;
import org.neo4j.driver.types.Relationship;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

class GraphDataServiceTests {

	private static Node node(long id, Map<String, Object> properties) {
		Node node = mock(Node.class);
		when(node.elementId()).thenReturn("4:abc:" + id);
		when(node.labels()).thenReturn(List.of("Player"));
		when(node.asMap()).thenReturn(properties);
		return node;
	}

	private static Relationship relationship(long id, long start, long end) {
		Relationship relationship = mock(Relationship.class);
		when(relationship.elementId()).thenReturn("5:abc:" + id);
		when(relationship.startNodeElementId()).thenReturn("4:abc:" + start);
		when(relationship.endNodeElementId()).thenReturn("4:abc:" + end);
		when(relationship.type()).thenReturn("playedIn");
		when(relationship.asMap()).thenReturn(Map.of("race", 7L));
		return relationship;
	}

	@Test
	void everyElementIsSentOnce() {
		var collector = new GraphDataService.Collector(100);
		Node player = node(1, Map.of("name", "Merlin", "since", LocalDate.of(2026, 12, 24)));
		Node game = node(2, Map.of("turn", 12L));
		Relationship played = relationship(1, 1, 2);
		Path path = mock(Path.class);
		when(path.nodes()).thenReturn(List.of(player, game));
		when(path.relationships()).thenReturn(List.of(played));
		collector.add(player);
		collector.add(path);
		collector.add(List.of(game, Map.of("x", played), "text"));

		var data = collector.toGraphData();
		assertEquals(2, data.nodes());
		assertEquals(1, data.relationships());
		assertFalse(data.truncated());
		JsonObject json = JsonParser.parseString(data.json()).getAsJsonObject();
		JsonObject first = json.getAsJsonArray("nodes").get(0).getAsJsonObject();
		assertEquals(1, first.get("id").getAsLong());
		assertEquals("2026-12-24", first.getAsJsonObject("properties").get("since").getAsString());
		JsonObject edge = json.getAsJsonArray("relationships").get(0).getAsJsonObject();
		assertEquals(1, edge.get("start").getAsLong());
		assertEquals(2, edge.get("end").getAsLong());
		assertEquals("playedIn", edge.get("type").getAsString());
	}

	@Test
	void finishedGamesWithoutWinnersAreNamed() {
		var collector = new GraphDataService.Collector(100);
		collector.add(node(1, Map.of("gameId", "10", "statusname", "Finished")));
		collector.add(node(2, Map.of("gameId", "11", "statusname", "Running")));
		collector.add(node(3, Map.of("gameId", "12", "statusname", "Finished", "winners", List.of())));
		assertEquals(List.of("10"), collector.toGraphData().withoutWinners());
	}

	@Test
	void stopsAtTheLimit() {
		var collector = new GraphDataService.Collector(1);
		collector.add(node(1, Map.of()));
		collector.add(node(1, Map.of()));
		assertFalse(collector.toGraphData().truncated());
		collector.add(node(2, Map.of()));
		assertTrue(collector.toGraphData().truncated());
		assertEquals(1, collector.toGraphData().nodes());
	}
}

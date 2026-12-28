package de.witchcafe.planets;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.neo4j.driver.Driver;
import org.neo4j.driver.Result;
import org.neo4j.driver.Session;
import org.neo4j.driver.SessionConfig;
import org.neo4j.driver.AccessMode;
import org.neo4j.driver.TransactionConfig;
import org.neo4j.driver.exceptions.Neo4jException;
import org.neo4j.driver.types.Entity;
import org.neo4j.driver.types.Node;
import org.neo4j.driver.types.Path;
import org.neo4j.driver.types.Relationship;
import org.springframework.stereotype.Service;

import com.google.gson.Gson;

/**
 * Runs the queries of the graph view on the server, so the browser never talks to Neo4j and never
 * gets its password. The transactions are read only (Neo4j refuses to write in them) and limited in
 * time and size.
 */
@Service
public class GraphDataService {

	/** the whole graph has about 9000 relationships; more than this no browser can draw */
	static final int MAX_ELEMENTS = 20_000;
	private static final Duration TIMEOUT = Duration.ofSeconds(60);

	/**
	 * nodes and relationships as JSON for window.graphRecords in the graph view
	 *
	 * @param withoutWinners ids of the finished games whose winners are not stored yet
	 */
	public record GraphData(String json, int nodes, int relationships, boolean truncated, List<String> withoutWinners) {
	}

	/** a query Neo4j refused, the message is Neo4j's */
	public static class GraphQueryException extends Exception {
		GraphQueryException(Neo4jException cause) {
			super(cause.getMessage(), cause);
		}
	}

	private final Driver driver;

	public GraphDataService(Driver driver) {
		this.driver = driver;
	}

	public GraphData load(String cypher) throws GraphQueryException {
		try (Session session = driver.session(SessionConfig.builder().withDefaultAccessMode(AccessMode.READ).build())) {
			return session.executeRead(tx -> {
				Collector collector = new Collector(MAX_ELEMENTS);
				Result result = tx.run(cypher);
				while (!collector.truncated && result.hasNext()) {
					result.next().values().forEach(value -> collector.add(value.asObject()));
				}
				return collector.toGraphData();
			}, TransactionConfig.builder().withTimeout(TIMEOUT).build());
		}
		catch (Neo4jException e) {
			throw new GraphQueryException(e);
		}
	}

	/** collects every node and relationship once, wherever it stands in the result */
	static class Collector {
		private final int limit;
		private final Map<Long, Object> nodes = new LinkedHashMap<>();
		private final Map<Long, Object> relationships = new LinkedHashMap<>();
		private final List<String> withoutWinners = new ArrayList<>();
		private boolean truncated;

		Collector(int limit) {
			this.limit = limit;
		}

		void add(Object value) {
			if (value instanceof Node node) {
				put(nodes, id(node.elementId()), Map.of("labels", labels(node)), node);
			}
			else if (value instanceof Relationship relationship) {
				put(relationships, id(relationship.elementId()), Map.of("type", relationship.type(),
						"start", id(relationship.startNodeElementId()), "end", id(relationship.endNodeElementId())),
						relationship);
			}
			else if (value instanceof Path path) {
				path.nodes().forEach(this::add);
				path.relationships().forEach(this::add);
			}
			else if (value instanceof Iterable<?> list) {
				list.forEach(this::add);
			}
			else if (value instanceof Map<?, ?> map) {
				map.values().forEach(this::add);
			}
		}

		private void put(Map<Long, Object> target, long id, Map<String, Object> fields, Entity entity) {
			if (target.containsKey(id)) {
				return;
			}
			if (nodes.size() + relationships.size() >= limit) {
				truncated = true;
				return;
			}
			Map<String, Object> element = new LinkedHashMap<>(fields);
			element.put("id", id);
			Map<String, Object> properties = new LinkedHashMap<>();
			entity.asMap().forEach((key, property) -> properties.put(key, plain(property)));
			element.put("properties", properties);
			target.put(id, element);
			if (entity instanceof Node && "Finished".equals(properties.get("statusname")) && properties.get("winners") == null) {
				withoutWinners.add(String.valueOf(properties.get("gameId")));
			}
		}

		private static List<String> labels(Node node) {
			List<String> labels = new ArrayList<>();
			node.labels().forEach(labels::add);
			return labels;
		}

		/** text, numbers, booleans and lists as they are, everything else (dates, points) as text */
		private static Object plain(Object property) {
			if (property instanceof Double number && !Double.isFinite(number)) {
				return number.toString();
			}
			if (property == null || property instanceof String || property instanceof Number
					|| property instanceof Boolean) {
				return property;
			}
			if (property instanceof List<?> list) {
				return list.stream().map(Collector::plain).toList();
			}
			return property.toString();
		}

		GraphData toGraphData() {
			String json = new Gson().toJson(Map.of("nodes", nodes.values(), "relationships", relationships.values()));
			return new GraphData(json, nodes.size(), relationships.size(), truncated, List.copyOf(withoutWinners));
		}
	}

	/** the number neovis needs: the last part of an element id like "4:5f1c…:123" */
	static long id(String elementId) {
		return Long.parseLong(elementId.substring(elementId.lastIndexOf(':') + 1));
	}
}

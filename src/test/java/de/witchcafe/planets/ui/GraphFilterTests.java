package de.witchcafe.planets.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import de.witchcafe.planets.ui.GraphFilter.Condition;
import de.witchcafe.planets.ui.GraphFilter.Group;
import de.witchcafe.planets.ui.GraphFilter.Junction;
import de.witchcafe.planets.ui.GraphFilter.Operator;
import de.witchcafe.planets.ui.GraphFilter.Target;

class GraphFilterTests {

	@Test
	void testAllNodes() {
		GraphFilter filter = new GraphFilter(Condition.all());
		assertEquals("MATCH (n)-[r]-(m)\nWHERE true\nWITH DISTINCT r\nRETURN startNode(r) AS n, r, endNode(r) AS m", filter.toCypher());
	}

	@Test
	void testGamesSince() {
		GraphFilter filter = new GraphFilter(new Condition("Player", "accountid", Operator.EQUALS, "42"));
		filter.setGamesSince(java.time.LocalDate.of(2026, 5, 16));
		assertEquals("MATCH (n)-[r]-(m)\nWHERE ((n:Player AND n.accountid = '42'))\n"
				+ "AND (NOT n:Game OR n.datecreated >= '2026-05-16') AND (NOT m:Game OR m.datecreated >= '2026-05-16')\n"
				+ "WITH DISTINCT r\nRETURN startNode(r) AS n, r, endNode(r) AS m", filter.toCypher());
	}

	@Test
	void testCountGames() {
		GraphFilter filter = new GraphFilter(Condition.all());
		Condition player = new Condition("Player", "accountid", Operator.EQUALS, "42");
		assertEquals("MATCH (n)-[r]-(m)\nWHERE (n:Player AND n.accountid = '42')\n"
				+ "UNWIND [x IN [n, m] WHERE x:Game] AS g\nWITH DISTINCT g\nRETURN count(g) AS total, count(g) AS shown",
				filter.countGamesCypher(player));
		filter.setGamesSince(java.time.LocalDate.of(2026, 5, 16));
		assertTrue(filter.countGamesCypher(player)
				.endsWith("count(CASE WHEN g.datecreated >= '2026-05-16' THEN 1 END) AS shown"));
	}

	@Test
	void testAlternativesAndNestedGroup() {
		GraphFilter filter = new GraphFilter(new Condition("Game", "gameId", Operator.EQUALS, "664877"));
		Group group = filter.getRoot().add(new Group(Junction.AND));
		group.add(new Condition("Player", "name", Operator.IN, "lomize, o'neil"));
		Condition running = group.add(new Condition("Game", "statusname", Operator.EQUALS, "Running"));
		running.setTarget(Target.NEIGHBOUR);

		assertEquals("(n:Game AND n.gameId = '664877') OR "
				+ "((n:Player AND n.name IN ['lomize', 'o\\'neil']) AND (m:Game AND m.statusname = 'Running'))",
				filter.getRoot().toCypher());
	}

	@Test
	void testAddAlternativeWrapsAndRoot() {
		GraphFilter filter = new GraphFilter(Condition.all());
		Group oldRoot = filter.getRoot();
		oldRoot.setJunction(Junction.AND);
		filter.addAlternative(new Condition("Player", "accountid", Operator.EQUALS, "42"));

		assertEquals(Junction.OR, filter.getRoot().getJunction());
		assertSame(oldRoot, filter.getRoot().getChildren().get(0));
		assertEquals("(true) OR (n:Player AND n.accountid = '42')", filter.getRoot().toCypher());
	}

	@Test
	void testRemoveValue() {
		GraphFilter filter = new GraphFilter(new Condition("Game", "gameId", Operator.EQUALS, "664877"));
		filter.addAlternative(new Condition("Player", "name", Operator.IN, "lomize, moulliez d"));
		Group group = filter.getRoot().add(new Group(Junction.AND));
		group.add(new Condition("Game", "gameId", Operator.EQUALS, "1"));

		assertEquals(2, filter.alternatives().size(), "conditions in AND groups only narrow the filter");
		assertFalse(filter.removeValue("Game", "gameId", "1"));
		assertTrue(filter.removeValue("Player", "name", "lomize"));
		assertTrue(filter.removeValue("Game", "gameId", "664877"));

		assertEquals("(n:Player AND n.name IN ['moulliez d']) OR ((n:Game AND n.gameId = '1'))", filter.getRoot().toCypher());
	}

	@Test
	void testNamedPlayers() {
		GraphFilter filter = new GraphFilter(new Condition("Player", "name", Operator.EQUALS, "lomize"));
		Group group = filter.getRoot().add(new Group(Junction.AND));
		group.add(new Condition("Player", "name", Operator.IN, "moulliez d, lomize")).setTarget(Target.NEIGHBOUR);
		group.add(new Condition("Player", "accountid", Operator.EQUALS, "42"));
		group.add(new Condition("Player", "name", Operator.NOT_EQUALS, "strixy"));
		group.add(new Condition("Player", "name", Operator.EQUALS, ""));
		group.add(new Condition("Game", "name", Operator.EQUALS, "a game"));

		assertEquals(java.util.List.of("lomize", "moulliez d"), filter.namedPlayers("name"));
		assertEquals(java.util.List.of("42"), filter.namedPlayers("accountid"));
	}

	@Test
	void testJsonRoundTrip() {
		GraphFilter filter = new GraphFilter(new Condition("Game", "gameId", Operator.EQUALS, "664877"));
		Group group = filter.getRoot().add(new Group(Junction.AND));
		group.add(new Condition("Player", "name", Operator.IN, "lomize, o'neil"));
		Condition all = group.add(Condition.all());
		all.setTarget(Target.NEIGHBOUR);

		GraphFilter copy = new GraphFilter(Condition.all());
		copy.fromJson(filter.toJson());

		assertEquals(filter.toCypher(), copy.toCypher());
		assertEquals(filter.toJson(), copy.toJson());
		assertSame(copy.getRoot(), copy.getRoot().getChildren().get(1).getParent());
	}

	@Test
	void testEmptyGroupsAndIdentifiers() {
		assertEquals("false", new Group(Junction.OR).toCypher());
		assertEquals("true", new Group(Junction.AND).toCypher());
		assertEquals("n:`Odd Label`", new Condition("Odd Label", null, Operator.EQUALS, null).toCypher());
	}
}

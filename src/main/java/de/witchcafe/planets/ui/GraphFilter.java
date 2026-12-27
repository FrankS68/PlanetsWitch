package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.t;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Filter of the graph view as AND/OR tree. Every condition is evaluated on the start node n
 * or on its neighbour m of the pattern (n)-[r]-(m), so a match always brings its connections along.
 */
public class GraphFilter {

	public enum Junction {
		AND("filter.and"), OR("filter.or");

		/** key of the text */
		private final String caption;

		Junction(String caption) {
			this.caption = caption;
		}

		@Override
		public String toString() {
			return t(caption);
		}
	}

	public enum Target {
		START("n", "filter.node"), NEIGHBOUR("m", "filter.neighbour");

		final String variable;
		/** key of the text */
		private final String caption;

		Target(String variable, String caption) {
			this.variable = variable;
			this.caption = caption;
		}

		@Override
		public String toString() {
			return t(caption);
		}
	}

	public enum Operator {
		EQUALS("="), NOT_EQUALS("<>"), STARTS_WITH("STARTS WITH"), ENDS_WITH("ENDS WITH"), CONTAINS("CONTAINS"), IN("IN"), REGEX("=~");

		final String cypher;

		Operator(String cypher) {
			this.cypher = cypher;
		}

		@Override
		public String toString() {
			return cypher;
		}
	}

	public abstract static class Node {
		Group parent;

		public Group getParent() {
			return parent;
		}

		abstract String toCypher();

		public abstract String describe();
	}

	public static class Group extends Node {
		Junction junction;
		final List<Node> children = new ArrayList<>();

		public Group(Junction junction, Node... children) {
			this.junction = junction;
			Arrays.stream(children).forEach(this::add);
		}

		public <T extends Node> T add(T child) {
			child.parent = this;
			children.add(child);
			return child;
		}

		public void remove(Node child) {
			children.remove(child);
			child.parent = null;
		}

		public List<Node> getChildren() {
			return children;
		}

		public Junction getJunction() {
			return junction;
		}

		public void setJunction(Junction junction) {
			this.junction = junction;
		}

		@Override
		String toCypher() {
			if (children.isEmpty()) {
				// neutral element: an empty AND matches everything, an empty OR nothing
				return junction == Junction.AND ? "true" : "false";
			}
			return children.stream()
					.map(child -> child instanceof Group ? "(" + child.toCypher() + ")" : child.toCypher())
					.collect(Collectors.joining(" " + junction.name() + " "));
		}

		@Override
		public String describe() {
			return junction.toString();
		}
	}

	public static class Condition extends Node {
		Target target = Target.START;
		String label;
		String property;
		Operator operator = Operator.EQUALS;
		String value;

		public Condition() {
		}

		public Condition(String label, String property, Operator operator, String value) {
			this.label = label;
			this.property = property;
			this.operator = operator;
			this.value = value;
		}

		public static Condition all() {
			return new Condition();
		}

		/** true when the condition selects start nodes by a list of property values, e.g. one game or some players */
		boolean selectsValues() {
			return target == Target.START && !isBlank(label) && !isBlank(property)
					&& (operator == Operator.EQUALS || operator == Operator.IN);
		}

		public List<String> values() {
			if (operator != Operator.IN) {
				return List.of(value == null ? "" : value);
			}
			return Arrays.stream((value == null ? "" : value).split(","))
					.map(String::trim)
					.filter(v -> !v.isEmpty())
					.toList();
		}

		@Override
		String toCypher() {
			String variable = target.variable;
			List<String> parts = new ArrayList<>();
			if (!isBlank(label)) {
				parts.add(variable + ":" + identifier(label));
			}
			if (!isBlank(property)) {
				parts.add(variable + "." + identifier(property) + " " + operator.cypher + " " + literal());
			}
			if (parts.isEmpty()) {
				return "true";
			}
			return parts.size() == 1 ? parts.get(0) : "(" + String.join(" AND ", parts) + ")";
		}

		private String literal() {
			if (operator == Operator.IN) {
				return values().stream()
						.map(GraphFilter::quote)
						.collect(Collectors.joining(", ", "[", "]"));
			}
			return quote(value == null ? "" : value);
		}

		@Override
		public String describe() {
			if (isBlank(label) && isBlank(property)) {
				return t("filter.everything", target);
			}
			String text = target + ": " + (isBlank(label) ? "*" : label);
			if (!isBlank(property)) {
				text += "." + property + " " + operator.cypher + " " + (value == null ? "" : value);
			}
			return text;
		}

		public Target getTarget() {
			return target;
		}

		public void setTarget(Target target) {
			this.target = target;
		}

		public String getLabel() {
			return label;
		}

		public void setLabel(String label) {
			this.label = label;
		}

		public String getProperty() {
			return property;
		}

		public void setProperty(String property) {
			this.property = property;
		}

		public Operator getOperator() {
			return operator;
		}

		public void setOperator(Operator operator) {
			this.operator = operator;
		}

		public String getValue() {
			return value;
		}

		public void setValue(String value) {
			this.value = value;
		}
	}

	private Group root;
	/** only games created on or after this day are shown; null shows all. Not part of saved searches. */
	private LocalDate gamesSince;

	public GraphFilter(Node initial) {
		reset(initial);
	}

	public void reset(Node initial) {
		root = new Group(Junction.OR, initial);
	}

	/** an empty filter matches nothing; additive loads from the context menu become its OR branches */
	public void clear() {
		root = new Group(Junction.OR);
	}

	public boolean isEmpty() {
		return root.children.isEmpty();
	}

	public LocalDate getGamesSince() {
		return gamesSince;
	}

	public void setGamesSince(LocalDate gamesSince) {
		this.gamesSince = gamesSince;
	}

	public Group getRoot() {
		return root;
	}

	/**
	 * Adds a condition as OR branch, so the already shown graph stays part of the filter.
	 * A root combined with AND is wrapped first.
	 */
	public Condition addAlternative(Condition condition) {
		if (root.junction != Junction.OR) {
			Group old = root;
			root = new Group(Junction.OR);
			root.add(old);
		}
		return root.add(condition);
	}

	/**
	 * Conditions of OR groups that select nodes by value. Each of them adds its nodes to the graph,
	 * so a node matched by one of them can be removed from the filter again.
	 */
	public List<Condition> alternatives() {
		List<Condition> result = new ArrayList<>();
		collectAlternatives(root, result);
		return result;
	}

	private static void collectAlternatives(Group group, List<Condition> result) {
		for (Node child : group.children) {
			if (child instanceof Group childGroup) {
				collectAlternatives(childGroup, result);
			} else if (group.junction == Junction.OR && child instanceof Condition condition && condition.selectsValues()) {
				result.add(condition);
			}
		}
	}

	/**
	 * The values of all conditions, anywhere in the tree, that name players by this property
	 * ("name" or "accountid") exactly.
	 */
	public List<String> namedPlayers(String property) {
		List<String> result = new ArrayList<>();
		collectPlayers(root, property, result);
		return result.stream().distinct().toList();
	}

	private static void collectPlayers(Group group, String property, List<String> result) {
		for (Node child : group.children) {
			if (child instanceof Group childGroup) {
				collectPlayers(childGroup, property, result);
			} else if (child instanceof Condition condition && "Player".equals(condition.label)
					&& property.equals(condition.property)
					&& (condition.operator == Operator.EQUALS || condition.operator == Operator.IN)) {
				condition.values().stream().filter(value -> !value.isBlank()).forEach(result::add);
			}
		}
	}

	/**
	 * Removes the node with this property value from all alternatives: from an IN list only the value,
	 * otherwise the whole condition.
	 *
	 * @return whether the filter was changed
	 */
	public boolean removeValue(String label, String property, String value) {
		boolean changed = false;
		for (Condition condition : alternatives()) {
			List<String> values = condition.values();
			if (!label.equals(condition.label) || !property.equals(condition.property) || !values.contains(value)) {
				continue;
			}
			List<String> remaining = values.stream().filter(v -> !v.equals(value)).toList();
			if (remaining.isEmpty()) {
				condition.parent.remove(condition);
			} else {
				condition.value = String.join(", ", remaining);
			}
			changed = true;
		}
		return changed;
	}

	public String toCypher() {
		return toCypher(root);
	}

	/** the tree as JSON, to store it as saved search */
	public String toJson() {
		return toJsonObject(root).toString();
	}

	/** replaces the tree with the one stored by {@link #toJson()} */
	public void fromJson(String json) {
		Node node = fromJsonObject(JsonParser.parseString(json).getAsJsonObject());
		root = node instanceof Group group ? group : new Group(Junction.OR, node);
	}

	private static JsonObject toJsonObject(Node node) {
		JsonObject json = new JsonObject();
		if (node instanceof Group group) {
			json.addProperty("junction", group.junction.name());
			JsonArray children = new JsonArray();
			group.children.forEach(child -> children.add(toJsonObject(child)));
			json.add("children", children);
		} else if (node instanceof Condition condition) {
			json.addProperty("target", condition.target.name());
			json.addProperty("label", condition.label);
			json.addProperty("property", condition.property);
			json.addProperty("operator", condition.operator.name());
			json.addProperty("value", condition.value);
		}
		return json;
	}

	private static Node fromJsonObject(JsonObject json) {
		if (json.has("junction")) {
			Group group = new Group(Junction.valueOf(json.get("junction").getAsString()));
			json.getAsJsonArray("children").forEach(child -> group.add(fromJsonObject(child.getAsJsonObject())));
			return group;
		}
		Condition condition = new Condition(string(json, "label"), string(json, "property"),
				Operator.valueOf(json.get("operator").getAsString()), string(json, "value"));
		condition.target = Target.valueOf(json.get("target").getAsString());
		return condition;
	}

	private static String string(JsonObject json, String key) {
		return json.has(key) && !json.get(key).isJsonNull() ? json.get(key).getAsString() : null;
	}

	/**
	 * Counts the games a condition brings into the graph (the matched nodes and their neighbours):
	 * all of them and those shown with the current "Spiele seit" date. Returns total and shown.
	 */
	public String countGamesCypher(Node node) {
		String shown = gamesSince == null ? "count(g)"
				: "count(CASE WHEN g.datecreated >= " + gamesSinceLiteral() + " THEN 1 END)";
		return "MATCH (n)-[r]-(m)\nWHERE " + node.toCypher()
				+ "\nUNWIND [x IN [n, m] WHERE x:Game] AS g\nWITH DISTINCT g\nRETURN count(g) AS total, "
				+ shown + " AS shown";
	}

	public String toCypher(Node node) {
		String where = gamesSince == null ? node.toCypher()
				: "(" + node.toCypher() + ")\nAND " + gameCreatedSince("n") + " AND " + gameCreatedSince("m");
		// the undirected pattern finds every relationship twice, the graph needs it once
		return "MATCH (n)-[r]-(m)\nWHERE " + where + "\nWITH DISTINCT r\nRETURN startNode(r) AS n, r, endNode(r) AS m";
	}

	/** games without datecreated (details never loaded) are left out, their age is unknown */
	private String gameCreatedSince(String variable) {
		return String.format("(NOT %1$s:Game OR %1$s.datecreated >= %2$s)", variable, gamesSinceLiteral());
	}

	/** datecreated is stored as ISO string (e.g. 2026-05-16T10:00:00Z), so a date prefix compares correctly */
	String gamesSinceLiteral() {
		return quote(gamesSince.toString());
	}

	static String quote(String value) {
		return "'" + value.replace("\\", "\\\\").replace("'", "\\'") + "'";
	}

	static String identifier(String name) {
		// no backslash: Cypher could read its unicode escape as the closing backtick
		return name.matches("[A-Za-z_][A-Za-z0-9_]*") ? name : "`" + name.replace("\\", "").replace("`", "``") + "`";
	}

	private static boolean isBlank(String s) {
		return s == null || s.isBlank();
	}
}

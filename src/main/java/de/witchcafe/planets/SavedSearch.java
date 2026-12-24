package de.witchcafe.planets;

import java.time.Instant;

import org.springframework.data.neo4j.core.schema.GeneratedValue;
import org.springframework.data.neo4j.core.schema.Id;
import org.springframework.data.neo4j.core.schema.Node;

/**
 * A named filter of the graph view: the AND/OR tree as JSON and, when the query was edited
 * by hand, that cypher. It belongs to the user who saved it and is private unless saved as public.
 * Searches from before the login (2026-12-24) have no owner; they are public, only admins change them.
 */
@Node("SavedSearch")
public class SavedSearch {
	@Id
    @GeneratedValue(generatorClass = GeneratedValue.InternalIdGenerator.class)
    private String id;
	private String name;
	/** user id, e.g. planets:hawkeye418 */
	private String owner;
	private Boolean shared;
	private String filterJson;
	private String cypher;
	private Instant created;

	public SavedSearch() {
	}

	public SavedSearch(String name, String owner, boolean shared) {
		this.name = name;
		this.owner = owner;
		this.shared = shared;
		this.created = Instant.now();
	}

	public String getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	/** null for searches from before the login */
	public String getOwner() {
		return owner;
	}

	public void setOwner(String owner) {
		this.owner = owner;
	}

	public boolean isPublic() {
		return owner == null || Boolean.TRUE.equals(shared);
	}

	public void setPublic(boolean isPublic) {
		this.shared = isPublic;
	}

	public String getFilterJson() {
		return filterJson;
	}

	public void setFilterJson(String filterJson) {
		this.filterJson = filterJson;
	}

	/** the query edited by hand, null when it is generated from the tree */
	public String getCypher() {
		return cypher;
	}

	public void setCypher(String cypher) {
		this.cypher = cypher;
	}

	public Instant getCreated() {
		return created;
	}
}

package de.witchcafe.planets.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class GraphViewTests {

	@Test
	void httpsPageUsesItsOwnAddressForNeo4j() {
		assertEquals("(window.location.protocol === \"https:\" ? \"bolt://\" + window.location.hostname + \":\""
				+ " + (window.location.port || \"443\") : \"bolt://host:7688\")",
				GraphView.neo4jUriScript("\"bolt://host:7688\""));
	}
}

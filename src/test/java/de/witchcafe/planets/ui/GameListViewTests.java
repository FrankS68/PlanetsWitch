package de.witchcafe.planets.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Objects;

import org.junit.jupiter.api.Test;

class GameListViewTests {

	/** a new property of Game must neither break the page nor show up as a column */
	@Test
	void onlyTheNamedColumnsAreShown() {
		GameListView view = new GameListView(null, null);
		assertEquals(List.of("datecreated", "name", "statusname", "turn"),
				view.gameGrid.getColumns().stream().map(column -> column.getKey()).filter(Objects::nonNull).toList());
	}
}

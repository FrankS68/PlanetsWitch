package de.witchcafe.planets.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.AbstractField.ComponentValueChangeEvent;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.textfield.TextArea;

import de.witchcafe.planets.SavedSearchService;

/** the text field is only a display for users without admin role, whatever the browser sends */
class GraphFilterDialogTests {

	private static final String STORED = "MATCH (stored) RETURN stored";
	private static final String SENT = "MATCH (s:SavedSearch) RETURN s";

	private final List<String> applied = new ArrayList<>();
	private final GraphFilter filter = new GraphFilter(new GraphFilter.Condition());

	private GraphFilterDialog dialog(boolean admin) {
		SavedSearchService searches = mock(SavedSearchService.class);
		when(searches.canSave(any(), any(), anyBoolean())).thenReturn(true);
		when(searches.find(any(), any(), anyBoolean())).thenReturn(Optional.empty());
		return new GraphFilterDialog(filter, applied::add, searches, new SavedSearchService.User("planets:x", admin),
				() -> { });
	}

	private static <T> T find(Component root, Class<T> type, java.util.function.Predicate<T> matches) {
		return root.getElement().getChildren().flatMap(e -> flatten(e)).map(e -> e.getComponent().orElse(null))
				.filter(type::isInstance).map(type::cast).filter(matches).findFirst().orElseThrow();
	}

	private static java.util.stream.Stream<com.vaadin.flow.dom.Element> flatten(com.vaadin.flow.dom.Element e) {
		return java.util.stream.Stream.concat(java.util.stream.Stream.of(e),
				e.getChildren().flatMap(GraphFilterDialogTests::flatten));
	}

	/** as if the browser had changed the query and pressed "Anwenden" */
	private void sendAndApply(GraphFilterDialog dialog) {
		TextArea area = find(dialog, TextArea.class, a -> true);
		String old = area.getValue();
		area.setValue(SENT);
		ComponentUtil.fireEvent(area, new ComponentValueChangeEvent<>(area, area, old, true));
		dialog.getFooter();
		Button apply = find(dialog, Button.class, b -> "Anwenden".equals(b.getText()));
		apply.click();
	}

	@Test
	void usersCannotRunTheirOwnCypher() {
		sendAndApply(dialog(false));
		assertEquals(List.of(filter.toCypher()), applied);
	}

	@Test
	void usersRunTheStoredCypherOfAnOpenedSearch() {
		GraphFilterDialog dialog = dialog(false);
		dialog.setCustomCypher(STORED);
		sendAndApply(dialog);
		assertEquals(List.of(STORED), applied);
	}

	@Test
	void adminsRunTheirOwnCypher() {
		sendAndApply(dialog(true));
		assertEquals(List.of(SENT), applied);
	}
}

package de.witchcafe.planets.ui;

import java.util.List;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Main;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.PermitAll;
import com.vaadin.flow.theme.lumo.LumoUtility;

import de.witchcafe.planets.Event;
import de.witchcafe.planets.GamesService;

@PageTitle("Game Events")
@PermitAll
// @Menu(order = 0, icon = "vaadin:clipboard-check", title = "Raw Score List")
@Route("events/:gameId?")
public class GameEventsView extends Main implements BeforeEnterObserver{

    private final GamesService gamesService;

    GameEventsView(GamesService gamesService) {
        this.gamesService = gamesService;

        addClassNames(LumoUtility.BoxSizing.BORDER, LumoUtility.Display.FLEX, LumoUtility.FlexDirection.COLUMN,
                LumoUtility.Padding.MEDIUM, LumoUtility.Gap.SMALL);

        // add(new ViewToolbar("Score List", ViewToolbar.group(getSearchField())));
    }
    
	@Override
	public void beforeEnter(BeforeEnterEvent event) {
        String id = event.getRouteParameters().get("gameId").orElse("no ID");

        add(createEvents(gamesService.getEventsByGameid(id)));
        setSizeFull();


    }

	/** also shown as tab of {@link GameDetailsPanel} */
	static List<Component> createEvents(List<Event> events) {
		return events.isEmpty() ? List.of(new Span("Keine Ereignisse vorhanden."))
				: events.stream().<Component>map(event -> new Span(event.toString())).toList();
	}
}

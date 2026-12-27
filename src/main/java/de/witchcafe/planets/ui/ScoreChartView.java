package de.witchcafe.planets.ui;

import java.util.List;
import java.util.Map;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Html;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.PermitAll;

import de.witchcafe.planets.Game;
import de.witchcafe.planets.GamesService;
import de.witchcafe.planets.SlotSeries;

/** one kind of score of all slots by turn, with the changes of players */
@PageTitle("Score List")
@PermitAll
@Route("shipscores/:gameId/:gameType")
public class ScoreChartView extends VerticalLayout implements BeforeEnterObserver {

	private static final Map<String, String> TITLES = Map.of(
			"planets", "Planeten", "freighters", "Frachter", "starbases", "Starbases", "capitalships", "Kriegsschiffe");

	private final GamesService gamesService;

	ScoreChartView(GamesService gamesService) {
		this.gamesService = gamesService;
	}

	@Override
	public void beforeEnter(BeforeEnterEvent event) {
		show(event.getRouteParameters().get("gameId").orElse("no ID"), event.getRouteParameters().get("gameType").orElse("planets"));
	}

	private void show(String gameId, String type) {
		removeAll();
		Game game = gamesService.getGame(gameId);
		add(new H2(String.format("%s [%s]", game.getName(), gameId)));
		add(createChart(gamesService.getScoreSeries(gameId, type), type));
	}

	/** chart and legend, also shown as tab of {@link GameDetailsPanel} */
	static List<Component> createChart(List<SlotSeries> series, String type) {
		String title = TITLES.getOrDefault(type, type);
		return List.of(new Html(SlotChart.createSvg(title + " je Zug", title, series.stream().map(SlotChart.Line::of).toList(), false)),
				new Span(SlotChart.LEGEND));
	}
}

package de.witchcafe.planets.ui;

import java.util.List;

import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.auth.AnonymousAllowed;

import de.witchcafe.planets.GameAnalysisService;
import de.witchcafe.planets.PlayerAnalysis;

/**
 * Lists the player analyses (tools/player_analysis.py); a click opens one as tab to the right of
 * the main view. Query parameter player opens that player's analysis, e.g. /playeranalysis?player=konstantin
 */
@Route("playeranalysis")
@PageTitle("Spieleranalyse")
@AnonymousAllowed
@Menu(order = 0, icon = "vaadin:user-card", title = "Spieleranalyse")
public class PlayerAnalysisView extends VerticalLayout implements BeforeEnterObserver {

	private final GameAnalysisService analysisService;
	private final AnalysisTabs analysisTabs;
	private final Grid<PlayerAnalysis> grid = new Grid<>();
	private final Span hint = new Span();

	PlayerAnalysisView(GameAnalysisService analysisService, AnalysisTabs analysisTabs) {
		this.analysisService = analysisService;
		this.analysisTabs = analysisTabs;
		grid.addColumn(PlayerAnalysis::username).setHeader("Spieler").setAutoWidth(true).setSortable(true);
		grid.addColumn(PlayerAnalysis::title).setHeader("Rang").setAutoWidth(true);
		grid.addColumn(player -> player.games().size()).setHeader("Spiele").setAutoWidth(true).setFlexGrow(0);
		grid.addColumn(PlayerAnalysis::generated).setHeader("Stand").setAutoWidth(true).setSortable(true);
		grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
		grid.addItemClickListener(event -> analysisTabs.open(event.getItem()));
		grid.setSizeFull();
		add(new Span("Klick auf einen Spieler öffnet seine Analyse rechts als Tab."), hint, grid);
		setSizeFull();
	}

	@Override
	public void beforeEnter(BeforeEnterEvent event) {
		List<PlayerAnalysis> players = analysisService.findAllPlayers();
		grid.setItems(players);
		hint.setVisible(players.isEmpty());
		hint.setText(String.format(
				"Noch keine Spieleranalysen in %s. Erzeugen mit: python -I tools/player_analysis.py <username>",
				analysisService.getAnalysisDir().toAbsolutePath()));
		event.getLocation().getQueryParameters().getSingleParameter("player")
				.flatMap(player -> players.stream().filter(analysis -> analysis.username().equalsIgnoreCase(player)).findFirst())
				.ifPresent(analysisTabs::open);
	}
}

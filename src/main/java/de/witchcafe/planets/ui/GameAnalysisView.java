package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.t;

import de.witchcafe.i18n.TranslatedTitle;
import java.util.List;

import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.PermitAll;

import de.witchcafe.base.ui.component.NarrowScreen;
import de.witchcafe.planets.GameAnalysis;
import de.witchcafe.planets.GameAnalysisService;

/**
 * Lists the analyses of the top officers' game archives (tools/game_analysis.py); a click opens
 * one as tab to the right of the main view. Query parameters game and slot open that analysis,
 * e.g. /analysis?game=633782&slot=7
 */
@Route("analysis")
@PermitAll
@Menu(order = 0, icon = "vaadin:line-chart", title = "Spielanalyse")
public class GameAnalysisView extends VerticalLayout implements TranslatedTitle, BeforeEnterObserver {

	private final GameAnalysisService analysisService;
	private final AnalysisTabs analysisTabs;
	private final Grid<GameAnalysis> grid = new Grid<>();
	private final Span hint = new Span();

	GameAnalysisView(GameAnalysisService analysisService, AnalysisTabs analysisTabs) {
		this.analysisService = analysisService;
		this.analysisTabs = analysisTabs;
		Grid.Column<GameAnalysis> id = grid.addColumn(GameAnalysis::gameId).setHeader(t("common.gameId")).setAutoWidth(true).setFlexGrow(0).setSortable(true);
		grid.addColumn(GameAnalysis::gameName).setHeader(t("common.game")).setAutoWidth(true).setSortable(true);
		grid.addColumn(GameAnalysis::username).setHeader(t("gameAnalyses.topOfficer")).setAutoWidth(true).setSortable(true);
		grid.addColumn(GameAnalysis::race).setHeader(t("common.race")).setAutoWidth(true);
		Grid.Column<GameAnalysis> slotColumn = grid.addColumn(GameAnalysis::slot).setHeader(t("common.slot")).setAutoWidth(true).setFlexGrow(0);
		grid.addColumn(GameAnalysis::turns).setHeader(t("common.turns")).setAutoWidth(true).setFlexGrow(0);
		grid.addColumn(analysis -> analysis.finishRank() != null && analysis.finishRank() > 0 ? analysis.finishRank() : null)
				.setHeader(t("common.rank")).setAutoWidth(true).setFlexGrow(0);
		grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
		grid.addItemClickListener(event -> analysisTabs.open(event.getItem()));
		NarrowScreen.hideColumns(grid, List.of(id, slotColumn));
		grid.setSizeFull();
		add(new Span(t("gameAnalyses.hint")), hint, grid);
		setSizeFull();
	}

	@Override
	public void beforeEnter(BeforeEnterEvent event) {
		List<GameAnalysis> analyses = analysisService.findAll();
		grid.setItems(analyses);
		hint.setVisible(analyses.isEmpty());
		hint.setText(t("gameAnalyses.none",
				analysisService.getAnalysisDir().toAbsolutePath()));
		String game = event.getLocation().getQueryParameters().getSingleParameter("game").orElse(null);
		String slot = event.getLocation().getQueryParameters().getSingleParameter("slot").orElse(null);
		if (game != null) {
			analyses.stream()
					.filter(analysis -> String.valueOf(analysis.gameId()).equals(game))
					.filter(analysis -> slot == null || String.valueOf(analysis.slot()).equals(slot))
					.findFirst().ifPresent(analysisTabs::open);
		}
	}
}

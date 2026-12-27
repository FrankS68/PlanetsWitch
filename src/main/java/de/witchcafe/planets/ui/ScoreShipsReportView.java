package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.t;

import de.witchcafe.i18n.TranslatedTitle;
import com.vaadin.flow.component.Html;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Main;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.BeforeEvent;
import com.vaadin.flow.router.HasUrlParameter;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.PermitAll;
import de.witchcafe.planets.GamesService;
import de.witchcafe.planets.Score;
import java.util.List;

@Route("ScoreShipss/:gameId?")
@PermitAll
@Menu(order = 0, icon = "vaadin:clipboard-check", title = "Score Ships List")
class ScoreShipsReportView extends Main implements TranslatedTitle, HasUrlParameter<String> {

	private final GamesService gamesService;

	ScoreShipsReportView(GamesService gamesService) {
		this.gamesService = gamesService;

	}

	@Override
	public void setParameter(BeforeEvent event, String gameId) {

		Html chartHtml = new Html(SlotChart.createSvg(t("chart.perTurn", t("common.warships")), t("common.warships"),
				gamesService.getScoreSeries(gameId, "capitalships").stream().map(SlotChart.Line::of).toList(), false));
        add(new H2(t("scores.game", gameId)), chartHtml, new Span(SlotChart.legend()));
		
	}

}

package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.t;

import de.witchcafe.i18n.TranslatedTitle;
import com.vaadin.flow.component.html.Main;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.PermitAll;
import com.vaadin.flow.theme.lumo.LumoUtility;

import de.witchcafe.base.ui.component.ViewToolbar;
import de.witchcafe.planets.GamesService;

@PermitAll
// @Menu(order = 0, icon = "vaadin:clipboard-check", title = "Raw Score List")
@Route("rawscores/:gameId?")
class ScoreListView extends Main implements TranslatedTitle, BeforeEnterObserver{

    private final GamesService gamesService;

    final ScoreGrid scoreGrid = new ScoreGrid();

    ScoreListView(GamesService gamesService) {
        this.gamesService = gamesService;

        setSizeFull();
        addClassNames(LumoUtility.BoxSizing.BORDER, LumoUtility.Display.FLEX, LumoUtility.FlexDirection.COLUMN,
                LumoUtility.Padding.MEDIUM, LumoUtility.Gap.SMALL);

        add(new ViewToolbar(t("scores.title"), ViewToolbar.group(scoreGrid.createSearchField())));
        add(scoreGrid);
    }
    
	@Override
	public void beforeEnter(BeforeEnterEvent event) {
        String id = event.getRouteParameters().get("gameId").orElse("no ID");

		scoreGrid.setScores(gamesService.getScoresByGameid(id),
				gamesService.getOccupancies(id, gamesService.loadGameDetails(id)));
    }

}

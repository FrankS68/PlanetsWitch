package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.t;

import de.witchcafe.i18n.TranslatedTitle;
import java.util.ArrayList;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Main;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.data.provider.ListDataProvider;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.PermitAll;

import de.witchcafe.base.ui.component.NarrowScreen;
import de.witchcafe.planets.GamesService;
import de.witchcafe.planets.Player;
import de.witchcafe.planets.PlayerRepository;
import java.util.List;

@Route("players")
@PermitAll

@Menu(order = 0, icon = "vaadin:clipboard-check", title = "Player List")
class PlayerListView extends Main implements TranslatedTitle {

    private final GamesService gamesService;
    private final PlayerRepository repository;
	private ListDataProvider<Player> dataProvider;


    PlayerListView(GamesService gamesService,PlayerRepository repository, AnalysisTabs analysisTabs) {
        this.gamesService = gamesService;
        this.repository = repository;

        Grid<Player> grid = new Grid<>(Player.class);
        // the name first, so it stays visible beside the analysis tabs
        grid.setColumns("name", "accountid", "historyLoaded", "activeGamesLoaded");
        grid.getColumns().forEach(column -> column.setHeader(t("playerList." + column.getKey())));
        grid.addComponentColumn(player -> analysisTabs.createPlayerButton(player.getName()))
        		.setHeader(t("common.playerAnalysis")).setAutoWidth(true).setFlexGrow(0).setFrozenToEnd(true);
        NarrowScreen.hideColumns(grid, List.of(grid.getColumnByKey("accountid"), grid.getColumnByKey("historyLoaded"),
        		grid.getColumnByKey("activeGamesLoaded")));
        dataProvider = new ListDataProvider<Player>(new ArrayList<Player>());
        grid.setDataProvider(dataProvider);
        add(grid);
        grid.setSizeFull();

        setSizeFull();

        // add(new Span("Player List"));
    }
    
    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        // the view is attached again when the first analysis tab opens or the last one closes
        dataProvider.getItems().clear();
        dataProvider.getItems().addAll(repository.findAll());
        dataProvider.refreshAll();
    }
}

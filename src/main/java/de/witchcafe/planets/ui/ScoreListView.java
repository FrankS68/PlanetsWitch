package de.witchcafe.planets.ui;

import java.util.ArrayList;
import de.witchcafe.base.ui.component.NarrowScreen;
import de.witchcafe.planets.SlotOccupancy;
import java.util.List;
import java.util.Map;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Main;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.provider.ListDataProvider;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.PermitAll;
import com.vaadin.flow.theme.lumo.LumoUtility;

import de.witchcafe.base.ui.component.ViewToolbar;
import de.witchcafe.planets.Game;
import de.witchcafe.planets.GamesService;
import de.witchcafe.planets.Score;

@PageTitle("Raw Score List")
@PermitAll
// @Menu(order = 0, icon = "vaadin:clipboard-check", title = "Raw Score List")
@Route("rawscores/:gameId?")
class ScoreListView extends Main implements BeforeEnterObserver{

    private final GamesService gamesService;

    final Grid<Score> scoreGrid;

	private ListDataProvider<Score> dataProvider;

	private Map<Integer, List<SlotOccupancy>> occupancies = Map.of();

    ScoreListView(GamesService gamesService) {
        this.gamesService = gamesService;


        scoreGrid = new Grid<>(Score.class);
        dataProvider = new ListDataProvider<Score>(new ArrayList<Score>());

        scoreGrid.setDataProvider(dataProvider);

        scoreGrid.setColumns("turn", "slot", "name", "planets", "starbases", "capitalships", "freighters");
        scoreGrid.getColumnByKey("name").setHeader("Slot am Spielende");
        // the api names the last player of the slot in all turns
        scoreGrid.addColumn(this::getPlayer).setKey("player").setHeader("Spieler in diesem Zug").setSortable(true);
        scoreGrid.setColumnOrder(List.of("turn", "slot", "player", "name", "planets", "starbases", "capitalships", "freighters")
        		.stream().map(scoreGrid::getColumnByKey).toList());

        NarrowScreen.hideColumns(scoreGrid, List.of(scoreGrid.getColumnByKey("name")));
        scoreGrid.setSizeFull();

        setSizeFull();
        addClassNames(LumoUtility.BoxSizing.BORDER, LumoUtility.Display.FLEX, LumoUtility.FlexDirection.COLUMN,
                LumoUtility.Padding.MEDIUM, LumoUtility.Gap.SMALL);

        add(new ViewToolbar("Score List", ViewToolbar.group(getSearchField())));
        add(scoreGrid);
    }
    
	private String getPlayer(Score score) {
		return SlotOccupancy.reported(occupancies.getOrDefault(score.getSlot(), List.of()), (int) Double.parseDouble(score.getTurn()))
				.map(SlotOccupancy::username).orElse("unbesetzt");
	}

	private TextField getSearchField() {
		// Das Suchfeld erstellen
		TextField searchField = new TextField();
		searchField.setPlaceholder("Suche nach Name oder Typ...");
		searchField.setPrefixComponent(new Icon(VaadinIcon.SEARCH));
		searchField.setClearButtonVisible(true); // Erlaubt schnelles Löschen der Suche
		searchField.setValueChangeMode(ValueChangeMode.EAGER); // Filtert sofort beim Tippen

		// Die Filter-Logik
		searchField.addValueChangeListener(event -> {
		    String searchTerm = event.getValue().trim().toLowerCase();
		    
		    dataProvider.setFilter(game -> {
		        if (searchTerm.isEmpty()) return true;
		        
		        boolean matches = game.getName() != null && 
		                              game.getName().toLowerCase().contains(searchTerm);
		        matches |= getPlayer(game).toLowerCase().contains(searchTerm);
		        /*
		        matches |= game.getStatusname() != null && 
		                              game.getStatusname().toLowerCase().contains(searchTerm);
		                              */
		        return matches;
		    });
		});
		return searchField;
	}

	@Override
	public void beforeEnter(BeforeEnterEvent event) {
        String id = event.getRouteParameters().get("gameId").orElse("no ID");
        String type = event.getRouteParameters().get("gameType").orElse("planets");

		occupancies = gamesService.getOccupancies(id, gamesService.loadGameDetails(id));
		dataProvider.getItems().clear();
		dataProvider.getItems().addAll(gamesService.getScoresByGameid(id));
		dataProvider.refreshAll();	
    }

}

package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.t;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.provider.ListDataProvider;
import com.vaadin.flow.data.value.ValueChangeMode;

import de.witchcafe.base.ui.component.NarrowScreen;
import de.witchcafe.planets.Score;
import de.witchcafe.planets.SlotOccupancy;

/** The scores of one game by turn and slot. Used by {@link ScoreListView} and as tab of {@link GameDetailsPanel}. */
class ScoreGrid extends Grid<Score> {

	private final ListDataProvider<Score> dataProvider = new ListDataProvider<>(new ArrayList<>());

	private Map<Integer, List<SlotOccupancy>> occupancies = Map.of();

	ScoreGrid() {
		super(Score.class);
		setDataProvider(dataProvider);
		setColumns("turn", "slot", "name", "planets", "starbases", "capitalships", "freighters");
		List.of("turn", "slot", "planets", "starbases", "capitalships", "freighters")
				.forEach(key -> getColumnByKey(key).setHeader(t("scores." + key)));
		getColumnByKey("name").setHeader(t("scores.slotAtEnd"));
		// the api names the last player of the slot in all turns
		addColumn(this::getPlayer).setKey("player").setHeader(t("scores.playerInTurn")).setSortable(true);
		setColumnOrder(List.of("turn", "slot", "player", "name", "planets", "starbases", "capitalships", "freighters")
				.stream().map(this::getColumnByKey).toList());
		NarrowScreen.hideColumns(this, List.of(getColumnByKey("name")));
		setSizeFull();
	}

	void setScores(List<Score> scores, Map<Integer, List<SlotOccupancy>> occupancies) {
		this.occupancies = occupancies;
		dataProvider.getItems().clear();
		dataProvider.getItems().addAll(scores);
		dataProvider.refreshAll();
	}

	private String getPlayer(Score score) {
		return SlotOccupancy.reported(occupancies.getOrDefault(score.getSlot(), List.of()), (int) Double.parseDouble(score.getTurn()))
				.map(SlotOccupancy::username).orElse(t("common.vacant"));
	}

	TextField createSearchField() {
		// Das Suchfeld erstellen
		TextField searchField = new TextField();
		searchField.setPlaceholder(t("common.searchNameOrType"));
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
		        return matches;
		    });
		});
		return searchField;
	}
}

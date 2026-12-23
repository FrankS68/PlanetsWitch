package de.witchcafe.planets.ui;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;

import com.vaadin.flow.component.Html;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.TabSheet;

import de.witchcafe.planets.GameAnalysis;
import de.witchcafe.planets.GameAnalysisService;
import de.witchcafe.planets.GamesService;
import de.witchcafe.planets.PlayerMatrixService;

/**
 * The details of one game as planets.nu returns them: description, players and all other values,
 * with buttons for the game analyses that exist, and the player matrix as second tab. Shown as a tab of {@link AnalysisTabs}.
 */
class GameDetailsPanel extends TabSheet {

	/** shown at the top or of no use */
	private static final Set<String> HIDDEN = Set.of("name", "shortdescription", "description", "password", "lastbackuppath");

	private final String gameId;
	private final GamesService gamesService;
	private final GameAnalysisService analysisService;
	private final Consumer<GameAnalysis> openAnalysis;
	private final VerticalLayout details = new VerticalLayout();

	GameDetailsPanel(String gameId, GamesService gamesService, GameAnalysisService analysisService,
			PlayerMatrixService matrixService, Consumer<GameAnalysis> openAnalysis) {
		this.gameId = gameId;
		this.gamesService = gamesService;
		this.analysisService = analysisService;
		this.openAnalysis = openAnalysis;
		setWidthFull();
		details.setPadding(false);
		add("Details", details);
		PlayerMatrixPanel matrix = new PlayerMatrixPanel(matrixService);
		Tab matrixTab = add("Spieler-Matrix", matrix);
		matrixTab.setTooltipText("Wer von den Spielern schon mit wem gespielt hat");
		// loads the history of every player, so only when it is wanted
		addSelectedChangeListener(event -> {
			if (event.getSelectedTab() == matrixTab && matrix.getComponentCount() == 0) {
				matrix.load(gameId, () -> {
				});
			}
		});
		load();
	}

	/** planets.nu takes some seconds to answer, so it is asked in the background */
	private void load() {
		details.removeAll();
		details.add(new Span("Lädt …"));
		UI ui = UI.getCurrent();
		PlayerDeepAnalysisPanel.poll(ui, 1);
		new Thread(() -> {
			Map<String, Object> info = null;
			String error = null;
			try {
				info = gamesService.loadGameDetails(gameId);
			}
			catch (Exception exc) {
				error = String.valueOf(exc.getMessage());
			}
			Map<String, Object> loaded = info;
			String failure = error;
			ui.access(() -> {
				PlayerDeepAnalysisPanel.poll(ui, -1);
				details.removeAll();
				if (failure != null) {
					details.add(new Span("Laden von planets.nu fehlgeschlagen: " + failure), new Button("Noch einmal", event -> load()),
							createAnalyses());
				}
				else if (loaded == null || !(loaded.get("game") instanceof Map<?, ?> game)) {
					details.add(new Span(String.format("Kein Spiel mit ID %s bei planets.nu gefunden.", gameId)), createAnalyses());
				}
				else {
					show(game, loaded.get("players") instanceof List<?> players ? players : List.of());
				}
			});
		}, "game-details-" + gameId).start();
	}

	private void show(Map<?, ?> game, List<?> players) {
		details.add(new H3(String.format("%s [%s]", text(game, "name"), gameId)));
		details.add(new Span(String.format("%s · Zug %s · erstellt %s%s", text(game, "statusname"), text(game, "turn"),
				text(game, "datecreated"), text(game, "dateended").isEmpty() || !"Finished".equals(text(game, "statusname")) ? ""
						: " · beendet " + text(game, "dateended"))));
		details.add(createAnalyses());
		if (!text(game, "shortdescription").isEmpty()) {
			details.add(new H4(text(game, "shortdescription")));
		}
		// the text comes from the creator of the game
		details.add(new Html("<div>" + Jsoup.clean(text(game, "description"), Safelist.basic()) + "</div>"));

		details.add(new H4("Spieler"), createPlayers(players.stream().filter(Map.class::isInstance).<Map<?, ?>>map(Map.class::cast).toList()));

		Grid<String> values = new Grid<>();
		values.addColumn(key -> key).setHeader("Angabe").setAutoWidth(true).setFlexGrow(0);
		values.addColumn(key -> text(game, key)).setHeader("Wert");
		values.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES, GridVariant.LUMO_WRAP_CELL_CONTENT);
		values.setAllRowsVisible(true);
		values.setItems(game.keySet().stream().map(String::valueOf)
				.filter(key -> !HIDDEN.contains(key) && !text(game, key).isEmpty()).toList());
		Details all = new Details("Alle Angaben", values);
		all.setWidthFull();
		details.add(all);
	}

	private HorizontalLayout createAnalyses() {
		HorizontalLayout row = new HorizontalLayout();
		row.setWrap(true);
		List<GameAnalysis> analyses = analysisService.findByGame(Long.parseLong(gameId));
		if (analyses.isEmpty()) {
			row.add(new Span("Für dieses Spiel gibt es noch keine Spielanalyse."));
		}
		analyses.forEach(analysis -> {
			Button button = new Button("Spielanalyse " + analysis.username(), event -> openAnalysis.accept(analysis));
			button.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
			button.setTooltipText(analysis.getLabel());
			row.add(button);
		});
		return row;
	}

	private static Grid<Map<?, ?>> createPlayers(List<Map<?, ?>> players) {
		Grid<Map<?, ?>> grid = new Grid<>();
		grid.addColumn(player -> text(player, "id")).setHeader("Slot").setAutoWidth(true).setFlexGrow(0);
		grid.addColumn(player -> "dead".equals(text(player, "username")) ? "ausgeschieden" : text(player, "username"))
				.setHeader("Spieler").setAutoWidth(true);
		grid.addColumn(player -> PlayerMatrixPanel.race(text(player, "raceid"))).setHeader("Rasse").setAutoWidth(true);
		grid.addColumn(player -> "0".equals(text(player, "finishrank")) ? "" : text(player, "finishrank")).setHeader("Platz")
				.setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addColumn(player -> text(player, "planets")).setHeader("Planeten").setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addColumn(player -> text(player, "ships")).setHeader("Schiffe").setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addColumn(player -> text(player, "starbases")).setHeader("Starbases").setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
		grid.setAllRowsVisible(true);
		grid.setItems(players);
		return grid;
	}

	/** Gson reads every number as double: 11.0 is shown as 11; empty if there is no value */
	static String text(Map<?, ?> values, String key) {
		Object value = values.get(key);
		if (value instanceof Double number && number == Math.rint(number) && Math.abs(number) < 1e15) {
			return String.valueOf(number.longValue());
		}
		return value == null ? "" : String.valueOf(value);
	}
}

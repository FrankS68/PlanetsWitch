package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.data;
import static de.witchcafe.i18n.Texts.t;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;

import com.vaadin.flow.component.Component;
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

import de.witchcafe.planets.Event;
import de.witchcafe.planets.GameAnalysis;
import de.witchcafe.planets.GameAnalysisService;
import de.witchcafe.planets.GamesService;
import de.witchcafe.planets.PlayerMatrixService;
import de.witchcafe.planets.Score;
import de.witchcafe.planets.SlotOccupancy;
import de.witchcafe.planets.SlotSeries;

/**
 * The details of one game as planets.nu returns them: description, players and all other values,
 * with buttons for the game analyses that exist, the player matrix, events,
 * scores and charts as further tabs. Shown as a tab of {@link AnalysisTabs}.
 */
class GameDetailsPanel extends TabSheet {

	/** shown at the top or of no use */
	private static final Set<String> HIDDEN = Set.of("name", "shortdescription", "description", "password", "lastbackuppath");

	/** keys of the tab titles by the kind of score, in the order of the tabs */
	private static final Map<String, String> CHARTS = new LinkedHashMap<>();
	static {
		CHARTS.put("planets", "gameDetails.chart.planets");
		CHARTS.put("capitalships", "gameDetails.chart.capitalships");
		CHARTS.put("freighters", "gameDetails.chart.freighters");
		CHARTS.put("starbases", "gameDetails.chart.starbases");
	}

	private final String gameId;
	private final GamesService gamesService;
	private final GameAnalysisService analysisService;
	private final Consumer<GameAnalysis> openAnalysis;
	/** gets slot and username */
	private final BiConsumer<Integer, String> openPostmortem;
	/** whether a missing post mortem can be requested */
	private final boolean canRequest;
	/** button for the player analysis of one player */
	private final Function<String, Component> playerButton;
	/** button that creates the player analyses of all these players */
	private final Function<List<String>, Component> allPlayersButton;
	private final VerticalLayout details = new VerticalLayout();

	GameDetailsPanel(String gameId, GamesService gamesService, GameAnalysisService analysisService,
			PlayerMatrixService matrixService, BiConsumer<String, String> openGame, Consumer<GameAnalysis> openAnalysis,
			BiConsumer<Integer, String> openPostmortem, boolean canRequest, Function<String, Component> playerButton,
			Function<List<String>, Component> allPlayersButton) {
		this.gameId = gameId;
		this.gamesService = gamesService;
		this.analysisService = analysisService;
		this.openAnalysis = openAnalysis;
		this.openPostmortem = openPostmortem;
		this.canRequest = canRequest;
		this.playerButton = playerButton;
		this.allPlayersButton = allPlayersButton;
		setWidthFull();
		details.setPadding(false);
		add(t("gameDetails.details"), details);
		PlayerMatrixPanel matrix = new PlayerMatrixPanel(matrixService, openGame);
		Tab matrixTab = add(t("gameDetails.matrix"), matrix);
		matrixTab.setTooltipText(t("gameDetails.matrixHint"));
		LazyPanel<List<Event>> events = new LazyPanel<>(() -> gamesService.getEventsByGameid(gameId), GameEventsView::createEvents);
		LazyPanel<Scores> scores = new LazyPanel<>(() -> new Scores(gamesService.getScoresByGameid(gameId),
				gamesService.getOccupancies(gameId, gamesService.loadGameDetails(gameId))), GameDetailsPanel::createScores);
		Map<Tab, LazyPanel<?>> lazyTabs = new HashMap<>();
		lazyTabs.put(add(t("gameDetails.events"), events), events);
		lazyTabs.put(add(t("gameDetails.scores"), scores), scores);
		CHARTS.forEach((type, title) -> {
			LazyPanel<List<SlotSeries>> chart = new LazyPanel<>(() -> gamesService.getScoreSeries(gameId, type),
					series -> ScoreChartView.createChart(series, type));
			lazyTabs.put(add(t(title), chart), chart);
		});
		// all of them ask planets.nu, the matrix even for the history of every player, so only when it is wanted
		addSelectedChangeListener(event -> {
			if (event.getSelectedTab() == matrixTab && matrix.getComponentCount() == 0) {
				matrix.load(gameId, () -> {
				});
			}
			LazyPanel<?> selected = lazyTabs.get(event.getSelectedTab());
			if (selected != null) {
				selected.loadOnce();
			}
		});
		load();
	}

	private record Scores(List<Score> scores, Map<Integer, List<SlotOccupancy>> occupancies) {
	}

	private static List<Component> createScores(Scores loaded) {
		ScoreGrid grid = new ScoreGrid();
		grid.setScores(loaded.scores(), loaded.occupancies());
		// the tab grows with its content, so the table needs a height of its own
		grid.setHeight("70vh");
		return List.of(grid.createSearchField(), grid);
	}

	/** planets.nu takes some seconds to answer, so it is asked in the background */
	private void load() {
		details.removeAll();
		details.add(new Span(t("common.loading")));
		UI ui = UI.getCurrent();
		PlayerDeepAnalysisPanel.poll(ui, 1);
		new Thread(() -> {
			Map<String, Object> info = null;
			Map<Integer, List<SlotOccupancy>> occupancies = Map.of();
			String error = null;
			try {
				info = gamesService.loadGameDetails(gameId);
				occupancies = gamesService.getOccupancies(gameId, info);
			}
			catch (Exception exc) {
				error = String.valueOf(exc.getMessage());
			}
			Map<String, Object> loaded = info;
			Map<Integer, List<SlotOccupancy>> stays = occupancies;
			String failure = error;
			ui.access(() -> {
				PlayerDeepAnalysisPanel.poll(ui, -1);
				details.removeAll();
				if (failure != null) {
					details.add(new Span(t("common.planetsLoadFailed", failure)), new Button(t("common.retry"), event -> load()),
							createAnalyses());
				}
				else if (loaded == null || !(loaded.get("game") instanceof Map<?, ?> game)) {
					details.add(new Span(t("gameDetails.notAtPlanets", gameId)), createAnalyses());
				}
				else {
					show(game, createRows(maps(loaded.get("players")), stays));
				}
			});
		}, "game-details-" + gameId).start();
	}

	private void show(Map<?, ?> game, List<PlayerRow> players) {
		details.add(new H3(String.format("%s [%s]", text(game, "name"), gameId)));
		details.add(new Span(text(game, "dateended").isEmpty() || !"Finished".equals(text(game, "statusname"))
				? t("gameDetails.status", text(game, "statusname"), text(game, "turn"), text(game, "datecreated"))
				: t("gameDetails.statusEnded", text(game, "statusname"), text(game, "turn"), text(game, "datecreated"),
						text(game, "dateended"))));
		details.add(createAnalyses());
		if (!text(game, "shortdescription").isEmpty()) {
			details.add(new H4(text(game, "shortdescription")));
		}
		// the text comes from the creator of the game
		details.add(new Html("<div>" + Jsoup.clean(text(game, "description"), Safelist.basic()) + "</div>"));

		details.add(new H4(t("common.player")));
		List<String> usernames = usernames(players);
		if (!usernames.isEmpty()) {
			details.add(allPlayersButton.apply(usernames));
		}
		details.add(createPlayers(players, "Finished".equals(text(game, "statusname"))));

		Grid<String> values = new Grid<>();
		values.addColumn(key -> key).setHeader(t("gameDetails.key")).setAutoWidth(true).setFlexGrow(0);
		values.addColumn(key -> text(game, key)).setHeader(t("common.value"));
		values.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES, GridVariant.LUMO_WRAP_CELL_CONTENT);
		values.setAllRowsVisible(true);
		values.setItems(game.keySet().stream().map(String::valueOf)
				.filter(key -> !HIDDEN.contains(key) && !text(game, key).isEmpty()).toList());
		Details all = new Details(t("gameDetails.allValues"), values);
		all.setWidthFull();
		details.add(all);
	}

	private HorizontalLayout createAnalyses() {
		HorizontalLayout row = new HorizontalLayout();
		row.setWrap(true);
		List<GameAnalysis> analyses = analysisService.findByGame(Long.parseLong(gameId));
		if (analyses.isEmpty()) {
			row.add(new Span(t("gameDetails.noAnalysis")));
		}
		analyses.forEach(analysis -> {
			Button button = new Button(t("gameDetails.analysisOf", analysis.username()), event -> openAnalysis.accept(analysis));
			button.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
			button.setTooltipText(analysis.getLabel());
			row.add(button);
		});
		return row;
	}

	private static List<Map<?, ?>> maps(Object list) {
		return list instanceof List<?> entries
				? entries.stream().filter(Map.class::isInstance).<Map<?, ?>>map(Map.class::cast).toList() : List.of();
	}

	/**
	 * One player on one slot; stay is null if nobody played it.
	 *
	 * @param last       the last one on the slot: rank and scores are theirs
	 * @param lastOfName the last stay of this player, who may have come back
	 */
	record PlayerRow(Map<?, ?> slot, SlotOccupancy stay, boolean last, boolean lastOfName) {
	}

	/** the players of each slot one after the other */
	static List<PlayerRow> createRows(List<Map<?, ?>> players, Map<Integer, List<SlotOccupancy>> occupancies) {
		List<PlayerRow> rows = new ArrayList<>();
		for (Map<?, ?> player : players) {
			List<SlotOccupancy> stays = occupancies.getOrDefault(Integer.valueOf(text(player, "id")), List.of()).stream()
					.filter(SlotOccupancy::played).toList();
			if (stays.isEmpty()) {
				rows.add(new PlayerRow(player, null, true, true));
			}
			for (int i = 0; i < stays.size(); i++) {
				SlotOccupancy stay = stays.get(i);
				rows.add(new PlayerRow(player, stay, i == stays.size() - 1, stays.subList(i + 1, stays.size()).stream()
						.noneMatch(later -> later.username().equalsIgnoreCase(stay.username()))));
			}
		}
		return rows;
	}

	/** everybody who played, also replaced and eliminated players, each once */
	static List<String> usernames(List<PlayerRow> rows) {
		return rows.stream().filter(row -> row.stay() != null && row.lastOfName()).map(row -> row.stay().username())
				.filter(username -> !username.isBlank()).distinct().toList();
	}

	private Grid<PlayerRow> createPlayers(List<PlayerRow> rows, boolean finished) {
		Grid<PlayerRow> grid = new Grid<>();
		grid.addColumn(row -> text(row.slot(), "id")).setHeader(t("common.slot")).setAutoWidth(true).setFlexGrow(0);
		grid.addColumn(row -> row.stay() != null ? row.stay().username() : "open".equals(text(row.slot(), "username")) ? t("gameDetails.free")
				: text(row.slot(), "username")).setHeader(t("common.player")).setAutoWidth(true);
		grid.addColumn(row -> row.stay() == null ? "" : row.stay().turns()).setHeader(t("common.turns")).setAutoWidth(true);
		grid.addComponentColumn(row -> row.stay() == null || !row.lastOfName() ? new Span()
				: playerButton.apply(row.stay().username())).setHeader(t("common.playerAnalysis")).setAutoWidth(true);
		if (finished) {
			// the turns of running games are locked
			grid.addComponentColumn(row -> {
				if (row.stay() == null || !row.lastOfName()) {
					return new Span();
				}
				int slot = row.stay().slot();
				String username = row.stay().username();
				boolean exists = analysisService.findPostmortem(Long.parseLong(gameId), slot, username).isPresent();
				if (!exists && !canRequest) {
					return new Span();
				}
				Button button = new Button(exists ? t("gameDetails.view") : t("gameDetails.create"), event -> openPostmortem.accept(slot, username));
				button.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_SMALL);
				button.setAriaLabel(t("gameDetails.postmortemOf", username));
				return button;
			}).setHeader(t("gameDetails.postmortem")).setAutoWidth(true);
		}
		grid.addColumn(row -> PlayerMatrixPanel.race(row.stay() == null ? text(row.slot(), "raceid") : row.stay().raceid()))
				.setHeader(t("common.race")).setAutoWidth(true);
		grid.addColumn(row -> row.stay() == null ? "" : row.stay().end() != null ? data(row.stay().end()) : finished ? t("gameDetails.untilEnd") : t("gameDetails.playing"))
				.setHeader(t("gameDetails.fate")).setAutoWidth(true);
		addScore(grid, t("common.rank"), "finishrank");
		addScore(grid, t("common.planets"), "planets");
		addScore(grid, t("gameDetails.ships"), "ships");
		addScore(grid, t("common.starbases"), "starbases");
		grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
		grid.setAllRowsVisible(true);
		grid.setItems(rows);
		return grid;
	}

	private static void addScore(Grid<PlayerRow> grid, String header, String key) {
		grid.addColumn(row -> !row.last() || "finishrank".equals(key) && "0".equals(text(row.slot(), key)) ? "" : text(row.slot(), key))
				.setHeader(header).setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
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

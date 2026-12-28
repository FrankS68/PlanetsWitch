package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.t;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.NativeButton;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.QueryParameters;

import de.witchcafe.planets.PlayerMatrix;
import de.witchcafe.planets.PlayerMatrix.Participant;
import de.witchcafe.planets.PlayerMatrix.SharedGame;
import de.witchcafe.planets.PlayerMatrixService;

/**
 * The player matrix of one game: which of its players have played together before; selecting a cell
 * lists the shared games, a click on one of them opens its details. Used by {@link PlayerMatrixView} and as tab of {@link GameDetailsPanel}.
 */
class PlayerMatrixPanel extends VerticalLayout {

	/** upper limit of shared games and share of the primary color; the count is always written in the cell */
	private static final int[][] SHADES = { { 0, 0 }, { 1, 15 }, { 2, 30 }, { 4, 45 }, { Integer.MAX_VALUE, 65 } };

	private final PlayerMatrixService matrixService;
	/** gets id and name of the game */
	private final BiConsumer<String, String> openGame;

	PlayerMatrixPanel(PlayerMatrixService matrixService, BiConsumer<String, String> openGame) {
		this.matrixService = matrixService;
		this.openGame = openGame;
		setPadding(false);
	}

	/** loads the matrix in the background; finished runs when it is shown or has failed */
	void load(String id, Runnable finished) {
		UI ui = UI.getCurrent();
		Span status = new Span(t("common.loading"));
		removeAll();
		add(status);
		PlayerDeepAnalysisPanel.poll(ui, 1);
		new Thread(() -> {
			try {
				PlayerMatrix matrix = matrixService.load(id, (done, all) -> ui.access(
						() -> status.setText(t("matrix.progress", done, all))));
				ui.access(() -> {
					PlayerDeepAnalysisPanel.poll(ui, -1);
					removeAll();
					show(matrix);
					finished.run();
				});
			}
			catch (Exception exc) {
				ui.access(() -> {
					PlayerDeepAnalysisPanel.poll(ui, -1);
					status.setText(t("matrix.failed", exc.getMessage()));
					add(new Button(t("common.retry"), event -> load(id, finished)));
					finished.run();
				});
			}
		}, "player-matrix-" + id).start();
	}

	private void show(PlayerMatrix matrix) {
		add(new H3(String.format("%s [%s]", matrix.gameName(), matrix.gameId())));
		if (matrix.participants().size() < 2) {
			add(new Span(t("matrix.tooFew")));
			return;
		}
		add(new Span(t("matrix.explanation")));
		List<String> notes = new ArrayList<>();
		List<String> missing = matrix.participants().stream().filter(player -> !matrix.hasHistory(player))
				.map(Participant::username).toList();
		if (!missing.isEmpty()) {
			notes.add(t("matrix.noHistory", String.join(", ", missing)));
		}
		if (matrix.skippedSlots() > 0) {
			notes.add(t("matrix.skippedSlots",
					matrix.skippedSlots()));
		}
		notes.forEach(note -> add(new Span(note)));

		VerticalLayout details = new VerticalLayout(new H4(t("matrix.clickNumber")));
		details.setPadding(false);
		add(createTable(matrix, details), details);
	}

	private Div createTable(PlayerMatrix matrix, VerticalLayout details) {
		List<Participant> players = matrix.participants();
		Div table = new Div();
		table.getElement().setAttribute("role", "table");
		table.getStyle().set("display", "grid").set("gap", "2px").set("align-items", "stretch")
				.set("grid-template-columns", String.format("max-content repeat(%d, minmax(3.5rem, 6rem))", players.size()));
		Div head = row();
		Div corner = cell("", "columnheader");
		corner.addClassName("matrix-row-name");
		head.add(corner);
		players.forEach(player -> {
			Div name = cell(player.username(), "columnheader");
			// text-overflow has no effect in a flex container
			name.getStyle().set("display", "block").set("text-align", "center").set("overflow", "hidden").set("text-overflow", "ellipsis")
					.set("font-size", "var(--lumo-font-size-s)");
			name.setTitle(label(player));
			head.add(name);
		});
		table.add(head);
		for (Participant a : players) {
			Div row = row();
			Div name = cell(label(a), "rowheader");
			name.addClassName("matrix-row-name");
			name.setTitle(label(a));
			name.getStyle().set("justify-content", "flex-start").set("padding-right", "var(--lumo-space-m)");
			row.add(name);
			for (Participant b : players) {
				Div cell = cell("", "cell");
				if (a.equals(b)) {
					cell.setText("–");
				}
				else if (!matrix.hasHistory(a) || !matrix.hasHistory(b)) {
					cell.setText("?");
				}
				else {
					cell.add(countButton(a, b, matrix.sharedGames(a, b), details));
				}
				row.add(cell);
			}
			table.add(row);
		}
		Div scroller = new Div(table);
		scroller.getStyle().set("overflow-x", "auto").set("max-width", "100%");
		return scroller;
	}

	/** lets the cells take part in the grid of the table */
	private static Div row() {
		Div row = new Div();
		row.getElement().setAttribute("role", "row");
		row.getStyle().set("display", "contents");
		return row;
	}

	private static Div cell(String text, String role) {
		Div cell = new Div();
		cell.setText(text);
		cell.getElement().setAttribute("role", role);
		cell.getStyle().set("display", "flex").set("align-items", "center").set("justify-content", "center")
				.set("white-space", "nowrap").set("min-height", "2rem");
		return cell;
	}

	private Component countButton(Participant a, Participant b, List<SharedGame> games,
			VerticalLayout details) {
		int turns = games.stream().mapToInt(SharedGame::turnsTogether).sum();
		String title = t("matrix.cell", a.username(), b.username(), games.size(), turns);
		NativeButton button = new NativeButton(
				games.isEmpty() ? "·" : String.valueOf(games.size()), event -> showGames(a, b, games, turns, details));
		button.setTitle(title);
		button.setAriaLabel(title);
		button.setEnabled(!games.isEmpty());
		button.getStyle().set("width", "100%").set("height", "100%").set("border", "none").set("font", "inherit")
				.set("border-radius", "var(--lumo-border-radius-s)").set("color", "var(--lumo-body-text-color)")
				.set("cursor", games.isEmpty() ? "default" : "pointer")
				.set("background", String.format("color-mix(in srgb, var(--lumo-primary-color) %d%%, transparent)",
						shade(games.size())));
		return button;
	}

	static int shade(int games) {
		for (int[] step : SHADES) {
			if (games <= step[0]) {
				return step[1];
			}
		}
		throw new IllegalStateException();
	}

	private void showGames(Participant a, Participant b, List<SharedGame> games, int turns, VerticalLayout details) {
		Grid<SharedGame> grid = new Grid<>();
		Map<String, String> winners = new HashMap<>();
		grid.addColumn(game -> game.created() == null ? "" : new SimpleDateFormat("yyyy-MM-dd").format(game.created()))
				.setHeader(t("common.created")).setSortable(true).setAutoWidth(true).setFlexGrow(0);
		grid.addColumn(game -> String.format("%s [%s]", game.name(), game.gameId())).setHeader(t("common.game"))
				.setTooltipGenerator(game -> t("pairs.clickHint")).setAutoWidth(true);
		grid.addColumn(game -> game.finished() ? t("matrix.finished") : t("matrix.notFinished")).setHeader(t("common.status")).setAutoWidth(true);
		grid.addColumn(game -> game.finished() ? winners.getOrDefault(game.gameId(), "…") : "").setHeader(t("matrix.winner")).setAutoWidth(true);
		grid.addColumn(SharedGame::turnsTogether).setHeader(t("matrix.sharedTurns")).setSortable(true).setAutoWidth(true);
		grid.addColumn(game -> race(game.raceA())).setHeader(t("matrix.raceOf", a.username())).setAutoWidth(true);
		grid.addColumn(SharedGame::rankA).setHeader(t("matrix.rankOf", a.username())).setAutoWidth(true);
		grid.addColumn(game -> race(game.raceB())).setHeader(t("matrix.raceOf", b.username())).setAutoWidth(true);
		grid.addColumn(SharedGame::rankB).setHeader(t("matrix.rankOf", b.username())).setAutoWidth(true);
		grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
		grid.setAllRowsVisible(true);
		grid.setItems(games);
		grid.addItemClickListener(event -> openGame.accept(event.getItem().gameId(), event.getItem().name()));
		grid.getStyle().set("cursor", "pointer");
		details.removeAll();
		details.add(new H4(t("matrix.gamesTitle", a.username(), b.username(),
				games.size(), turns)), new HorizontalLayout(graphButton(a), graphButton(b)), grid);
		loadWinners(games, winners, grid);
	}

	/** the histories only tell the ranks of the two players, so every finished game is asked for its winners */
	private void loadWinners(List<SharedGame> games, Map<String, String> winners, Grid<SharedGame> grid) {
		List<String> finished = games.stream().filter(SharedGame::finished).map(SharedGame::gameId).toList();
		if (finished.isEmpty()) {
			return;
		}
		UI ui = UI.getCurrent();
		PlayerDeepAnalysisPanel.poll(ui, 1);
		new Thread(() -> {
			Map<String, String> loaded = new ConcurrentHashMap<>();
			matrixService.loadWinners(finished, (id, names) -> loaded.put(id, names == null ? "?" : String.join(", ", names)));
			try {
				ui.access(() -> {
					PlayerDeepAnalysisPanel.poll(ui, -1);
					winners.putAll(loaded);
					grid.getDataProvider().refreshAll();
					grid.recalculateColumnWidths();
				});
			}
			catch (UIDetachedException exc) {
				// the page was closed, nobody is left to be told
			}
		}, "matrix-winners").start();
	}

	private static Button graphButton(Participant player) {
		Button button = new Button(t("matrix.graphOf", player.username()), event -> UI.getCurrent().navigate("graph",
				QueryParameters.simple(Map.of("player", player.accountid()))));
		button.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_SMALL);
		return button;
	}

	private static String label(Participant player) {
		return player.username() + " – " + race(player.raceid());
	}

	/** "Robotic Imperium (9)", empty if the race is not known at all */
	static String race(String raceid) {
		if (raceid == null) {
			return "";
		}
		int id = raceid.matches("\\d{1,3}") ? Integer.parseInt(raceid) : 0;
		return id > 0 && id < TopOfficerChartView.RACES.length ? String.format("%s (%d)", TopOfficerChartView.RACES[id], id)
				: t("matrix.unknownRace", raceid);
	}
}

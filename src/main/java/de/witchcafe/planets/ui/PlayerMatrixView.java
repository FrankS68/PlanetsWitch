package de.witchcafe.planets.ui;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.NativeButton;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.auth.AnonymousAllowed;

import de.witchcafe.planets.PlayerMatrix;
import de.witchcafe.planets.PlayerMatrix.Participant;
import de.witchcafe.planets.PlayerMatrix.SharedGame;
import de.witchcafe.planets.PlayerMatrixService;

/**
 * Shows for one game which of its players have played together before; selecting a cell lists the
 * shared games. The game can be given in the address, e.g. /playermatrix?game=689819
 * Idea: player-affinity-tool by derblondehans.
 */
@Route("playermatrix")
@PageTitle("Spieler-Matrix")
@AnonymousAllowed
@Menu(order = 0, icon = "vaadin:grid", title = "Spieler-Matrix")
public class PlayerMatrixView extends VerticalLayout implements BeforeEnterObserver {

	/** upper limit of shared games and share of the primary color; the count is always written in the cell */
	private static final int[][] SHADES = { { 0, 0 }, { 1, 15 }, { 2, 30 }, { 4, 45 }, { Integer.MAX_VALUE, 65 } };

	private final PlayerMatrixService matrixService;
	private final TextField gameField = new TextField("Spiel-ID");
	private final Button loadButton = new Button("Matrix laden");
	private final Span status = new Span();
	private final VerticalLayout result = new VerticalLayout();

	PlayerMatrixView(PlayerMatrixService matrixService) {
		this.matrixService = matrixService;
		gameField.setAllowedCharPattern("[0-9]");
		gameField.setPlaceholder("z. B. 689819");
		loadButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
		loadButton.addClickListener(event -> open());
		loadButton.addClickShortcut(Key.ENTER);
		HorizontalLayout form = new HorizontalLayout(gameField, loadButton, status);
		form.setAlignItems(FlexComponent.Alignment.BASELINE);
		result.setPadding(false);
		add(form, new Span("Lädt die Spieler und ihre Historien direkt von planets.nu. Gespeichert wird nichts."), result);
	}

	@Override
	public void beforeEnter(BeforeEnterEvent event) {
		event.getLocation().getQueryParameters().getSingleParameter("game")
				.filter(id -> id.matches("\\d{1,10}")).ifPresent(id -> {
					gameField.setValue(id);
					load(id);
				});
	}

	private void open() {
		String id = gameField.getValue().strip();
		if (!id.matches("\\d{1,10}")) {
			status.setText("Bitte eine Spiel-ID eingeben");
			return;
		}
		UI.getCurrent().getPage().getHistory().replaceState(null, "playermatrix?game=" + id);
		load(id);
	}

	private void load(String id) {
		UI ui = UI.getCurrent();
		loadButton.setEnabled(false);
		result.removeAll();
		status.setText("Lädt …");
		PlayerDeepAnalysisPanel.poll(ui, 1);
		new Thread(() -> {
			try {
				PlayerMatrix matrix = matrixService.load(id, (done, all) -> ui.access(
						() -> status.setText(String.format("%d von %d Historien geladen", done, all))));
				ui.access(() -> {
					finish(ui, "");
					show(matrix);
				});
			}
			catch (Exception exc) {
				ui.access(() -> finish(ui, "Laden fehlgeschlagen: " + exc.getMessage()));
			}
		}, "player-matrix-" + id).start();
	}

	private void finish(UI ui, String text) {
		PlayerDeepAnalysisPanel.poll(ui, -1);
		loadButton.setEnabled(true);
		status.setText(text);
	}

	private void show(PlayerMatrix matrix) {
		result.add(new H3(String.format("%s [%s]", matrix.gameName(), matrix.gameId())));
		if (matrix.participants().size() < 2) {
			result.add(new Span("Weniger als zwei Spieler mit bekanntem Namen, etwa weil das Spiel anonym ist."));
			return;
		}
		result.add(new Span("Zahl der früheren und anderen laufenden Spiele, in denen beide zur selben Zeit dabei waren. "
				+ "Ob sie dort verbündet waren, sagt die Zahl nicht."));
		List<String> notes = new ArrayList<>();
		List<String> missing = matrix.participants().stream().filter(player -> !matrix.hasHistory(player))
				.map(Participant::username).toList();
		if (!missing.isEmpty()) {
			notes.add("Historie nicht ladbar (im Raster „?“): " + String.join(", ", missing));
		}
		if (matrix.skippedSlots() > 0) {
			notes.add(String.format("%d Slots ohne bekannten Spieler fehlen (ausgeschieden, frei oder anonym)",
					matrix.skippedSlots()));
		}
		notes.forEach(note -> result.add(new Span(note)));

		VerticalLayout details = new VerticalLayout(new H4("Zahl anklicken, um die gemeinsamen Spiele zu sehen"));
		details.setPadding(false);
		result.add(createTable(matrix, details), details);
	}

	private Div createTable(PlayerMatrix matrix, VerticalLayout details) {
		List<Participant> players = matrix.participants();
		Div table = new Div();
		table.getElement().setAttribute("role", "table");
		table.getStyle().set("display", "grid").set("gap", "2px").set("align-items", "stretch")
				.set("grid-template-columns", String.format("max-content repeat(%d, minmax(3.5rem, 6rem))", players.size()));
		Div head = row();
		head.add(cell("", "columnheader"));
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
		String title = String.format("%s & %s: %d gemeinsame Spiele, %d Züge", a.username(), b.username(), games.size(), turns);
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
		grid.addColumn(game -> game.created() == null ? "" : new SimpleDateFormat("yyyy-MM-dd").format(game.created()))
				.setHeader("Erstellt").setSortable(true).setAutoWidth(true).setFlexGrow(0);
		grid.addColumn(game -> String.format("%s [%s]", game.name(), game.gameId())).setHeader("Spiel").setAutoWidth(true);
		grid.addColumn(game -> game.finished() ? "beendet" : "nicht beendet").setHeader("Status").setAutoWidth(true);
		grid.addColumn(SharedGame::turnsTogether).setHeader("Gemeinsame Züge").setSortable(true).setAutoWidth(true);
		grid.addColumn(game -> race(game.raceA())).setHeader("Rasse " + a.username()).setAutoWidth(true);
		grid.addColumn(SharedGame::rankA).setHeader("Platz " + a.username()).setAutoWidth(true);
		grid.addColumn(game -> race(game.raceB())).setHeader("Rasse " + b.username()).setAutoWidth(true);
		grid.addColumn(SharedGame::rankB).setHeader("Platz " + b.username()).setAutoWidth(true);
		grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
		grid.setAllRowsVisible(true);
		grid.setItems(games);
		details.removeAll();
		details.add(new H4(String.format("%s & %s – %d gemeinsame Spiele, %d Züge", a.username(), b.username(),
				games.size(), turns)), new HorizontalLayout(graphButton(a), graphButton(b)), grid);
	}

	private static Button graphButton(Participant player) {
		Button button = new Button("Graph " + player.username(), event -> UI.getCurrent().navigate("graph",
				QueryParameters.simple(Map.of("player", player.accountid()))));
		button.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_SMALL);
		return button;
	}

	private static String label(Participant player) {
		return player.username() + " – " + race(player.raceid());
	}

	/** "Robotic Imperium (9)" */
	static String race(String raceid) {
		int id = raceid.matches("\\d{1,3}") ? Integer.parseInt(raceid) : 0;
		return id > 0 && id < TopOfficerChartView.RACES.length ? String.format("%s (%d)", TopOfficerChartView.RACES[id], id)
				: "unbekannt (" + raceid + ")";
	}
}

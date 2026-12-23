package de.witchcafe.planets.ui;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

import org.jfree.chart.ChartFactory;
import org.jfree.chart.JFreeChart;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;
import org.jfree.svg.SVGGraphics2D;
import org.jfree.svg.ViewBox;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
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
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.shared.Registration;

import de.witchcafe.planets.DossierRequestService;
import de.witchcafe.planets.DossierRequestService.Request;
import de.witchcafe.planets.GameAnalysis;
import de.witchcafe.planets.GameAnalysisService;
import de.witchcafe.planets.Postmortem;
import de.witchcafe.planets.Postmortem.Loss;
import de.witchcafe.planets.Postmortem.Opponent;
import de.witchcafe.planets.Postmortem.PlanetChange;
import de.witchcafe.planets.Postmortem.Point;
import de.witchcafe.planets.Postmortem.Scores;
import de.witchcafe.planets.Postmortem.Text;

/**
 * The post mortem of one player in one finished game (tools/postmortem.py): how it went, when it
 * turned, what to do differently, and the numbers behind it. If there is none yet, a button files
 * the request for it. Shown as a tab of {@link AnalysisTabs}.
 */
class PostmortemPanel extends VerticalLayout {

	private static final Map<String, ToDoubleFunction<Point>> METRICS = new LinkedHashMap<>();
	static {
		METRICS.put("Planeten", Point::planets);
		METRICS.put("Kriegsschiffe", Point::warships);
		METRICS.put("Starbases", Point::starbases);
		METRICS.put("Militärwert", Point::military);
	}

	private final long gameId;
	private final int slot;
	private final String username;
	private final GameAnalysisService service;
	private final DossierRequestService requestService;
	private final Consumer<GameAnalysis> openAnalysis;
	/** ends the waiting for the open request, if there is one */
	private Runnable waiting;

	PostmortemPanel(long gameId, int slot, String username, GameAnalysisService service,
			DossierRequestService requestService, Consumer<GameAnalysis> openAnalysis) {
		this.gameId = gameId;
		this.slot = slot;
		this.username = username;
		this.service = service;
		this.requestService = requestService;
		this.openAnalysis = openAnalysis;
	}

	/** also when the user navigates and the tab comes back: show what happened meanwhile */
	@Override
	protected void onAttach(AttachEvent event) {
		refresh();
	}

	@Override
	protected void onDetach(DetachEvent event) {
		stopWaiting();
	}

	private void refresh() {
		stopWaiting();
		removeAll();
		Postmortem post = service.findPostmortem(gameId, slot).orElse(null);
		if (post == null) {
			add(new H3("Post-mortem " + username), new Paragraph(String.format("Für %s gibt es in diesem Spiel noch kein "
					+ "Post-mortem. Es liest alle Züge des Spielers von planets.nu, wertet Kämpfe, Verluste und Wirtschaft aus, "
					+ "und Aletheia schreibt eine Einschätzung dazu. Das dauert ein bis drei Minuten.", username)));
		}
		else {
			showHeader(post);
		}
		add(createRequestRow(post));
		if (post != null) {
			showText(post.text());
			showNumbers(post);
		}
	}

	private HorizontalLayout createRequestRow(Postmortem post) {
		Button start = new Button(post == null ? "Post-mortem erstellen" : post.text() == null ? "Text schreiben lassen" : "Neu erstellen");
		if (post == null || post.text() == null) {
			start.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
		}
		Span state = new Span();
		state.getStyle().set("color", "var(--lumo-secondary-text-color)");
		Runnable showState = () -> {
			Request request = requestService.findPostmortem(gameId, slot).orElse(null);
			start.setEnabled(request == null || !request.isOpen());
			state.setText(request == null || "done".equals(request.state()) ? "" : PlayerDeepAnalysisPanel.describe(request));
		};
		showState.run();
		start.addClickListener(event -> {
			try {
				requestService.requestPostmortem(gameId, slot, username);
				showState.run();
				waitForRequest(showState);
			}
			catch (IOException exc) {
				Notification.show("Auftrag nicht gespeichert: " + exc.getMessage(), 8000, Notification.Position.MIDDLE);
			}
		});
		if (requestService.findPostmortem(gameId, slot).filter(Request::isOpen).isPresent()) {
			waitForRequest(showState);
		}
		HorizontalLayout row = new HorizontalLayout(start);
		service.find(gameId, slot).ifPresent(analysis -> row.add(new Button("Spielanalyse", event -> openAnalysis.accept(analysis))));
		row.add(state);
		row.setAlignItems(FlexComponent.Alignment.BASELINE);
		return row;
	}

	/** follows the open request and shows the post mortem when it is finished */
	private void waitForRequest(Runnable showState) {
		stopWaiting();
		UI ui = UI.getCurrent();
		PlayerDeepAnalysisPanel.poll(ui, 1);
		Registration registration = ui.addPollListener(event -> {
			if (requestService.findPostmortem(gameId, slot).filter(Request::isOpen).isPresent()) {
				showState.run();
			}
			else {
				refresh();
			}
		});
		waiting = () -> {
			registration.remove();
			PlayerDeepAnalysisPanel.poll(ui, -1);
		};
	}

	private void stopWaiting() {
		if (waiting != null) {
			Runnable stop = waiting;
			waiting = null;
			stop.run();
		}
	}

	private void showHeader(Postmortem post) {
		add(new H3(String.format("Post-mortem %s in %s [%d]", post.username(), post.gameName(), post.gameId())));
		add(new Span(String.format("%s · %s · %d Spieler, %d Züge%s · gewonnen: %s", post.race(), post.outcome(), post.players(),
				post.turns(), post.turnJoined() > 1 ? ", eingestiegen in Zug " + post.turnJoined() : "",
				post.winners().isEmpty() ? "unbekannt" : String.join(", ", post.winners()))));
	}

	private void showText(Text text) {
		if (text == null) {
			add(new Paragraph("Die Einschätzung fehlt noch, unten stehen schon die Zahlen."));
			return;
		}
		text.summary().forEach(paragraph -> add(new Paragraph(paragraph)));
		add(new H4("Wendepunkte"));
		UnorderedList points = new UnorderedList();
		text.turningPoints().forEach(point -> {
			Span title = new Span(String.format("Zug %d – %s: ", point.turn(), point.title()));
			title.getStyle().set("font-weight", "600");
			points.add(new ListItem(title, new Span(point.text())));
		});
		add(points);
		addList("Was gut lief", text.strengths());
		addList("Was das Spiel gekostet hat", text.mistakes());
		addList("Fürs nächste Mal", text.lessons());
	}

	private void addList(String title, List<String> entries) {
		if (!entries.isEmpty()) {
			add(new H4(title), new UnorderedList(entries.stream().map(ListItem::new).toArray(ListItem[]::new)));
		}
	}

	private void showNumbers(Postmortem post) {
		add(new H4("Verlauf im Vergleich"));
		Select<String> metric = new Select<>();
		metric.setLabel("Werte");
		metric.setItems(METRICS.keySet());
		VerticalLayout chart = new VerticalLayout();
		chart.setPadding(false);
		metric.addValueChangeListener(event -> {
			chart.removeAll();
			chart.add(new Html(createChartSvg(post, event.getValue())));
		});
		metric.setValue("Planeten");
		add(metric, chart, new Span("Verglichen wird mit den Siegern und den Hauptgegnern."));

		add(new H4("Gegner"), createOpponents(post.opponents()));
		add(new Span(String.format("%d-mal auf Minen gelaufen.", post.mineHits())));
		add(createDetails(String.format("Verlorene Schiffe (%d)", post.losses().size()), createLosses(post.losses())));
		add(createDetails(String.format("Planeten gewonnen (%d) und verloren (%d)",
				post.planetChanges().stream().filter(PlanetChange::won).count(),
				post.planetChanges().stream().filter(change -> !change.won()).count()), createPlanetChanges(post.planetChanges())));
	}

	private static Details createDetails(String title, Grid<?> grid) {
		Details details = new Details(title, grid);
		details.setWidthFull();
		return details;
	}

	static String createChartSvg(Postmortem post, String metric) {
		XYSeriesCollection dataset = new XYSeriesCollection();
		for (Scores player : post.scores()) {
			// the slot is part of the name because a series name must be unique
			XYSeries series = new XYSeries(String.format("%s – %s%s, Slot %d", player.username(), player.race(),
					player.winner() ? ", Sieger" : "", player.slot()));
			player.curve().forEach(point -> series.add(point.turn(), METRICS.get(metric).applyAsDouble(point)));
			dataset.addSeries(series);
		}
		JFreeChart chart = ChartFactory.createXYLineChart(null, "Zug", metric, dataset);
		for (int i = 0; i < dataset.getSeriesCount(); i++) {
			// the analysed player is the first series and stands out
			chart.getXYPlot().getRenderer().setSeriesStroke(i, new java.awt.BasicStroke(i == 0 ? 4f : 1.8f));
		}
		SVGGraphics2D g2 = new SVGGraphics2D(1200, 500);
		chart.draw(g2, new java.awt.Rectangle(1200, 500));
		return String.format("<div style=\"width:100%%;max-width:1200px\">%s</div>",
				g2.getSVGElement(null, false, new ViewBox(0, 0, 1200, 500), null, null));
	}

	private static <T> Grid<T> createGrid(List<T> items) {
		Grid<T> grid = new Grid<>();
		grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
		grid.setAllRowsVisible(true);
		grid.setItems(items);
		return grid;
	}

	private static Grid<Opponent> createOpponents(List<Opponent> opponents) {
		Grid<Opponent> grid = createGrid(opponents);
		grid.addColumn(Opponent::username).setHeader("Spieler").setAutoWidth(true);
		grid.addColumn(Opponent::race).setHeader("Rasse").setAutoWidth(true);
		grid.addColumn(Opponent::firstBattleTurn).setHeader("Erster Kampf (Zug)").setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addColumn(Opponent::battles).setHeader("Kämpfe").setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addColumn(Opponent::shipsLost).setHeader("Schiffe verloren").setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addColumn(Opponent::shipsDestroyed).setHeader("Schiffe zerstört").setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addColumn(Opponent::planetsLost).setHeader("Planeten verloren").setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addColumn(Opponent::planetsWon).setHeader("Planeten erobert").setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		return grid;
	}

	private static Grid<Loss> createLosses(List<Loss> losses) {
		Grid<Loss> grid = createGrid(losses);
		grid.addColumn(Loss::turn).setHeader("Zug").setAutoWidth(true).setFlexGrow(0);
		grid.addColumn(loss -> loss.hull() + (loss.warship() ? "" : " (Frachter)")).setHeader("Schiff").setAutoWidth(true);
		grid.addColumn(Loss::cause).setHeader("Ursache").setAutoWidth(true);
		grid.addColumn(Loss::opponentName).setHeader("Gegner").setAutoWidth(true);
		return grid;
	}

	private record PlanetTurn(int turn, String won, String lost) {
	}

	/** one row per turn: the names of the planets won and lost */
	private static Grid<PlanetTurn> createPlanetChanges(List<PlanetChange> changes) {
		Grid<PlanetTurn> grid = createGrid(changes.stream()
				.collect(Collectors.groupingBy(PlanetChange::turn, LinkedHashMap::new, Collectors.toList())).entrySet().stream()
				.map(entry -> new PlanetTurn(entry.getKey(), names(entry.getValue(), true), names(entry.getValue(), false))).toList());
		grid.addThemeVariants(GridVariant.LUMO_WRAP_CELL_CONTENT);
		grid.addColumn(PlanetTurn::turn).setHeader("Zug").setAutoWidth(true).setFlexGrow(0);
		grid.addColumn(PlanetTurn::won).setHeader("Gewonnen (von)").setFlexGrow(1);
		grid.addColumn(PlanetTurn::lost).setHeader("Verloren (an)").setFlexGrow(1);
		return grid;
	}

	private static String names(List<PlanetChange> changes, boolean won) {
		return changes.stream().filter(change -> change.won() == won)
				.map(change -> change.planet() + (change.opponentName().isEmpty() ? "" : " (" + change.opponentName() + ")"))
				.collect(Collectors.joining(", "));
	}
}

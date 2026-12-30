package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.data;
import static de.witchcafe.i18n.Texts.t;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Component;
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

import de.witchcafe.i18n.TextException;
import de.witchcafe.planets.DossierRequestService;
import de.witchcafe.planets.DossierRequestService.Request;
import de.witchcafe.planets.GameAnalysis;
import de.witchcafe.planets.GameAnalysisService;
import de.witchcafe.planets.Postmortem;
import de.witchcafe.planets.SlotOccupancy;
import de.witchcafe.planets.Postmortem.Loss;
import de.witchcafe.planets.Postmortem.Opponent;
import de.witchcafe.planets.Postmortem.Partnership;
import de.witchcafe.planets.Postmortem.PlanetChange;
import de.witchcafe.planets.Postmortem.Point;
import de.witchcafe.planets.Postmortem.Text;

/**
 * The post mortem of one player in one finished game (tools/postmortem.py): how it went, when it
 * turned, what to do differently, and the numbers behind it. If there is none yet, a button files
 * the request for it. Shown as a tab of {@link AnalysisTabs}.
 */
class PostmortemPanel extends VerticalLayout {

	/** by the keys of their texts */
	private static final Map<String, ToDoubleFunction<Point>> METRICS = new LinkedHashMap<>();
	static {
		METRICS.put("common.planets", Point::planets);
		METRICS.put("common.warships", Point::warships);
		METRICS.put("common.starbases", Point::starbases);
		METRICS.put("postmortem.military", Point::military);
	}

	private final long gameId;
	private final int slot;
	private final String username;
	private final GameAnalysisService service;
	private final DossierRequestService requestService;
	private final boolean canRequest;
	private final PostmortemRequest postmortemRequest;
	private final Consumer<GameAnalysis> openAnalysis;
	/** ends the waiting for the open request, if there is one */
	private Runnable waiting;

	/** files the request for this post mortem */
	interface PostmortemRequest {
		void file() throws IOException;
	}

	PostmortemPanel(long gameId, int slot, String username, GameAnalysisService service,
			DossierRequestService requestService, boolean canRequest,
			PostmortemRequest postmortemRequest, Consumer<GameAnalysis> openAnalysis) {
		this.gameId = gameId;
		this.slot = slot;
		this.username = username;
		this.service = service;
		this.requestService = requestService;
		this.canRequest = canRequest;
		this.postmortemRequest = postmortemRequest;
		this.openAnalysis = openAnalysis;
	}

	/** for lists of players or games: opens the post mortem or offers to create it; empty if there is none and none may be requested */
	static Component createButton(boolean exists, boolean canRequest, String label, Runnable open) {
		if (!exists && !canRequest) {
			return new Span();
		}
		Button button = new Button(exists ? t("gameDetails.view") : t("gameDetails.create"), event -> open.run());
		button.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_SMALL);
		button.setAriaLabel(label);
		return button;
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
		Postmortem post = service.findPostmortem(gameId, slot, username).orElse(null);
		if (post == null) {
			add(new H3(t("postmortem.of", username)), new Paragraph(t(canRequest ? "postmortem.missingRequest" : "postmortem.missing", username)));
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
		Button start = new Button(post == null ? t("postmortem.create") : post.text() == null ? t("postmortem.writeText") : t("postmortem.recreate"));
		if (post == null || post.text() == null) {
			start.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
		}
		Span state = new Span();
		state.getStyle().set("color", "var(--lumo-secondary-text-color)");
		Runnable showState = () -> {
			Request request = requestService.findPostmortem(gameId, slot, username).orElse(null);
			start.setEnabled(request == null || !request.isOpen());
			state.setText(request == null || "done".equals(request.state()) ? "" : PlayerDeepAnalysisPanel.describe(request));
		};
		showState.run();
		start.addClickListener(event -> {
			try {
				postmortemRequest.file();
				showState.run();
				waitForRequest(showState);
			}
			catch (TextException exc) {
				Notification.show(exc.getMessage(), 8000, Notification.Position.MIDDLE);
			}
			catch (IOException exc) {
				Notification.show(t("common.requestNotSaved", exc.getMessage()), 8000, Notification.Position.MIDDLE);
			}
		});
		if (requestService.findPostmortem(gameId, slot, username).filter(Request::isOpen).isPresent()) {
			waitForRequest(showState);
		}
		HorizontalLayout row = new HorizontalLayout();
		if (canRequest) {
			row.add(start);
		}
		service.find(gameId, slot, username).ifPresent(analysis -> row.add(new Button(t("common.gameAnalysis"), event -> openAnalysis.accept(analysis))));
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
			if (requestService.findPostmortem(gameId, slot, username).filter(Request::isOpen).isPresent()) {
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
		add(new H3(t("postmortem.title", post.username(), post.gameName(), post.gameId())));
		String winners = post.winners().isEmpty() ? t("common.unknown") : String.join(", ", post.winners());
		add(new Span(post.turnJoined() > 1
				? t("postmortem.headerJoined", post.race(), data(post.outcome()), post.players(), post.turns(), post.turnJoined(), winners)
				: t("postmortem.header", post.race(), data(post.outcome()), post.players(), post.turns(), winners)));
	}

	private void showText(Text text) {
		if (text == null) {
			add(new Paragraph(t("postmortem.textMissing")));
			return;
		}
		text.summary().forEach(paragraph -> add(new Paragraph(paragraph)));
		addList(t("postmortem.developments"), text.developments());
		if (text.coalitions() != null) {
			add(new H4(t("postmortem.coalitions", data(text.coalitions().verdict()))));
			text.coalitions().text().forEach(paragraph -> add(new Paragraph(paragraph)));
		}
		if (text.opponents() != null && !text.opponents().isEmpty()) {
			add(new H4(t("postmortem.opponentsWork")), new UnorderedList(text.opponents().stream()
					.map(opponent -> createEntry(opponent.username() + ": ", opponent.text())).toArray(ListItem[]::new)));
		}
		add(new H4(t("postmortem.turningPoints")));
		UnorderedList points = new UnorderedList();
		text.turningPoints().forEach(point -> points.add(
				createEntry(t("postmortem.turningPoint", point.turn(), point.title()), point.text())));
		add(points);
		addList(t("postmortem.strengths"), text.strengths());
		addList(t("postmortem.mistakes"), text.mistakes());
		addList(t("postmortem.lessons"), text.lessons());
	}

	private static ListItem createEntry(String title, String text) {
		Span start = new Span(title);
		start.getStyle().set("font-weight", "600");
		return new ListItem(start, new Span(text));
	}

	private void addList(String title, List<String> entries) {
		if (entries != null && !entries.isEmpty()) {
			add(new H4(title), new UnorderedList(entries.stream().map(ListItem::new).toArray(ListItem[]::new)));
		}
	}

	private void showNumbers(Postmortem post) {
		add(new H4(t("postmortem.comparison")));
		Select<String> metric = new Select<>();
		metric.setLabel(t("common.values"));
		metric.setItems(METRICS.keySet());
		metric.setItemLabelGenerator(key -> t(key));
		VerticalLayout chart = new VerticalLayout();
		chart.setPadding(false);
		metric.addValueChangeListener(event -> {
			chart.removeAll();
			chart.add(new Html(createChartSvg(post, event.getValue())));
		});
		metric.setValue("common.planets");
		add(metric, chart, new Span(t("postmortem.comparedWith") + " " + SlotChart.legend()));

		add(new H4(t("postmortem.opponents")), createOpponents(post.opponents()));
		if (post.partnerships() != null) {
			add(new H4(t("postmortem.partnerships")));
			add(post.partnerships().isEmpty() ? new Span(t("postmortem.noPartnerships")) : createPartnerships(post));
		}
		add(new Span(t("postmortem.mineHits", post.mineHits())));
		add(createDetails(t("postmortem.losses", post.losses().size()), createLosses(post.losses())));
		add(createDetails(t("postmortem.planetChanges",
				post.planetChanges().stream().filter(PlanetChange::won).count(),
				post.planetChanges().stream().filter(change -> !change.won()).count()), createPlanetChanges(post.planetChanges())));
	}

	private static Details createDetails(String title, Grid<?> grid) {
		Details details = new Details(title, grid);
		details.setWidthFull();
		return details;
	}

	static String createChartSvg(Postmortem post, String metric) {
		List<SlotChart.Line> lines = post.scores().stream().map(player -> {
			List<SlotOccupancy> stays = player.occupants() == null ? List.of() : player.occupants().stream()
					.map(who -> new SlotOccupancy(player.slot(), "", who.username(), "", who.from(), who.to(), who.end())).toList();
			TreeMap<Integer, Double> values = new TreeMap<>();
			player.curve().forEach(point -> values.put(point.turn(), METRICS.get(metric).applyAsDouble(point)));
			return new SlotChart.Line(t(player.winner() ? "postmortem.winnerLine" : "chart.slotLine", player.slot(), player.race(),
					stays.isEmpty() ? player.username() : SlotOccupancy.describe(stays)), stays, values);
		}).toList();
		// the analysed player is the first line and stands out
		return SlotChart.createSvg(null, t(metric), lines, true);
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
		grid.addColumn(Opponent::username).setHeader(t("common.player")).setAutoWidth(true);
		grid.addColumn(Opponent::race).setHeader(t("common.race")).setAutoWidth(true);
		grid.addColumn(Opponent::firstBattleTurn).setHeader(t("postmortem.firstBattle")).setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addColumn(Opponent::battles).setHeader(t("postmortem.battles")).setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addColumn(Opponent::shipsLost).setHeader(t("postmortem.shipsLost")).setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addColumn(Opponent::shipsDestroyed).setHeader(t("postmortem.shipsDestroyed")).setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addColumn(Opponent::planetsLost).setHeader(t("postmortem.planetsLost")).setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addColumn(Opponent::planetsWon).setHeader(t("postmortem.planetsWon")).setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		return grid;
	}

	private static Grid<Partnership> createPartnerships(Postmortem post) {
		Grid<Partnership> grid = createGrid(post.partnerships());
		grid.addThemeVariants(GridVariant.LUMO_WRAP_CELL_CONTENT);
		grid.addColumn(pair -> String.join(", ", pair.players())).setHeader(t("postmortem.partners")).setFlexGrow(1);
		grid.addColumn(pair -> pair.steps().stream().map(step -> t("postmortem.partnerStep", data(step.level()), step.turn()))
				.collect(Collectors.joining(", "))).setHeader(t("postmortem.partnerLevel")).setFlexGrow(2);
		grid.addColumn(Partnership::end).setHeader(t("postmortem.partnerEnd")).setAutoWidth(true).setFlexGrow(0);
		grid.addColumn(pair -> String.join(", ", pair.attackers())).setHeader(t("postmortem.partnerAttackers", post.username())).setFlexGrow(1);
		return grid;
	}

	private static Grid<Loss> createLosses(List<Loss> losses) {
		Grid<Loss> grid = createGrid(losses);
		grid.addColumn(Loss::turn).setHeader(t("common.turn")).setAutoWidth(true).setFlexGrow(0);
		grid.addColumn(loss -> loss.warship() ? loss.hull() : t("postmortem.freighter", loss.hull())).setHeader(t("postmortem.ship")).setAutoWidth(true);
		grid.addColumn(loss -> data(loss.cause())).setHeader(t("postmortem.cause")).setAutoWidth(true);
		grid.addColumn(Loss::opponentName).setHeader(t("postmortem.opponent")).setAutoWidth(true);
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
		grid.addColumn(PlanetTurn::turn).setHeader(t("common.turn")).setAutoWidth(true).setFlexGrow(0);
		grid.addColumn(PlanetTurn::won).setHeader(t("postmortem.won")).setFlexGrow(1);
		grid.addColumn(PlanetTurn::lost).setHeader(t("postmortem.lost")).setFlexGrow(1);
		return grid;
	}

	private static String names(List<PlanetChange> changes, boolean won) {
		return changes.stream().filter(change -> change.won() == won)
				.map(change -> change.planet() + (change.opponentName().isEmpty() ? "" : " (" + change.opponentName() + ")"))
				.collect(Collectors.joining(", "));
	}
}

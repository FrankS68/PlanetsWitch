package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.data;
import static de.witchcafe.i18n.Texts.t;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

import org.jfree.chart.ChartFactory;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.renderer.xy.XYLineAndShapeRenderer;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;
import org.jfree.svg.SVGGraphics2D;
import org.jfree.svg.ViewBox;

import com.vaadin.flow.component.Html;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.data.renderer.LitRenderer;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.auth.AnonymousAllowed;

import de.witchcafe.base.ui.component.NarrowScreen;
import de.witchcafe.planets.GameAnalysis;
import de.witchcafe.planets.GameAnalysis.Contact;
import de.witchcafe.planets.GameAnalysis.EconomyTurn;
import de.witchcafe.planets.GameAnalysis.Message;
import de.witchcafe.planets.GameAnalysis.ShipBuild;
import de.witchcafe.planets.GameAnalysis.TechChange;
import de.witchcafe.planets.GameAnalysisService;

/**
 * The analysis of a top officer's game archive (tools/game_analysis.py): opening economy, ship
 * builds with equipment and the communication with the other players. Shown as a tab of
 * {@link AnalysisTabs} next to the main view.
 */
class GameAnalysisPanel extends VerticalLayout {

	/** label is the key of a text */
	private record Metric(String label, ToDoubleFunction<EconomyTurn> value) {
	}

	/** by the keys of the texts */
	private static final LinkedHashMap<String, List<Metric>> METRIC_GROUPS = new LinkedHashMap<String, List<Metric>>() {{
		put("gameAnalysis.infrastructure", List.of(
				new Metric("gameAnalysis.mines", EconomyTurn::mines),
				new Metric("gameAnalysis.factories", EconomyTurn::factories),
				new Metric("gameAnalysis.defense", EconomyTurn::defense)));
		put("gameAnalysis.planetsAndShips", List.of(
				new Metric("common.planets", EconomyTurn::planets),
				new Metric("common.warships", EconomyTurn::warships),
				new Metric("common.freighters", EconomyTurn::freighters),
				new Metric("common.starbases", EconomyTurn::starbases)));
		put("gameAnalysis.moneyAndSupplies", List.of(
				new Metric("gameAnalysis.megacredits", EconomyTurn::megacredits),
				new Metric("gameAnalysis.supplies", EconomyTurn::supplies)));
		put("gameAnalysis.minerals", List.of(
				new Metric("gameAnalysis.neutronium", EconomyTurn::neutronium),
				new Metric("gameAnalysis.duranium", EconomyTurn::duranium),
				new Metric("gameAnalysis.tritanium", EconomyTurn::tritanium),
				new Metric("gameAnalysis.molybdenum", EconomyTurn::molybdenum)));
		put("gameAnalysis.colonists", List.of(
				new Metric("gameAnalysis.clans", EconomyTurn::clans)));
	}};

	GameAnalysisPanel(GameAnalysis analysis) {
		setPadding(true);
		show(analysis);
	}

	private void show(GameAnalysis analysis) {
		removeAll();
		if (analysis == null) {
			return;
		}
		add(createSummary(analysis));
		TabSheet tabs = new TabSheet();
		tabs.setWidthFull();
		tabs.add(t("gameAnalysis.economy"), createEconomyTab(analysis));
		tabs.add(t("gameAnalysis.tech"), createTechGrid(analysis.tech()));
		tabs.add(t("gameAnalysis.ships"), createShipsTab(analysis.builds()));
		tabs.add(t("shipTrades.tab"), new ShipTradesTab(analysis.trades()));
		if (analysis.victory() != null) {
			tabs.add(t("victory.tab"), new VictoryScoreTab(analysis.victory(), analysis.slot()));
		}
		tabs.add(t("gameAnalysis.contacts"), createContactGrid(analysis.contacts()));
		tabs.add(t("gameAnalysis.messages"), createMessagesTab(analysis));
		add(tabs);
	}

	private VerticalLayout createSummary(GameAnalysis analysis) {
		GameAnalysis.Milestones milestones = analysis.milestones();
		VerticalLayout summary = new VerticalLayout();
		summary.setPadding(false);
		summary.setSpacing(false);
		summary.add(new H3(analysis.finishRank() != null && analysis.finishRank() > 0
				? t("gameAnalysis.titleRank", analysis.username(), analysis.gameName(), analysis.slot(), analysis.turns(), analysis.finishRank())
				: t("gameAnalysis.title", analysis.username(), analysis.gameName(), analysis.slot(), analysis.turns())));
		summary.add(new Span(milestones.firstWarshipTurn() == null ? t("gameAnalysis.noWarship")
				: t("gameAnalysis.firstWarship",
						milestones.firstWarshipTurn(), milestones.firstWarship(), milestones.freightersBeforeFirstWarship())));
		summary.add(new Span(milestones.firstOwnMessageTurn() == null ? t("gameAnalysis.noMessage")
				: t("gameAnalysis.firstMessage",
						milestones.firstOwnMessageTurn(), milestones.contactsWritten())));
		String opening = milestones.opening().values().stream()
				.map(turn -> t("gameAnalysis.opening",
						turn.turn(), turn.planets(), turn.mines(), turn.factories(), turn.warships()))
				.collect(Collectors.joining(" · "));
		summary.add(new Span(opening));
		return summary;
	}

	private VerticalLayout createEconomyTab(GameAnalysis analysis) {
		Select<String> groupSelect = new Select<>();
		groupSelect.setLabel(t("common.values"));
		groupSelect.setItems(METRIC_GROUPS.keySet());
		groupSelect.setItemLabelGenerator(group -> t(group));
		groupSelect.setValue("gameAnalysis.infrastructure");
		Select<Integer> turnSelect = new Select<>();
		turnSelect.setLabel(t("common.turns"));
		turnSelect.setItems(20, 30, 50, analysis.turns());
		turnSelect.setItemLabelGenerator(turns -> turns == analysis.turns() ? t("common.all") : "1–" + turns);
		turnSelect.setValue(30);
		VerticalLayout chartArea = new VerticalLayout();
		chartArea.setPadding(false);
		Runnable refresh = () -> {
			chartArea.removeAll();
			chartArea.add(new Html(createChartSvg(analysis, groupSelect.getValue(), turnSelect.getValue())));
		};
		groupSelect.addValueChangeListener(event -> refresh.run());
		turnSelect.addValueChangeListener(event -> refresh.run());
		refresh.run();
		VerticalLayout tab = new VerticalLayout(new HorizontalLayout(groupSelect, turnSelect), chartArea);
		tab.setPadding(false);
		return tab;
	}

	private String createChartSvg(GameAnalysis analysis, String group, int maxTurn) {
		XYSeriesCollection dataset = new XYSeriesCollection();
		METRIC_GROUPS.get(group).forEach(metric -> {
			XYSeries series = new XYSeries(t(metric.label()));
			analysis.economy().stream().filter(turn -> turn.turn() <= maxTurn)
					.forEach(turn -> series.add(turn.turn(), metric.value().applyAsDouble(turn)));
			dataset.addSeries(series);
		});
		JFreeChart chart = ChartFactory.createXYLineChart(
				String.format("%s: %s", analysis.username(), t(group)), t("common.turn"), t(group), dataset);
		((XYLineAndShapeRenderer) chart.getXYPlot().getRenderer()).setDefaultShapesVisible(maxTurn <= 50);
		SVGGraphics2D g2 = new SVGGraphics2D(1200, 500);
		ChartLocale.apply(chart);
		chart.draw(g2, new java.awt.Rectangle(1200, 500));
		return String.format("<div class=\"chart\" style=\"width:100%%;max-width:1200px\">%s</div>",
				g2.getSVGElement(null, false, new ViewBox(0, 0, 1200, 500), null, null));
	}

	private Grid<TechChange> createTechGrid(List<TechChange> tech) {
		Grid<TechChange> grid = new Grid<>();
		grid.addColumn(TechChange::turn).setHeader(t("common.turn")).setAutoWidth(true).setFlexGrow(0);
		grid.addColumn(TechChange::planetId).setHeader(t("gameAnalysis.starbase")).setAutoWidth(true);
		grid.addColumn(TechChange::hull).setHeader(t("gameAnalysis.hulls")).setAutoWidth(true);
		grid.addColumn(TechChange::engine).setHeader(t("gameAnalysis.engines")).setAutoWidth(true);
		grid.addColumn(TechChange::beam).setHeader(t("gameAnalysis.beams")).setAutoWidth(true);
		grid.addColumn(TechChange::torpedo).setHeader(t("gameAnalysis.torpedoes")).setAutoWidth(true);
		grid.setItems(tech);
		grid.setHeight("40em");
		return grid;
	}

	private static String weapons(ShipBuild ship) {
		StringBuilder weapons = new StringBuilder();
		if (ship.beams() > 0) {
			weapons.append(ship.beams()).append("× ").append(ship.beam());
		}
		if (ship.launchers() > 0) {
			weapons.append(weapons.isEmpty() ? "" : ", ").append(ship.launchers()).append("× ").append(ship.torpedo());
		}
		if (ship.bays() > 0) {
			weapons.append(weapons.isEmpty() ? "" : ", ").append(t("gameAnalysis.bays", ship.bays()));
		}
		return weapons.toString();
	}

	private record Loadout(String hull, String engine, String weapons, long count, int firstTurn) {
	}

	private VerticalLayout createShipsTab(List<ShipBuild> builds) {
		Checkbox ownOnly = new Checkbox(t("gameAnalysis.ownOnly"), true);
		Checkbox warshipsOnly = new Checkbox(t("gameAnalysis.warshipsOnly"), false);

		Grid<Loadout> loadoutGrid = new Grid<>();
		loadoutGrid.addColumn(Loadout::count).setHeader(t("gameAnalysis.count")).setAutoWidth(true).setFlexGrow(0);
		loadoutGrid.addColumn(Loadout::firstTurn).setHeader(t("gameAnalysis.firstInTurn")).setAutoWidth(true).setFlexGrow(0);
		loadoutGrid.addColumn(Loadout::hull).setHeader(t("gameAnalysis.hull")).setAutoWidth(true);
		loadoutGrid.addColumn(Loadout::engine).setHeader(t("gameAnalysis.engine")).setAutoWidth(true);
		loadoutGrid.addColumn(Loadout::weapons).setHeader(t("gameAnalysis.weapons")).setAutoWidth(true);
		loadoutGrid.setHeight("20em");

		Grid<ShipBuild> buildGrid = new Grid<>();
		buildGrid.addColumn(ShipBuild::turn).setHeader(t("common.turn")).setAutoWidth(true).setFlexGrow(0);
		buildGrid.addColumn(ShipBuild::shipId).setHeader(t("gameAnalysis.shipId")).setAutoWidth(true).setFlexGrow(0);
		buildGrid.addColumn(ship -> data(ship.origin())).setHeader(t("gameAnalysis.origin")).setAutoWidth(true);
		buildGrid.addColumn(ShipBuild::hull).setHeader(t("gameAnalysis.hull")).setAutoWidth(true);
		buildGrid.addColumn(ShipBuild::engine).setHeader(t("gameAnalysis.engine")).setAutoWidth(true);
		buildGrid.addColumn(GameAnalysisPanel::weapons).setHeader(t("gameAnalysis.weapons")).setAutoWidth(true);
		buildGrid.setHeight("30em");

		Runnable refresh = () -> {
			List<ShipBuild> ships = builds.stream()
					.filter(ship -> !ownOnly.getValue() || "gebaut".equals(ship.origin()))
					.filter(ship -> !warshipsOnly.getValue() || ship.warship())
					.toList();
			buildGrid.setItems(ships);
			Map<List<String>, List<ShipBuild>> byLoadout = ships.stream().collect(Collectors.groupingBy(
					ship -> List.of(ship.hull(), ship.engine(), weapons(ship)), LinkedHashMap::new, Collectors.toList()));
			loadoutGrid.setItems(byLoadout.entrySet().stream()
					.map(entry -> new Loadout(entry.getKey().get(0), entry.getKey().get(1), entry.getKey().get(2),
							entry.getValue().size(), entry.getValue().get(0).turn()))
					.sorted((a, b) -> Long.compare(b.count(), a.count()))
					.toList());
		};
		ownOnly.addValueChangeListener(event -> refresh.run());
		warshipsOnly.addValueChangeListener(event -> refresh.run());
		refresh.run();
		VerticalLayout tab = new VerticalLayout(new HorizontalLayout(ownOnly, warshipsOnly),
				new H3(t("gameAnalysis.loadouts")), loadoutGrid, new H3(t("gameAnalysis.allShips")), buildGrid);
		tab.setPadding(false);
		return tab;
	}

	private Grid<Contact> createContactGrid(List<Contact> contacts) {
		Grid<Contact> grid = new Grid<>();
		grid.addColumn(Contact::slot).setHeader(t("common.slot")).setAutoWidth(true).setFlexGrow(0);
		grid.addColumn(Contact::username).setHeader(t("common.player")).setAutoWidth(true);
		grid.addColumn(Contact::race).setHeader(t("common.race")).setAutoWidth(true);
		grid.addColumn(Contact::ambassadorSentTurn).setHeader(t("gameAnalysis.ambassadorSent")).setAutoWidth(true);
		grid.addColumn(Contact::ambassadorReceivedTurn).setHeader(t("gameAnalysis.ambassadorReceived")).setAutoWidth(true);
		grid.addColumn(Contact::firstMessageTurn).setHeader(t("gameAnalysis.firstMessageTurn")).setAutoWidth(true);
		grid.addColumn(Contact::sent).setHeader(t("gameAnalysis.sent")).setAutoWidth(true);
		grid.addColumn(Contact::received).setHeader(t("gameAnalysis.received")).setAutoWidth(true);
		grid.setItems(contacts);
		grid.setAllRowsVisible(true);
		return grid;
	}

	private VerticalLayout createMessagesTab(GameAnalysis analysis) {
		Select<Contact> partnerSelect = new Select<>();
		partnerSelect.setLabel(t("gameAnalysis.partner"));
		partnerSelect.setEmptySelectionAllowed(true);
		partnerSelect.setEmptySelectionCaption(t("common.all"));
		partnerSelect.setItems(analysis.contacts().stream().filter(contact -> contact.sent() + contact.received() > 0).toList());
		partnerSelect.setItemLabelGenerator(contact -> contact == null ? t("common.all")
				: String.format("%s (%s)", contact.username(), contact.race()));

		Grid<Message> grid = new Grid<>();
		Grid.Column<Message> turn = grid.addColumn(Message::turn).setHeader(t("common.turn")).setAutoWidth(true).setFlexGrow(0);
		Grid.Column<Message> direction = grid.addColumn(message -> "out".equals(message.direction()) ? t("gameAnalysis.arrowTo") : t("gameAnalysis.arrowFrom"))
				.setHeader("").setAutoWidth(true).setFlexGrow(0);
		Grid.Column<Message> partner = grid.addColumn(message -> String.join(", ", message.recipients())).setHeader(t("common.player")).setAutoWidth(true).setFlexGrow(0);
		Grid.Column<Message> text = grid.addColumn(Message::text).setHeader(t("gameAnalysis.text")).setFlexGrow(1);
		Grid.Column<Message> combined = grid.addColumn(LitRenderer.<Message>of("""
				<div style="color: var(--lumo-secondary-text-color); font-size: var(--lumo-font-size-s)">${item.head}</div>
				<div style="overflow-wrap: anywhere">${item.text}</div>""")
				.withProperty("head", message -> t("gameAnalysis.messageHead", message.turn(),
						"out".equals(message.direction()) ? t("common.to") : t("common.from"), String.join(", ", message.recipients())))
				.withProperty("text", Message::text)).setHeader(t("gameAnalysis.message")).setFlexGrow(1);
		NarrowScreen.switchColumns(grid, List.of(turn, direction, partner, text), List.of(combined));
		grid.addThemeVariants(GridVariant.LUMO_WRAP_CELL_CONTENT);
		grid.setHeight("40em");
		grid.setItems(analysis.messages());
		partnerSelect.addValueChangeListener(event -> grid.setItems(analysis.messages().stream()
				.filter(message -> event.getValue() == null || Objects.equals(message.slot(), event.getValue().slot())
						|| message.recipients().contains(event.getValue().username()))
				.toList()));
		VerticalLayout tab = new VerticalLayout(partnerSelect, grid);
		tab.setPadding(false);
		return tab;
	}
}

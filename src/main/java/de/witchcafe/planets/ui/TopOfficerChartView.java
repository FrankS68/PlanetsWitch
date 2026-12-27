package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.t;

import de.witchcafe.i18n.Texts;
import de.witchcafe.i18n.TranslatedTitle;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.util.Date;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.List;

import org.jfree.chart.ChartFactory;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.DateAxis;
import org.jfree.chart.plot.XYPlot;
import org.jfree.chart.renderer.xy.XYLineAndShapeRenderer;
import org.jfree.data.time.Day;
import org.jfree.data.time.TimeSeries;
import org.jfree.data.time.TimeSeriesCollection;
import org.jfree.svg.SVGGraphics2D;
import org.jfree.svg.ViewBox;

import com.vaadin.flow.component.Html;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteAlias;
import jakarta.annotation.security.PermitAll;

import de.witchcafe.base.ui.component.NarrowScreen;
import de.witchcafe.planets.Officer;
import de.witchcafe.planets.OfficerRepository;
import de.witchcafe.planets.OfficerSnapshot;
import de.witchcafe.planets.OfficerSnapshotRepository;

@Route("")
// the former address, e.g. used in the reports of the Aletheia agent
@RouteAlias("topofficers")
@PermitAll
@Menu(order = -1, icon = "vaadin:trophy", title = "Top Officers")
public class TopOfficerChartView extends VerticalLayout implements TranslatedTitle {

	/** "Name (ID)" for a race name */
	static String raceLabel(String race) {
		int id = java.util.Arrays.asList(RACES).indexOf(race);
		return id > 0 ? String.format("%s (%d)", race, id) : race;
	}

	static final String[] RACES = {
			"", "Solar Federation", "Lizard Alliance", "Empire of the Birds", "Hordes of Fury",
			"Privateer Bands", "Cyborg", "Crystal Confederation", "Evil Empire",
			"Robotic Imperium", "Rebel Confederation", "Missing Colonies of Man", "Horwasp Plague"
	};

	/** each with a text "topOfficers.metric.*" */
	private static final List<String> METRICS = List.of("rating", "rank", "experience", "tonssunk");

	private final OfficerSnapshotRepository snapshotRepository;
	private final OfficerRepository officerRepository;
	private final AnalysisTabs analysisTabs;
	private final Grid<Officer> officerGrid = new Grid<>();
	private final Select<Integer> raceSelect = new Select<>();
	private final Select<String> metricSelect = new Select<>();
	private final VerticalLayout chartArea = new VerticalLayout();

	TopOfficerChartView(OfficerSnapshotRepository snapshotRepository, OfficerRepository officerRepository,
			AnalysisTabs analysisTabs) {
		this.snapshotRepository = snapshotRepository;
		this.officerRepository = officerRepository;
		this.analysisTabs = analysisTabs;
		createOfficerGrid();

		raceSelect.setLabel(t("common.race"));
		raceSelect.setItems(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);
		raceSelect.setItemLabelGenerator(raceId -> RACES[raceId]);
		raceSelect.setValue(1);
		raceSelect.addValueChangeListener(event -> refresh());

		metricSelect.setLabel(t("common.value"));
		metricSelect.setItems(METRICS);
		metricSelect.setItemLabelGenerator(TopOfficerChartView::metricLabel);
		metricSelect.setValue("rating");
		metricSelect.addValueChangeListener(event -> refresh());

		chartArea.setPadding(false);
		add(new HorizontalLayout(raceSelect, metricSelect), officerGrid, chartArea);
		setSizeFull();
		refresh();
	}

	private void createOfficerGrid() {
		officerGrid.addColumn(Officer::getRank).setHeader(t("topOfficers.metric.rank")).setAutoWidth(true).setFlexGrow(0);
		officerGrid.addColumn(Officer::getUsername).setHeader(t("common.player")).setAutoWidth(true);
		Grid.Column<Officer> level = officerGrid.addColumn(Officer::getLevelname).setHeader(t("topOfficers.level")).setAutoWidth(true);
		officerGrid.addColumn(Officer::getRating).setHeader(t("topOfficers.metric.rating")).setAutoWidth(true);
		Grid.Column<Officer> experience = officerGrid.addColumn(Officer::getExperience).setHeader(t("topOfficers.metric.experience")).setAutoWidth(true);
		Grid.Column<Officer> tonsSunk = officerGrid.addColumn(Officer::getTonssunk).setHeader(t("topOfficers.metric.tonssunk")).setAutoWidth(true);
		officerGrid.addComponentColumn(officer -> {
			Button graph = new Button(t("topOfficers.graph"), VaadinIcon.CLUSTER.create(), event -> getUI().ifPresent(ui ->
					ui.navigate("graph", QueryParameters.simple(Map.of("player", officer.getAccountid())))));
			Button games = new Button(t("common.games"), VaadinIcon.LIST.create(), event -> getUI().ifPresent(ui ->
					ui.navigate("Games", QueryParameters.simple(Map.of(
							"player", officer.getAccountid(), "name", officer.getUsername())))));
			graph.addThemeVariants(ButtonVariant.LUMO_SMALL);
			games.addThemeVariants(ButtonVariant.LUMO_SMALL);
			return new HorizontalLayout(graph, games);
		}).setHeader(t("topOfficers.show")).setAutoWidth(true);
		// stays visible when an open analysis tab makes the grid narrow
		officerGrid.addComponentColumn(officer -> analysisTabs.createPlayerButton(officer.getUsername()))
				.setHeader(t("common.playerAnalysis")).setAutoWidth(true).setFlexGrow(0).setFrozenToEnd(true);
		officerGrid.setAllRowsVisible(true);
		NarrowScreen.hideColumns(officerGrid, List.of(level, experience, tonsSunk));
	}

	/** the officers of the race from the latest leaderboard load (former top officers keep their old rank) */
	private List<Officer> currentOfficers(Integer raceId) {
		List<Officer> officers = officerRepository.findByRaceidOrderByRankAsc(raceId);
		Date latest = officers.stream().map(Officer::getTopOfficerLoaded)
				.filter(java.util.Objects::nonNull).max(Date::compareTo).orElse(null);
		return officers.stream().filter(officer -> latest == null || latest.equals(officer.getTopOfficerLoaded())).toList();
	}

	private void refresh() {
		chartArea.removeAll();
		List<OfficerSnapshot> snapshots;
		try {
			officerGrid.setItems(currentOfficers(raceSelect.getValue()));
			snapshots = snapshotRepository.findByRaceidOrderByDayAsc(raceSelect.getValue());
		}
		catch (Exception exc) {
			System.err.println(String.format("loading top officer snapshots failed: %s", exc.getMessage()));
			officerGrid.setItems(List.of());
			chartArea.add(new Span(t("topOfficers.noDatabase")));
			return;
		}
		if (snapshots.isEmpty()) {
			chartArea.add(new Span(t("topOfficers.noSnapshots")));
			return;
		}
		chartArea.add(new Html(createChartSvg(snapshots, metricSelect.getValue())));
	}

	private String createChartSvg(List<OfficerSnapshot> snapshots, String metric) {
		LinkedHashMap<String, TimeSeries> seriesByOfficer = new LinkedHashMap<String, TimeSeries>();
		snapshots.forEach(snapshot -> {
			TimeSeries series = seriesByOfficer.computeIfAbsent(snapshot.getOfficerId(),
					officerId -> new TimeSeries(snapshot.getUsername()));
			LocalDate day = snapshot.getDay();
			series.addOrUpdate(new Day(day.getDayOfMonth(), day.getMonthValue(), day.getYear()), value(snapshot, metric));
		});
		TimeSeriesCollection dataset = new TimeSeriesCollection();
		seriesByOfficer.values().forEach(dataset::addSeries);

		JFreeChart chart = ChartFactory.createTimeSeriesChart(
				t("topOfficers.chart", RACES[raceSelect.getValue()], metricLabel(metric)),
				t("topOfficers.day"),
				metricLabel(metric),
				dataset);
		XYPlot plot = chart.getXYPlot();
		if ("rank".equals(metric)) {
			// place 1 on top
			plot.getRangeAxis().setInverted(true);
		}
		// markers, so single days are visible before there is a line
		((XYLineAndShapeRenderer) plot.getRenderer()).setDefaultShapesVisible(true);
		((DateAxis) plot.getDomainAxis()).setDateFormatOverride(new SimpleDateFormat(t("format.chartDate"), Texts.locale()));

		SVGGraphics2D g2 = new SVGGraphics2D(1200, 600);
		ChartLocale.apply(chart);
		chart.draw(g2, new java.awt.Rectangle(1200, 600));
		// scale with the page instead of a fixed 1200px
		return String.format("<div class=\"chart\" style=\"width:100%%;max-width:1200px\">%s</div>",
				g2.getSVGElement(null, false, new ViewBox(0, 0, 1200, 600), null, null));
	}

	private static String metricLabel(String metric) {
		return t("topOfficers.metric." + metric);
	}

	private static Number value(OfficerSnapshot snapshot, String metric) {
		switch (metric) {
		case "rank":
			return snapshot.getRank();
		case "experience":
			return snapshot.getExperience();
		case "tonssunk":
			return snapshot.getTonssunk();
		default:
			return snapshot.getRating();
		}
	}
}

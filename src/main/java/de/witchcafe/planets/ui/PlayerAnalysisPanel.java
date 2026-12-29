package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.data;
import static de.witchcafe.i18n.Texts.t;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.jfree.chart.ChartFactory;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.plot.ValueMarker;
import org.jfree.chart.renderer.xy.XYLineAndShapeRenderer;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;
import org.jfree.svg.SVGGraphics2D;
import org.jfree.svg.ViewBox;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Html;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.auth.AnonymousAllowed;

import de.witchcafe.planets.GameAnalysisService;
import de.witchcafe.planets.PlayerAnalysis;
import de.witchcafe.planets.PlayerAnalysis.PlayedGame;
import de.witchcafe.planets.PlayerAnalysis.ScorePoint;

/**
 * The analysis of a player's last finished games (tools/player_analysis.py): outcomes, planet
 * curve against the leader, ships, alliances and Aletheia's assessment. Shown as a tab of
 * {@link AnalysisTabs} next to the main view.
 */
class PlayerAnalysisPanel extends VerticalLayout {

	/** the values of the charts, keys of their texts */
	private static final String PLANETS = "playerAnalysis.chart.planets", SHIPS = "playerAnalysis.chart.ships",
			RANK = "playerAnalysis.chart.rank";

	private record Metric(String label, ToDoubleFunction<ScorePoint> value) {
	}

	/** creates the button for the post mortem of this player in a game */
	private final Function<PlayedGame, Component> postmortemButton;

	PlayerAnalysisPanel(PlayerAnalysis player, Function<PlayedGame, Component> postmortemButton) {
		this.postmortemButton = postmortemButton;
		setPadding(true);
		show(player);
	}

	private void show(PlayerAnalysis player) {
		removeAll();
		if (player == null) {
			return;
		}
		List<PlayedGame> games = player.games();
		String record = games.stream().collect(Collectors.groupingBy(PlayedGame::category, Collectors.counting()))
				.entrySet().stream()
				.map(entry -> t("playerAnalysis.category." + entry.getKey(), entry.getValue()))
				.collect(Collectors.joining(", "));
		String races = games.stream().collect(Collectors.groupingBy(PlayedGame::race, Collectors.counting()))
				.entrySet().stream().map(entry -> entry.getValue() + "× " + entry.getKey())
				.collect(Collectors.joining(", "));
		add(new H3(t("playerAnalysis.title", player.username(), games.size())));
		add(new Span(t("playerAnalysis.summary",
				player.title(), player.totalTurns(), player.turnsMissed(), record, races, player.generated())));
		if (player.assessment() != null && !player.assessment().isEmpty()) {
			add(new H4(t("playerAnalysis.assessment")));
			player.assessment().forEach(paragraph -> add(new Paragraph(paragraph)));
		}
		add(createGameGrid(games));

		Select<PlayedGame> gameSelect = new Select<>();
		gameSelect.setLabel(t("playerAnalysis.course"));
		gameSelect.setItems(games);
		gameSelect.setItemLabelGenerator(PlayedGame::getLabel);
		gameSelect.setWidth("50em");
		VerticalLayout gameArea = new VerticalLayout();
		gameArea.setPadding(false);
		gameSelect.addValueChangeListener(event -> {
			gameArea.removeAll();
			if (event.getValue() != null) {
				gameArea.add(createGameDetails(event.getValue()));
			}
		});
		add(gameSelect, gameArea);
		gameSelect.setValue(games.isEmpty() ? null : games.get(0));
	}

	private static String milestone(PlayedGame game, int turn) {
		ScorePoint point = game.milestones().get(String.valueOf(turn));
		return point == null ? "" : String.format("%d (#%d)", point.planets(), point.planetRank());
	}

	private Grid<PlayedGame> createGameGrid(List<PlayedGame> games) {
		Grid<PlayedGame> grid = new Grid<>();
		grid.addColumn(PlayedGame::dateEnded).setHeader(t("playerAnalysis.end")).setAutoWidth(true).setFlexGrow(0);
		grid.addColumn(game -> String.format("%s [%d]", game.gameName().strip(), game.gameId())).setHeader(t("common.game")).setAutoWidth(true);
		// next to the game: the outcome can be long and would push it out of a narrow tab
		grid.addComponentColumn(postmortemButton::apply).setHeader(t("gameDetails.postmortem")).setAutoWidth(true);
		grid.addColumn(PlayedGame::gameType).setHeader(t("playerAnalysis.type")).setAutoWidth(true);
		grid.addColumn(PlayedGame::race).setHeader(t("common.race")).setAutoWidth(true);
		grid.addColumn(game -> data(game.outcome())).setHeader(t("common.outcome")).setAutoWidth(true);
		grid.addColumn(game -> game.turnJoined() > 1 ? t("playerAnalysis.fromTurn", game.turnJoined()) : "").setHeader(t("playerAnalysis.joined")).setAutoWidth(true);
		grid.addColumn(game -> milestone(game, 10)).setHeader(t("common.turnN", 10)).setAutoWidth(true);
		grid.addColumn(game -> milestone(game, 30)).setHeader(t("common.turnN", 30)).setAutoWidth(true);
		grid.addColumn(game -> milestone(game, 50)).setHeader(t("common.turnN", 50)).setAutoWidth(true);
		grid.addColumn(game -> t("playerAnalysis.inTurn", game.peakPlanets(), game.peakPlanetsTurn())).setHeader(t("playerAnalysis.maxPlanets")).setAutoWidth(true);
		grid.addColumn(PlayedGame::turnsAsPlanetLeader).setHeader(t("playerAnalysis.leaderTurns")).setAutoWidth(true);
		grid.addColumn(game -> String.format("%d (#%s)", game.finalPlanets(), game.finalPlanetRank())).setHeader(t("playerAnalysis.finalPlanets")).setAutoWidth(true);
		grid.addColumn(PlayedGame::turnsMissed).setHeader(t("playerAnalysis.missed")).setAutoWidth(true);
		grid.addThemeVariants(GridVariant.LUMO_COMPACT);
		grid.setItems(games);
		grid.setAllRowsVisible(true);
		return grid;
	}

	private VerticalLayout createGameDetails(PlayedGame game) {
		Select<String> chartSelect = new Select<>();
		chartSelect.setLabel(t("common.values"));
		chartSelect.setItems(PLANETS, SHIPS, RANK);
		chartSelect.setItemLabelGenerator(chart -> t(chart));
		chartSelect.setValue(PLANETS);
		chartSelect.setWidth("16em");
		VerticalLayout chartArea = new VerticalLayout();
		chartArea.setPadding(false);
		Runnable refresh = () -> {
			chartArea.removeAll();
			List<Metric> metrics = switch (chartSelect.getValue()) {
			case SHIPS -> List.of(new Metric(t("common.warships"), ScorePoint::capitalShips),
					new Metric(t("common.freighters"), ScorePoint::freighters), new Metric(t("common.starbases"), ScorePoint::starbases));
			case RANK -> List.of(new Metric(t("playerAnalysis.planetRank"), ScorePoint::planetRank),
					new Metric(t("playerAnalysis.militaryRank"), ScorePoint::militaryRank));
			default -> List.of(new Metric(t("playerAnalysis.ownPlanets"), ScorePoint::planets),
					new Metric(t("playerAnalysis.leaderPlanets"), ScorePoint::leaderPlanets));
			};
			chartArea.add(new Html(createChartSvg(game, chartSelect.getValue(), metrics)));
		};
		chartSelect.addValueChangeListener(event -> refresh.run());
		refresh.run();

		String events = Stream.concat(
				game.alliances().stream().map(alliance -> t(alliance.formed() ? "playerAnalysis.allianceFormed" : "playerAnalysis.allianceEnded",
						alliance.turn(), alliance.partner())),
				game.deaths().stream().map(death -> t("playerAnalysis.death", death.turn(), death.race(),
						death.username())))
				.collect(Collectors.joining(" · "));
		VerticalLayout details = new VerticalLayout(new HorizontalLayout(chartSelect), chartArea,
				new Span(t("playerAnalysis.winners", game.winners().isEmpty() ? "–" : String.join(", ", game.winners()))),
				new Span(events.isEmpty() ? t("playerAnalysis.noEvents") : events));
		details.setPadding(false);
		return details;
	}

	private String createChartSvg(PlayedGame game, String chartKey, List<Metric> metrics) {
		String title = t(chartKey);
		XYSeriesCollection dataset = new XYSeriesCollection();
		metrics.forEach(metric -> {
			XYSeries series = new XYSeries(metric.label());
			game.curve().stream()
					.filter(point -> point.turn() >= game.turnJoined() && point.turn() <= game.lastAliveTurn())
					.forEach(point -> series.add(point.turn(), metric.value().applyAsDouble(point)));
			dataset.addSeries(series);
		});
		JFreeChart chart = ChartFactory.createXYLineChart(
				t("playerAnalysis.chartTitle", game.race(), game.gameName().strip(), title), t("common.turn"), title, dataset);
		((XYLineAndShapeRenderer) chart.getXYPlot().getRenderer()).setDefaultShapesVisible(false);
		if (RANK.equals(chartKey)) {
			chart.getXYPlot().getRangeAxis().setInverted(true);
		}
		game.alliances().forEach(alliance -> chart.getXYPlot().addDomainMarker(new ValueMarker(alliance.turn())));
		SVGGraphics2D g2 = new SVGGraphics2D(1200, 450);
		ChartLocale.apply(chart);
		chart.draw(g2, new java.awt.Rectangle(1200, 450));
		return String.format("<div class=\"chart\" style=\"width:100%%;max-width:1200px\">%s</div>",
				g2.getSVGElement(null, false, new ViewBox(0, 0, 1200, 450), null, null));
	}
}

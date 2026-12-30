package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.t;

import java.util.List;
import java.util.TreeMap;

import com.vaadin.flow.component.Html;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;

import de.witchcafe.planets.GameAnalysis.TitleSpan;
import de.witchcafe.planets.GameAnalysis.VictoryPlayer;
import de.witchcafe.planets.GameAnalysis.VictoryScore;

/** Points of all players in a Victory Score game and who held which title when. */
class VictoryScoreTab extends VerticalLayout {

	/** slot: the analysed player, whose line stands out */
	VictoryScoreTab(VictoryScore victory, int slot) {
		setPadding(false);
		add(new Paragraph(t("victory.rules", victory.needed(), victory.neededTwo(), victory.pointsPerTitle())));
		add(new Html(SlotChart.createSvg(null, t("victory.points"), lines(victory, slot), true)));
		add(new H3(t("victory.players")), createPlayerGrid(victory));
		add(new H3(t("victory.titles")));
		add(victory.titles().isEmpty() ? new Span(t("victory.noTitles")) : createTitleGrid(victory.titles()));
	}

	/** the analysed player first, then by points */
	static List<SlotChart.Line> lines(VictoryScore victory, int slot) {
		return victory.players().stream()
				.sorted((a, b) -> Boolean.compare(b.slot() == slot, a.slot() == slot))
				.map(player -> {
					TreeMap<Integer, Double> values = new TreeMap<>();
					player.curve().forEach(point -> values.put(point.turn(), (double) point.points()));
					return new SlotChart.Line(t("chart.slotLine", player.slot(), player.race(), player.username()), List.of(), values);
				}).toList();
	}

	/** in how many turns a player held a title */
	static int titleTurns(VictoryScore victory, VictoryPlayer player) {
		return victory.titles().stream()
				.filter(title -> title.slot() == player.slot() && title.username().equals(player.username()))
				.mapToInt(title -> title.to() - title.from() + 1).sum();
	}

	private static Grid<VictoryPlayer> createPlayerGrid(VictoryScore victory) {
		Grid<VictoryPlayer> grid = new Grid<>();
		grid.addColumn(VictoryPlayer::username).setHeader(t("common.player")).setAutoWidth(true);
		grid.addColumn(VictoryPlayer::race).setHeader(t("common.race")).setAutoWidth(true);
		grid.addColumn(VictoryPlayer::points).setHeader(t("victory.finalPoints")).setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addColumn(player -> t("victory.peakValue", player.peakPoints(), player.peakTurn())).setHeader(t("victory.peak")).setAutoWidth(true);
		grid.addColumn(player -> titleTurns(victory, player)).setHeader(t("victory.titleTurns")).setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.setAllRowsVisible(true);
		grid.setItems(victory.players());
		return grid;
	}

	private static Grid<TitleSpan> createTitleGrid(List<TitleSpan> titles) {
		Grid<TitleSpan> grid = new Grid<>();
		grid.addColumn(title -> title.from() == title.to() ? String.valueOf(title.from()) : title.from() + "–" + title.to())
				.setHeader(t("common.turns")).setAutoWidth(true).setFlexGrow(0);
		grid.addColumn(TitleSpan::title).setHeader(t("victory.title")).setAutoWidth(true);
		grid.addColumn(TitleSpan::username).setHeader(t("common.player")).setAutoWidth(true);
		grid.addColumn(TitleSpan::race).setHeader(t("common.race")).setAutoWidth(true);
		grid.setAllRowsVisible(true);
		grid.setItems(titles);
		return grid;
	}
}

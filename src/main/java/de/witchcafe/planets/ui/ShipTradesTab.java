package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.data;
import static de.witchcafe.i18n.Texts.t;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;

import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;

import de.witchcafe.planets.GameAnalysis.ShipTrade;

/** Who gave ships to whom: per partner and ship by ship, on request with the captured ones. */
class ShipTradesTab extends VerticalLayout {

	/** what the analysed player gave to one partner and got from them */
	record Partner(String username, String race, long given, long received, int firstTurn, int lastTurn) {
	}

	/** trades is null in files written before 2026-12-30 */
	ShipTradesTab(List<ShipTrade> trades) {
		setPadding(false);
		if (trades == null) {
			add(new Span(t("shipTrades.old")));
			return;
		}
		List<Partner> partners = partners(trades);
		add(new H3(t("shipTrades.partners")));
		if (partners.isEmpty()) {
			add(new Span(t("shipTrades.none")));
		}
		else {
			add(createPartnerGrid(partners));
		}
		if (trades.isEmpty()) {
			return;
		}
		Checkbox captured = new Checkbox(t("shipTrades.withCaptured"), partners.isEmpty());
		Grid<ShipTrade> grid = createTradeGrid();
		Runnable refresh = () -> grid.setItems(trades.stream().filter(trade -> captured.getValue() || trade.given()).toList());
		captured.addValueChangeListener(event -> refresh.run());
		refresh.run();
		add(new H3(t("shipTrades.ships")), captured, grid);
	}

	/** only ships that were handed over, the busiest partner first */
	static List<Partner> partners(List<ShipTrade> trades) {
		return trades.stream().filter(ShipTrade::given)
				.collect(Collectors.groupingBy(trade -> List.of(trade.slot(), trade.username()), LinkedHashMap::new, Collectors.toList()))
				.values().stream()
				.map(found -> new Partner(found.get(0).username(), found.get(0).race(),
						found.stream().filter(trade -> !trade.incoming()).count(), found.stream().filter(ShipTrade::incoming).count(),
						found.get(0).turn(), found.get(found.size() - 1).turn()))
				.sorted(Comparator.comparingLong((Partner partner) -> partner.given() + partner.received()).reversed())
				.toList();
	}

	private static Grid<Partner> createPartnerGrid(List<Partner> partners) {
		Grid<Partner> grid = new Grid<>();
		grid.addColumn(Partner::username).setHeader(t("common.player")).setAutoWidth(true);
		grid.addColumn(Partner::race).setHeader(t("common.race")).setAutoWidth(true);
		grid.addColumn(Partner::given).setHeader(t("shipTrades.given")).setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addColumn(Partner::received).setHeader(t("shipTrades.received")).setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addColumn(partner -> partner.firstTurn() == partner.lastTurn() ? String.valueOf(partner.firstTurn())
				: partner.firstTurn() + "–" + partner.lastTurn()).setHeader(t("common.turns")).setAutoWidth(true);
		grid.setAllRowsVisible(true);
		grid.setItems(partners);
		return grid;
	}

	private static Grid<ShipTrade> createTradeGrid() {
		Grid<ShipTrade> grid = new Grid<>();
		grid.addColumn(ShipTrade::turn).setHeader(t("common.turn")).setAutoWidth(true).setFlexGrow(0);
		grid.addColumn(trade -> t(trade.incoming() ? "shipTrades.from" : "shipTrades.to", trade.username(), trade.race()))
				.setHeader(t("common.player")).setAutoWidth(true);
		grid.addColumn(ShipTrade::hull).setHeader(t("gameAnalysis.hull")).setAutoWidth(true);
		grid.addColumn(ShipTrade::engine).setHeader(t("gameAnalysis.engine")).setAutoWidth(true);
		grid.addColumn(trade -> data(trade.kind())).setHeader(t("shipTrades.kind")).setAutoWidth(true);
		grid.addColumn(ShipTrade::shipId).setHeader(t("gameAnalysis.shipId")).setAutoWidth(true).setFlexGrow(0);
		grid.setHeight("30em");
		return grid;
	}
}

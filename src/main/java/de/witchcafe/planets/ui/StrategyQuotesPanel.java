package de.witchcafe.planets.ui;

import java.util.List;
import java.util.stream.Stream;

import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.data.renderer.LitRenderer;

import de.witchcafe.planets.GameAnalysisService;
import de.witchcafe.planets.PlayerDeepAnalysis;
import de.witchcafe.planets.PlayerDeepAnalysis.StrategyQuote;

/**
 * The tab "Erwähnungen" of the player analysis: the messages of the last games that mention plans
 * and strategies, from the same dossier as {@link PlayerDeepAnalysisPanel}.
 */
class StrategyQuotesPanel extends VerticalLayout {

	private static final String ALL_KEYWORDS = "alle Stichworte";
	private static final String ALL_GAMES = "alle Spiele";

	private final String username;
	private final GameAnalysisService service;
	/** the dossier shown, null if there is none yet */
	private PlayerDeepAnalysis shown;

	StrategyQuotesPanel(String username, GameAnalysisService service) {
		this.username = username;
		this.service = service;
		setPadding(false);
	}

	/** reads the dossier again; filters and scroll position stay if it has not changed */
	void refresh() {
		PlayerDeepAnalysis deep = service.findDeep(username).orElse(null);
		if (deep != null && deep.equals(shown)) {
			return;
		}
		shown = deep;
		removeAll();
		if (deep == null) {
			add(new Paragraph(String.format("Für %s gibt es noch keine Erwähnungen. Sie entstehen zusammen mit dem Dossier "
					+ "im Tab „Vertiefung“.", username)));
		}
		else {
			show(deep);
		}
	}

	private void show(PlayerDeepAnalysis deep) {
		List<StrategyQuote> quotes = deep.strategyQuotes();
		Checkbox ownOnly = new Checkbox("nur eigene Nachrichten");
		Select<String> keyword = new Select<>();
		keyword.setLabel("Stichwort");
		keyword.setItems(Stream.concat(Stream.of(ALL_KEYWORDS),
				quotes.stream().flatMap(quote -> quote.keywords().stream()).distinct().sorted()).toList());
		keyword.setValue(ALL_KEYWORDS);
		Select<String> game = new Select<>();
		game.setLabel("Spiel");
		game.setItems(Stream.concat(Stream.of(ALL_GAMES),
				quotes.stream().map(quote -> String.format("%s [%d]", quote.gameName(), quote.gameId())).distinct()).toList());
		game.setValue(ALL_GAMES);
		Span count = new Span();

		Grid<StrategyQuote> grid = PlayerDeepAnalysisPanel.createGrid();
		grid.setAllRowsVisible(false);
		grid.setHeight("70vh");
		grid.addThemeVariants(GridVariant.LUMO_WRAP_CELL_CONTENT);
		grid.addColumn(quote -> String.format("%s [%d]", quote.gameName(), quote.gameId())).setHeader("Spiel").setAutoWidth(true).setFlexGrow(0);
		grid.addColumn(StrategyQuote::turn).setHeader("Zug").setAutoWidth(true).setFlexGrow(0);
		grid.addColumn(quote -> ("out".equals(quote.direction()) ? "an " : "von ") + String.join(", ", quote.with()))
				.setHeader("Richtung").setWidth("12em").setFlexGrow(0);
		grid.addColumn(quote -> String.join(", ", quote.keywords())).setHeader("Stichworte").setFlexGrow(1);
		// the message itself gets the full width below its row, always open
		grid.setItemDetailsRenderer(LitRenderer.<StrategyQuote>of(
				"<div style=\"padding: 0 var(--lumo-space-m) var(--lumo-space-s); white-space: normal\">${item.text}</div>")
				.withProperty("text", StrategyQuote::text));
		grid.setDetailsVisibleOnClick(false);

		Runnable filter = () -> {
			List<StrategyQuote> matches = quotes.stream()
					.filter(quote -> !ownOnly.getValue() || "out".equals(quote.direction()))
					.filter(quote -> ALL_KEYWORDS.equals(keyword.getValue()) || quote.keywords().contains(keyword.getValue()))
					.filter(quote -> ALL_GAMES.equals(game.getValue())
							|| game.getValue().equals(String.format("%s [%d]", quote.gameName(), quote.gameId())))
					.toList();
			grid.setItems(matches);
			matches.forEach(quote -> grid.setDetailsVisible(quote, true));
			count.setText(String.format("%d angezeigt, %d von %d Fundstellen gespeichert (eigene Nachrichten zuerst)",
					matches.size(), quotes.size(), deep.strategyQuotesTotal()));
		};
		ownOnly.addValueChangeListener(event -> filter.run());
		keyword.addValueChangeListener(event -> filter.run());
		game.addValueChangeListener(event -> filter.run());
		filter.run();

		HorizontalLayout filters = new HorizontalLayout(game, keyword, ownOnly, count);
		filters.setAlignItems(FlexComponent.Alignment.BASELINE);
		add(new H3("Erwähnungen von Plänen und Strategien"), new Span("Nachrichten mit mehreren Stichworten zu Allianzen, Krieg, "
				+ "Grenzen, Handel, Zielen und Plänen – eine Vorauswahl, die Bewertung schreibt Aletheia."), filters, grid);
	}
}

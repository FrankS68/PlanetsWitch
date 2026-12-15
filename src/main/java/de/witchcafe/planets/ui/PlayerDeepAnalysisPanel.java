package de.witchcafe.planets.ui;

import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.data.renderer.LitRenderer;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.shared.Registration;

import de.witchcafe.planets.DeepQuestion;
import de.witchcafe.planets.DeepQuestionService;
import de.witchcafe.planets.DossierRequestService;
import de.witchcafe.planets.DossierRequestService.Request;
import de.witchcafe.planets.GameAnalysis;
import de.witchcafe.planets.GameAnalysisService;
import de.witchcafe.planets.PlayerDeepAnalysis;
import de.witchcafe.planets.PlayerDeepAnalysis.Behaviour;
import de.witchcafe.planets.PlayerDeepAnalysis.DeepGame;
import de.witchcafe.planets.PlayerDeepAnalysis.StrategyQuote;

/**
 * The tab "Vertiefung" of the player analysis (tools/player_deep_analysis.py): how the player
 * communicates and plays in the last games, the messages that mention plans and strategies, and
 * Aletheia's notes. A click on a game opens its game analysis.
 */
class PlayerDeepAnalysisPanel extends VerticalLayout {

	private static final String ALL_KEYWORDS = "alle Stichworte";
	private static final String POLLS = "dossier-polls";

	private final String username;
	private final GameAnalysisService service;
	private final DeepQuestionService questionService;
	private final DossierRequestService requestService;
	private final Consumer<GameAnalysis> openGame;
	/** ends the waiting for the open request, if there is one */
	private Runnable waiting;

	/** openGame opens a game analysis (e.g. as another tab), may be null */
	PlayerDeepAnalysisPanel(String username, GameAnalysisService service, DeepQuestionService questionService,
			DossierRequestService requestService, Consumer<GameAnalysis> openGame) {
		this.username = username;
		this.service = service;
		this.questionService = questionService;
		this.requestService = requestService;
		this.openGame = openGame;
		setPadding(false);
		service.findDeep(username).ifPresentOrElse(this::show, this::showMissing);
	}

	private void showMissing() {
		removeAll();
		add(new Paragraph(String.format("Für %s gibt es noch keine Vertiefung. Sie lädt die eigenen Züge der letzten "
				+ "Spiele von planets.nu (etwa eine Minute) und wertet Nachrichten, Bauten und Wirtschaft aus.", username)));
		add(createRunButton("Vertiefung erzeugen"));
	}

	private Button createRunButton(String label) {
		Button run = new Button(label);
		run.setDisableOnClick(true);
		run.addClickListener(event -> {
			UI ui = UI.getCurrent();
			poll(ui, 1);
			run.setText("Läuft …");
			new Thread(() -> {
				String error = null;
				try {
					// first the overview: it brings the list of finished games
					service.runPlayerAnalysis(username);
					service.runPlayerDeepAnalysis(username);
				}
				catch (Exception exc) {
					error = exc.getMessage();
				}
				String failure = error;
				ui.access(() -> {
					poll(ui, -1);
					if (failure != null) {
						Notification.show("Vertiefung fehlgeschlagen: " + failure, 8000, Notification.Position.MIDDLE);
						run.setText(label);
						run.setEnabled(true);
						return;
					}
					service.findDeep(username).ifPresentOrElse(this::show, this::showMissing);
				});
			}, "deep-analysis-" + username).start();
		});
		return run;
	}

	private void show(PlayerDeepAnalysis deep) {
		removeAll();
		List<DeepGame> games = deep.games();
		HorizontalLayout header = new HorizontalLayout(new H3("Kommunikation und Spielverhalten"),
				new Span(String.format("%d Spiele, Stand %s", games.size(), deep.generated())), createRunButton("Nur Zahlen neu laden"));
		header.setAlignItems(FlexComponent.Alignment.BASELINE);
		add(header, createRequestRow(deep));

		add(new H4("Einschätzung von Aletheia"));
		if (deep.notes() == null || deep.notes().isEmpty()) {
			add(new Span("Noch keine. Aletheia schreibt sie bei ihrem nächsten Lauf für dieses Dossier, zusammen mit "
					+ "den Antworten auf die Fragen."));
		}
		else {
			if (deep.notesDataSince() == null || !deep.notesDataSince().equals(deep.dataSince())) {
				Span outdated = new Span("Veraltet: seitdem sind neue Spiele dazugekommen, Aletheia erneuert sie.");
				outdated.getStyle().set("color", "var(--lumo-warning-text-color, var(--lumo-error-text-color))");
				add(outdated);
			}
			deep.notes().forEach(note -> add(new Paragraph(note)));
		}
		add(createAnswers(deep));

		add(new H4("Kommunikation"));
		add(new Span(summarizeCommunication(games)));
		add(createCommunicationGrid(games));

		add(new H4("Spielverhalten"));
		add(new Span(summarizeBehaviour(games)));
		add(createBehaviourGrid(games));

		add(new H4("Erwähnungen von Plänen und Strategien"));
		add(createQuotes(deep));
	}

	/** button for a run of Aletheia on this dossier alone, with the state of the last request */
	private HorizontalLayout createRequestRow(PlayerDeepAnalysis deep) {
		boolean pending = deep.notes() == null || deep.notes().isEmpty() || !Objects.equals(deep.notesDataSince(), deep.dataSince())
				|| questionService.findAll().stream().filter(question -> question.active() && !question.isAuto())
						.anyMatch(question -> deep.answer(question.id()).filter(deep::isCurrent).isEmpty());
		Span state = new Span();
		state.getStyle().set("color", "var(--lumo-secondary-text-color)");
		Button start = new Button(pending ? "Aletheia jetzt antworten lassen" : "Alle Antworten erneuern");
		start.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
		start.setTooltipText("Holt neue Spiele und lässt Aletheia nur dieses Dossier bearbeiten, dauert ein paar Minuten");
		Runnable showState = () -> {
			Optional<Request> request = requestService.find(username);
			start.setEnabled(request.filter(Request::isOpen).isEmpty());
			state.setText(request.map(PlayerDeepAnalysisPanel::describe).orElse(""));
		};
		showState.run();
		start.addClickListener(event -> {
			try {
				requestService.request(username, !pending);
				showState.run();
				waitForRequest(showState);
			}
			catch (IOException exc) {
				Notification.show("Auftrag nicht gespeichert: " + exc.getMessage(), 8000, Notification.Position.MIDDLE);
			}
		});
		HorizontalLayout row = new HorizontalLayout(start, state);
		row.setAlignItems(FlexComponent.Alignment.BASELINE);
		if (requestService.find(username).filter(Request::isOpen).isPresent()) {
			waitForRequest(showState);
		}
		return row;
	}

	/** follows the open request and shows the dossier again when it is finished */
	private void waitForRequest(Runnable showState) {
		if (waiting != null) {
			waiting.run();
		}
		UI ui = UI.getCurrent();
		poll(ui, 1);
		Registration[] registrations = new Registration[2];
		boolean[] stopped = { false };
		Runnable stop = () -> {
			if (!stopped[0]) {
				stopped[0] = true;
				poll(ui, -1);
				registrations[0].remove();
				registrations[1].remove();
			}
		};
		registrations[0] = ui.addPollListener(event -> {
			if (requestService.find(username).filter(Request::isOpen).isPresent()) {
				showState.run();
				return;
			}
			stop.run();
			service.findDeep(username).ifPresentOrElse(this::show, this::showMissing);
		});
		registrations[1] = ui.addDetachListener(event -> stop.run());
		waiting = stop;
	}

	@Override
	protected void onDetach(DetachEvent event) {
		if (waiting != null) {
			waiting.run();
			waiting = null;
		}
	}

	/** the panel comes back when the user navigates: show what happened meanwhile */
	@Override
	protected void onAttach(AttachEvent event) {
		if (!event.isInitialAttach()) {
			service.findDeep(username).ifPresentOrElse(this::show, this::showMissing);
		}
	}

	private static String describe(Request request) {
		return switch (request.state()) {
		case "waiting" -> String.format("Auftrag von %s wartet, er startet innerhalb einer Minute, sobald kein anderer läuft.",
				time(request.requested()));
		case "running" -> String.format("Aletheia arbeitet seit %s daran …", time(request.started()));
		case "done" -> String.format("Letzter Lauf am %s: %s", time(request.finished()), request.message());
		default -> String.format("Lauf am %s fehlgeschlagen: %s", time(request.finished()), request.message());
		};
	}

	private static String time(String timestamp) {
		return timestamp == null ? "?" : timestamp.replace('T', ' ').substring(0, Math.min(16, timestamp.length()));
	}

	/** several open dossiers can wait at the same time, so the UI polls until the last one is done */
	private static void poll(UI ui, int change) {
		Integer before = (Integer) ComponentUtil.getData(ui, POLLS);
		int polls = Math.max(0, (before == null ? 0 : before) + change);
		ComponentUtil.setData(ui, POLLS, polls);
		ui.setPollInterval(polls > 0 ? 2000 : -1);
	}

	/** Aletheia's answers to the active questions, with a link to the questions page */
	private VerticalLayout createAnswers(PlayerDeepAnalysis deep) {
		HorizontalLayout header = new HorizontalLayout(new H4("Antworten auf die Fragen"),
				new RouterLink("Fragen ansehen und ergänzen", DeepQuestionsView.class));
		header.setAlignItems(FlexComponent.Alignment.BASELINE);
		VerticalLayout layout = new VerticalLayout(header);
		layout.setPadding(false);
		layout.setSpacing(false);
		for (DeepQuestion question : questionService.findAll()) {
			if (question.isAuto() || !question.active()) {
				continue;
			}
			Span title = new Span(question.text());
			title.getStyle().set("font-weight", "600").set("margin-top", "var(--lumo-space-s)");
			layout.add(title);
			layout.add(deep.answer(question.id()).<com.vaadin.flow.component.Component>map(answer -> {
				Paragraph text = new Paragraph(answer.text());
				text.getStyle().set("margin", "0");
				if (!deep.isCurrent(answer)) {
					Span outdated = new Span(String.format("Veraltet (vom %s, seitdem neue Spiele): ", answer.answered()));
					outdated.getStyle().set("color", "var(--lumo-warning-text-color, var(--lumo-error-text-color))");
					text.addComponentAsFirst(outdated);
				}
				return text;
			}).orElseGet(() -> {
				Span open = new Span("Noch offen, Aletheia beantwortet sie bei einem ihrer nächsten Läufe.");
				open.getStyle().set("color", "var(--lumo-secondary-text-color)");
				return open;
			}));
		}
		return layout;
	}

	private static double average(List<DeepGame> games, Function<DeepGame, Number> value) {
		return games.stream().map(value).filter(Objects::nonNull).mapToDouble(Number::doubleValue).average().orElse(Double.NaN);
	}

	private static String summarizeCommunication(List<DeepGame> games) {
		int initiated = games.stream().mapToInt(game -> game.communication().initiated()).sum();
		int written = games.stream().mapToInt(game -> game.communication().contactsWritten()).sum();
		int silent = (int) games.stream().filter(game -> game.communication().sent() == 0).count();
		return String.format("Im Schnitt %.0f eigene und %.0f erhaltene Nachrichten pro Spiel, %.0f Wörter pro Nachricht. "
				+ "Schreibt %.1f von durchschnittlich %.0f Mitspielern persönlich an, bei %d von %d angeschriebenen hat er "
				+ "zuerst geschrieben. Antwortet %.0f %% derer, die ihm schreiben. Erste eigene Nachricht im Schnitt in Zug %.0f.%s",
				average(games, game -> game.communication().sent()), average(games, game -> game.communication().received()),
				average(games, game -> game.communication().wordsPerMessage()),
				average(games, game -> game.communication().contactsWritten()), average(games, game -> game.communication().otherPlayers()),
				initiated, written, 100 * average(games, game -> game.communication().answeredShare()),
				average(games, game -> game.communication().firstOwnMessageTurn()),
				silent > 0 ? String.format(" In %d Spiel(en) hat er gar nicht geschrieben.", silent) : "");
	}

	private static String summarizeBehaviour(List<DeepGame> games) {
		String hulls = games.stream().flatMap(game -> game.behaviour().topHulls().stream())
				.collect(Collectors.groupingBy(hull -> hull.hull(), Collectors.summingInt(hull -> hull.count())))
				.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(4)
				.map(entry -> String.format("%s (%d)", entry.getKey(), entry.getValue())).collect(Collectors.joining(", "));
		return String.format("Erstes Kriegsschiff im Schnitt in Zug %.0f, %.0f Kriegsschiffe und %.0f Frachter gebaut, "
				+ "%.0f Schiffe übernommen pro Spiel. In Zug 30 im Schnitt %.0f Planeten und %.1f Starbases, Steuer in Zug 20 %.0f %%. "
				+ "Meistgebaute Rümpfe: %s.",
				average(games, game -> game.behaviour().firstWarshipTurn()), average(games, game -> game.behaviour().warshipsBuilt()),
				average(games, game -> game.behaviour().freightersBuilt()), average(games, game -> game.behaviour().captured()),
				average(games, game -> game.behaviour().planetsAt30()), average(games, game -> game.behaviour().starbasesAt30()),
				average(games, game -> game.behaviour().taxAt20()), hulls.isEmpty() ? "–" : hulls);
	}

	private static String orDash(Object value) {
		return value == null ? "–" : String.valueOf(value);
	}

	private <T> Grid<T> createGrid() {
		Grid<T> grid = new Grid<>();
		grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
		grid.setAllRowsVisible(true);
		return grid;
	}

	private void addGameColumns(Grid<DeepGame> grid) {
		grid.addColumn(DeepGame::getLabel).setHeader("Spiel").setAutoWidth(true).setFrozen(true);
		grid.addColumn(DeepGame::race).setHeader("Rasse").setAutoWidth(true);
		grid.addColumn(DeepGame::outcome).setHeader("Ergebnis").setAutoWidth(true);
		if (openGame != null) {
			grid.addItemClickListener(event -> service.find(event.getItem().gameId(), event.getItem().slot())
					.ifPresent(openGame));
			grid.getColumns().get(0).setTooltipGenerator(game -> "Klick öffnet die Spielanalyse");
		}
	}

	private Grid<DeepGame> createCommunicationGrid(List<DeepGame> games) {
		Grid<DeepGame> grid = createGrid();
		addGameColumns(grid);
		grid.addColumn(game -> game.communication().sent()).setHeader("Gesendet").setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addColumn(game -> game.communication().received()).setHeader("Erhalten").setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addColumn(game -> String.format("%d / %d", game.communication().contactsWritten(), game.communication().otherPlayers()))
				.setHeader("Angeschrieben").setTooltipGenerator(game -> "persönlich angeschriebene Mitspieler / alle Mitspieler")
				.setAutoWidth(true);
		grid.addColumn(game -> String.format("%d / %d", game.communication().initiated(), game.communication().contactsWritten()))
				.setHeader("Zuerst geschrieben").setAutoWidth(true);
		grid.addColumn(game -> game.communication().answeredShare() == null ? "–"
				: String.format("%.0f %%", 100 * game.communication().answeredShare())).setHeader("Antwortet").setAutoWidth(true);
		grid.addColumn(game -> String.format("%.0f", game.communication().wordsPerMessage())).setHeader("Wörter/Nachricht").setAutoWidth(true);
		grid.addColumn(game -> game.communication().broadcasts()).setHeader("Rundschreiben").setAutoWidth(true);
		grid.addColumn(game -> orDash(game.communication().firstOwnMessageTurn())).setHeader("Erste Nachricht (Zug)").setAutoWidth(true);
		grid.addColumn(game -> game.communication().topRecipients().stream()
				.map(recipient -> String.format("%s (%d)", recipient.username(), recipient.messages()))
				.collect(Collectors.joining(", "))).setHeader("Hauptpartner").setAutoWidth(true);
		grid.setItems(games);
		return grid;
	}

	private Grid<DeepGame> createBehaviourGrid(List<DeepGame> games) {
		Grid<DeepGame> grid = createGrid();
		addGameColumns(grid);
		grid.addColumn(game -> game.behaviour().firstWarshipTurn() == null ? "–"
				: String.format("Zug %d: %s", game.behaviour().firstWarshipTurn(), game.behaviour().firstWarship()))
				.setHeader("Erstes Kriegsschiff").setAutoWidth(true);
		grid.addColumn(game -> game.behaviour().freightersBeforeFirstWarship()).setHeader("Frachter davor").setAutoWidth(true);
		grid.addColumn(game -> String.format("%d / %d", game.behaviour().warshipsBuilt(), game.behaviour().freightersBuilt()))
				.setHeader("Gebaut (Krieg/Fracht)").setAutoWidth(true);
		grid.addColumn(game -> game.behaviour().captured()).setHeader("Übernommen").setAutoWidth(true);
		grid.addColumn(game -> game.behaviour().topHulls().stream()
				.map(hull -> String.format("%s (%d)", hull.hull(), hull.count())).collect(Collectors.joining(", ")))
				.setHeader("Meistgebaute Rümpfe").setAutoWidth(true);
		grid.addColumn(game -> game.behaviour().taxAt20() == null ? "–" : String.format("%.0f %%", game.behaviour().taxAt20()))
				.setHeader("Steuer Zug 20").setAutoWidth(true);
		grid.addColumn(game -> String.format("%s / %s / %s", orDash(game.behaviour().planetsAt30()),
				orDash(game.behaviour().starbasesAt30()), orDash(game.behaviour().factoriesAt30())))
				.setHeader("Zug 30: Planeten / Basen / Fabriken").setAutoWidth(true);
		grid.addColumn(game -> {
			Behaviour behaviour = game.behaviour();
			return String.format("%s / %s / %s / %s", orDash(behaviour.hullTech10Turn()), orDash(behaviour.engineTech10Turn()),
					orDash(behaviour.beamTech10Turn()), orDash(behaviour.torpedoTech10Turn()));
		}).setHeader("Tech 10 in Zug (Rumpf/Antrieb/Strahl/Torpedo)").setAutoWidth(true);
		grid.setItems(games);
		return grid;
	}

	private VerticalLayout createQuotes(PlayerDeepAnalysis deep) {
		List<StrategyQuote> quotes = deep.strategyQuotes();
		Checkbox ownOnly = new Checkbox("nur eigene Nachrichten");
		Select<String> keyword = new Select<>();
		keyword.setLabel("Stichwort");
		keyword.setItems(java.util.stream.Stream.concat(java.util.stream.Stream.of(ALL_KEYWORDS),
				quotes.stream().flatMap(quote -> quote.keywords().stream()).distinct().sorted()).toList());
		keyword.setValue(ALL_KEYWORDS);
		Select<String> game = new Select<>();
		game.setLabel("Spiel");
		game.setItems(java.util.stream.Stream.concat(java.util.stream.Stream.of("alle Spiele"),
				quotes.stream().map(quote -> String.format("%s [%d]", quote.gameName(), quote.gameId())).distinct()).toList());
		game.setValue("alle Spiele");
		Span count = new Span();

		Grid<StrategyQuote> grid = createGrid();
		grid.setAllRowsVisible(false);
		grid.setHeight("40em");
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
			List<StrategyQuote> shown = quotes.stream()
					.filter(quote -> !ownOnly.getValue() || "out".equals(quote.direction()))
					.filter(quote -> ALL_KEYWORDS.equals(keyword.getValue()) || quote.keywords().contains(keyword.getValue()))
					.filter(quote -> "alle Spiele".equals(game.getValue())
							|| game.getValue().equals(String.format("%s [%d]", quote.gameName(), quote.gameId())))
					.toList();
			grid.setItems(shown);
			shown.forEach(quote -> grid.setDetailsVisible(quote, true));
			count.setText(String.format("%d angezeigt, %d von %d Fundstellen gespeichert (eigene Nachrichten zuerst)",
					shown.size(), quotes.size(), deep.strategyQuotesTotal()));
		};
		ownOnly.addValueChangeListener(event -> filter.run());
		keyword.addValueChangeListener(event -> filter.run());
		game.addValueChangeListener(event -> filter.run());
		filter.run();

		HorizontalLayout filters = new HorizontalLayout(game, keyword, ownOnly, count);
		filters.setAlignItems(FlexComponent.Alignment.BASELINE);
		VerticalLayout layout = new VerticalLayout(new Span("Nachrichten mit mehreren Stichworten zu Allianzen, Krieg, "
				+ "Grenzen, Handel, Zielen und Plänen – eine Vorauswahl, die Bewertung schreibt Aletheia."), filters, grid);
		layout.setPadding(false);
		return layout;
	}
}

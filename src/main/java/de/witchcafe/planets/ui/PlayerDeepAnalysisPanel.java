package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.data;
import static de.witchcafe.i18n.Texts.t;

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
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.shared.Registration;

import de.witchcafe.base.ui.component.NarrowScreen;
import de.witchcafe.planets.DeepQuestion;
import de.witchcafe.planets.DeepQuestionService;
import de.witchcafe.account.AiGrantService;
import de.witchcafe.i18n.TextException;
import de.witchcafe.planets.DossierRequestService;
import de.witchcafe.planets.DossierRequestService.Request;
import de.witchcafe.planets.GameAnalysis;
import de.witchcafe.planets.GameAnalysisService;
import de.witchcafe.planets.PlayerDeepAnalysis;
import de.witchcafe.planets.PlayerDeepAnalysis.Behaviour;
import de.witchcafe.planets.PlayerDeepAnalysis.DeepGame;

/**
 * The tab "Vertiefung" of the player analysis (tools/player_deep_analysis.py): how the player
 * communicates and plays in the last games, and Aletheia's notes. A click on a game opens its game
 * analysis. The messages are in {@link DialoguePanel}.
 */
class PlayerDeepAnalysisPanel extends VerticalLayout {

	private static final String POLLS = "dossier-polls";

	private final String username;
	private final GameAnalysisService service;
	private final DeepQuestionService questionService;
	private final DossierRequestService requestService;
	private final AiGrantService.Access access;
	private final boolean admin;
	private final Consumer<GameAnalysis> openGame;
	/** ends the waiting for the open request, if there is one */
	private Runnable waiting;

	/** openGame opens a game analysis (e.g. as another tab), may be null */
	PlayerDeepAnalysisPanel(String username, GameAnalysisService service, DeepQuestionService questionService,
			DossierRequestService requestService, AiGrantService.Access access, boolean admin, Consumer<GameAnalysis> openGame) {
		this.username = username;
		this.service = service;
		this.questionService = questionService;
		this.requestService = requestService;
		this.access = access;
		this.admin = admin;
		this.openGame = openGame;
		setPadding(false);
		service.findDeep(username).ifPresentOrElse(this::show, this::showMissing);
	}

	private void showMissing() {
		removeAll();
		add(new Paragraph(t("deep.missing", username)));
		add(createRunButton(t("deep.create")));
	}

	private Button createRunButton(String label) {
		Button run = new Button(label);
		run.setDisableOnClick(true);
		run.addClickListener(event -> {
			UI ui = UI.getCurrent();
			poll(ui, 1);
			run.setText(t("common.running"));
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
						Notification.show(t("deep.failed", failure), 8000, Notification.Position.MIDDLE);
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
		HorizontalLayout header = new HorizontalLayout(new H3(t("deep.title")),
				new Span(t("deep.asOf", games.size(), deep.generated())), createRunButton(t("deep.reload")));
		header.setAlignItems(FlexComponent.Alignment.BASELINE);
		add(header);
		if (access.mayRequest()) {
			add(createRequestRow(deep));
		}

		add(new H4(t("deep.assessment")));
		if (deep.notes() == null || deep.notes().isEmpty()) {
			add(new Span(t("deep.noAssessment")));
		}
		else {
			if (deep.notesDataSince() == null || !deep.notesDataSince().equals(deep.dataSince())) {
				Span outdated = new Span(t("deep.outdated"));
				outdated.getStyle().set("color", "var(--lumo-warning-text-color, var(--lumo-error-text-color))");
				add(outdated);
			}
			deep.notes().forEach(note -> add(new Paragraph(note)));
		}
		add(createAnswers(deep));

		add(new H4(t("deep.communication")));
		add(new Span(summarizeCommunication(games)));
		add(createCommunicationGrid(games));

		add(new H4(t("deep.behaviour")));
		add(new Span(summarizeBehaviour(games)));
		add(createBehaviourGrid(games));
	}

	/** button for a run of Aletheia on this dossier alone, with the state of the last request */
	private HorizontalLayout createRequestRow(PlayerDeepAnalysis deep) {
		boolean pending = deep.notes() == null || deep.notes().isEmpty() || !Objects.equals(deep.notesDataSince(), deep.dataSince())
				|| questionService.findAll().stream().filter(question -> question.active() && !question.isAuto())
						.anyMatch(question -> deep.answer(question.id()).filter(deep::isCurrent).isEmpty());
		Span state = new Span();
		state.getStyle().set("color", "var(--lumo-secondary-text-color)");
		Button start = new Button(pending ? t("deep.askNow") : t("deep.renewAll"));
		start.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
		start.setTooltipText(t("deep.askHint"));
		Runnable showState = () -> {
			Optional<Request> request = requestService.find(username);
			start.setEnabled(request.filter(Request::isOpen).isEmpty());
			state.setText(request.map(PlayerDeepAnalysisPanel::describe).orElse(""));
		};
		showState.run();
		start.addClickListener(event -> {
			try {
				access.requestDossier(username, !pending);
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

	static String describe(Request request) {
		return switch (request.state()) {
		case "waiting" -> t("deep.request.waiting",
				time(request.requested()));
		case "running" -> t("deep.request.running", time(request.started()));
		case "done" -> t("deep.request.done", time(request.finished()), data(request.message()));
		default -> t("deep.request.failed", time(request.finished()), data(request.message()));
		};
	}

	private static String time(String timestamp) {
		return timestamp == null ? "?" : timestamp.replace('T', ' ').substring(0, Math.min(16, timestamp.length()));
	}

	/** several open dossiers can wait at the same time, so the UI polls until the last one is done */
	static void poll(UI ui, int change) {
		Integer before = (Integer) ComponentUtil.getData(ui, POLLS);
		int polls = Math.max(0, (before == null ? 0 : before) + change);
		ComponentUtil.setData(ui, POLLS, polls);
		ui.setPollInterval(polls > 0 ? 2000 : -1);
	}

	/** Aletheia's answers to the active questions, for admins with a link to the questions page */
	private VerticalLayout createAnswers(PlayerDeepAnalysis deep) {
		HorizontalLayout header = new HorizontalLayout(new H4(t("deep.answers")));
		if (admin) {
			header.add(new RouterLink(t("deep.editQuestions"), DeepQuestionsView.class));
		}
		header.setAlignItems(FlexComponent.Alignment.BASELINE);
		VerticalLayout layout = new VerticalLayout(header);
		layout.setPadding(false);
		layout.setSpacing(false);
		for (DeepQuestion question : questionService.findAll()) {
			if (question.isAuto() || !question.active()) {
				continue;
			}
			Span title = new Span(data(question.text()));
			title.getStyle().set("font-weight", "600").set("margin-top", "var(--lumo-space-s)");
			layout.add(title);
			layout.add(deep.answer(question.id()).<com.vaadin.flow.component.Component>map(answer -> {
				Paragraph text = new Paragraph(answer.text());
				text.getStyle().set("margin", "0");
				if (!deep.isCurrent(answer)) {
					Span outdated = new Span(t("deep.outdatedAnswer", answer.answered()));
					outdated.getStyle().set("color", "var(--lumo-warning-text-color, var(--lumo-error-text-color))");
					text.addComponentAsFirst(outdated);
				}
				return text;
			}).orElseGet(() -> {
				Span open = new Span(t("deep.unanswered"));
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
		return t("deep.communicationSummary",
				average(games, game -> game.communication().sent()), average(games, game -> game.communication().received()),
				average(games, game -> game.communication().wordsPerMessage()),
				average(games, game -> game.communication().contactsWritten()), average(games, game -> game.communication().otherPlayers()),
				initiated, written, 100 * average(games, game -> game.communication().answeredShare()),
				average(games, game -> game.communication().firstOwnMessageTurn()))
				+ (silent > 0 ? t("deep.silentGames", silent) : "");
	}

	private static String summarizeBehaviour(List<DeepGame> games) {
		String hulls = games.stream().flatMap(game -> game.behaviour().topHulls().stream())
				.collect(Collectors.groupingBy(hull -> hull.hull(), Collectors.summingInt(hull -> hull.count())))
				.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(4)
				.map(entry -> String.format("%s (%d)", entry.getKey(), entry.getValue())).collect(Collectors.joining(", "));
		return t("deep.behaviourSummary",
				average(games, game -> game.behaviour().firstWarshipTurn()), average(games, game -> game.behaviour().warshipsBuilt()),
				average(games, game -> game.behaviour().freightersBuilt()), average(games, game -> game.behaviour().captured()),
				average(games, game -> game.behaviour().planetsAt30()), average(games, game -> game.behaviour().starbasesAt30()),
				average(games, game -> game.behaviour().taxAt20()), hulls.isEmpty() ? "–" : hulls);
	}

	private static String orDash(Object value) {
		return value == null ? "–" : String.valueOf(value);
	}

	static <T> Grid<T> createGrid() {
		Grid<T> grid = new Grid<>();
		grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
		grid.setAllRowsVisible(true);
		return grid;
	}

	private void addGameColumns(Grid<DeepGame> grid) {
		Grid.Column<DeepGame> label = grid.addColumn(DeepGame::getLabel).setHeader(t("common.game")).setAutoWidth(true);
		// in a narrow window the frozen column would leave no room for the others
		NarrowScreen.observe(grid, narrow -> label.setFrozen(!narrow));
		grid.addColumn(DeepGame::race).setHeader(t("common.race")).setAutoWidth(true);
		grid.addColumn(game -> data(game.outcome())).setHeader(t("common.outcome")).setAutoWidth(true);
		if (openGame != null) {
			grid.addItemClickListener(event -> service.find(event.getItem().gameId(), event.getItem().slot(), username)
					.ifPresent(openGame));
			grid.getColumns().get(0).setTooltipGenerator(game -> t("deep.openGame"));
		}
	}

	private Grid<DeepGame> createCommunicationGrid(List<DeepGame> games) {
		Grid<DeepGame> grid = createGrid();
		addGameColumns(grid);
		grid.addColumn(game -> game.communication().sent()).setHeader(t("deep.sent")).setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addColumn(game -> game.communication().received()).setHeader(t("deep.received")).setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
		grid.addColumn(game -> String.format("%d / %d", game.communication().contactsWritten(), game.communication().otherPlayers()))
				.setHeader(t("deep.contacted")).setTooltipGenerator(game -> t("deep.contactedHint"))
				.setAutoWidth(true);
		grid.addColumn(game -> String.format("%d / %d", game.communication().initiated(), game.communication().contactsWritten()))
				.setHeader(t("deep.initiated")).setAutoWidth(true);
		grid.addColumn(game -> game.communication().answeredShare() == null ? "–"
				: String.format("%.0f %%", 100 * game.communication().answeredShare())).setHeader(t("deep.answered")).setAutoWidth(true);
		grid.addColumn(game -> String.format("%.0f", game.communication().wordsPerMessage())).setHeader(t("deep.words")).setAutoWidth(true);
		grid.addColumn(game -> game.communication().broadcasts()).setHeader(t("deep.broadcasts")).setAutoWidth(true);
		grid.addColumn(game -> orDash(game.communication().firstOwnMessageTurn())).setHeader(t("deep.firstMessage")).setAutoWidth(true);
		grid.addColumn(game -> game.communication().topRecipients().stream()
				.map(recipient -> String.format("%s (%d)", recipient.username(), recipient.messages()))
				.collect(Collectors.joining(", "))).setHeader(t("deep.mainPartners")).setAutoWidth(true);
		grid.setItems(games);
		return grid;
	}

	private Grid<DeepGame> createBehaviourGrid(List<DeepGame> games) {
		Grid<DeepGame> grid = createGrid();
		addGameColumns(grid);
		grid.addColumn(game -> game.behaviour().firstWarshipTurn() == null ? "–"
				: t("deep.warshipInTurn", game.behaviour().firstWarshipTurn(), game.behaviour().firstWarship()))
				.setHeader(t("deep.firstWarship")).setAutoWidth(true);
		grid.addColumn(game -> game.behaviour().freightersBeforeFirstWarship()).setHeader(t("deep.freightersBefore")).setAutoWidth(true);
		grid.addColumn(game -> String.format("%d / %d", game.behaviour().warshipsBuilt(), game.behaviour().freightersBuilt()))
				.setHeader(t("deep.built")).setAutoWidth(true);
		grid.addColumn(game -> game.behaviour().captured()).setHeader(t("deep.captured")).setAutoWidth(true);
		grid.addColumn(game -> game.behaviour().topHulls().stream()
				.map(hull -> String.format("%s (%d)", hull.hull(), hull.count())).collect(Collectors.joining(", ")))
				.setHeader(t("deep.topHulls")).setAutoWidth(true);
		grid.addColumn(game -> game.behaviour().taxAt20() == null ? "–" : String.format("%.0f %%", game.behaviour().taxAt20()))
				.setHeader(t("deep.tax")).setAutoWidth(true);
		grid.addColumn(game -> String.format("%s / %s / %s", orDash(game.behaviour().planetsAt30()),
				orDash(game.behaviour().starbasesAt30()), orDash(game.behaviour().factoriesAt30())))
				.setHeader(t("deep.turn30")).setAutoWidth(true);
		grid.addColumn(game -> {
			Behaviour behaviour = game.behaviour();
			return String.format("%s / %s / %s / %s", orDash(behaviour.hullTech10Turn()), orDash(behaviour.engineTech10Turn()),
					orDash(behaviour.beamTech10Turn()), orDash(behaviour.torpedoTech10Turn()));
		}).setHeader(t("deep.tech10")).setAutoWidth(true);
		grid.setItems(games);
		return grid;
	}
}

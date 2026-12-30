package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.t;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.Scroller;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.server.Command;
import com.vaadin.flow.spring.annotation.SpringComponent;
import com.vaadin.flow.spring.annotation.UIScope;
import com.vaadin.flow.spring.security.AuthenticationContext;

import de.witchcafe.account.PostmortemGrantService;
import de.witchcafe.auth.AppRoles;
import de.witchcafe.auth.CurrentUser;
import de.witchcafe.planets.GameAnalysis;
import de.witchcafe.planets.DeepQuestionService;
import de.witchcafe.planets.DossierRequestService;
import de.witchcafe.planets.GameAnalysisService;
import de.witchcafe.planets.GamesService;
import de.witchcafe.planets.PlayerAnalysis;
import de.witchcafe.planets.PlayerMatrixService;

/**
 * The player analyses, game details and game analyses opened so far, shown as tabs to the right of the main view
 * (see MainLayout). A tab stays open while the user navigates and is only closed by its X.
 */
@SpringComponent
@UIScope
public class AnalysisTabs extends TabSheet {

	/** open tabs by key, e.g. "player:konstantin" or "game:633782:7" */
	private final Map<String, Tab> tabs = new LinkedHashMap<>();
	/** players (lower case) whose analysis is being created */
	private final Set<String> running = new HashSet<>();
	private Runnable onChange = () -> {
	};
	private Runnable onOpen = () -> {
	};

	private final GameAnalysisService analysisService;
	private final DeepQuestionService questionService;
	private final DossierRequestService requestService;
	private final GamesService gamesService;
	private final PlayerMatrixService matrixService;
	private final AuthenticationContext authenticationContext;
	private final PostmortemGrantService postmortemGrants;
	private final CurrentUser currentUser;

	AnalysisTabs(GameAnalysisService analysisService, DeepQuestionService questionService,
			DossierRequestService requestService, GamesService gamesService, PlayerMatrixService matrixService,
			AuthenticationContext authenticationContext, PostmortemGrantService postmortemGrants, CurrentUser currentUser) {
		this.analysisService = analysisService;
		this.questionService = questionService;
		this.requestService = requestService;
		this.gamesService = gamesService;
		this.matrixService = matrixService;
		this.authenticationContext = authenticationContext;
		this.postmortemGrants = postmortemGrants;
		this.currentUser = currentUser;
		setSizeFull();
	}

	/** called when the first tab opens or the last one closes */
	public void setOnChange(Runnable onChange) {
		this.onChange = onChange;
	}

	/** called whenever a tab is opened or selected again by a button or link */
	public void setOnOpen(Runnable onOpen) {
		this.onOpen = onOpen;
	}

	public boolean hasTabs() {
		return !tabs.isEmpty();
	}

	public void open(PlayerAnalysis player) {
		open("player:" + player.username().toLowerCase(), player.username(), t("tabs.playerAnalysisOf", player.username()),
				() -> createPlayerContent(player));
	}

	/**
	 * Button for lists of players: opens the player's analysis as tab. If there is none yet, it is
	 * created first, which takes some seconds (last finished games from api.planets.nu).
	 */
	Button createPlayerButton(String username) {
		String label = t("tabs.analysis");
		Button button = new Button(label, VaadinIcon.USER_CARD.create());
		button.addThemeVariants(ButtonVariant.LUMO_SMALL);
		button.setTooltipText(t("tabs.playerAnalysisOf", username));
		button.setEnabled(username != null && !username.isBlank());
		button.addClickListener(event -> analysisService.findPlayer(username).ifPresentOrElse(this::open, () -> {
			// the grid creates new buttons when scrolling, so the button alone does not prevent a second run
			if (!running.add(username.toLowerCase())) {
				Notification.show(t("tabs.alreadyRunning", username));
				return;
			}
			button.setEnabled(false);
			button.setText(t("common.running"));
			createAnalysis(username, () -> {
				button.setText(label);
				button.setEnabled(true);
			});
		}));
		return button;
	}

	/** runs the analysis in the background and opens it; whenDone is called in any case */
	private void createAnalysis(String username, Runnable whenDone) {
		UI ui = UI.getCurrent();
		PlayerDeepAnalysisPanel.poll(ui, 1);
		new Thread(() -> {
			String error = null;
			try {
				analysisService.runPlayerAnalysis(username);
			}
			catch (Exception exc) {
				System.err.println(exc.getMessage());
				error = exc.getMessage();
			}
			String failure = error;
			ui.access(() -> {
				PlayerDeepAnalysisPanel.poll(ui, -1);
				running.remove(username.toLowerCase());
				whenDone.run();
				if (failure != null) {
					Notification.show(t("tabs.playerAnalysisFailed", failure), 8000, Notification.Position.MIDDLE);
					return;
				}
				analysisService.findPlayer(username).ifPresentOrElse(this::open,
						() -> Notification.show(t("tabs.noPlayerAnalysis", username)));
			});
		}, "player-analysis-" + username).start();
	}

	/**
	 * Button that creates the analyses of all these players who have none yet, one after the other
	 * in the background (some seconds each). Existing ones are renewed every night anyway.
	 */
	Button createAllPlayersButton(List<String> usernames) {
		String label = t("tabs.analyseAll");
		Button button = new Button(label, VaadinIcon.USERS.create());
		button.addThemeVariants(ButtonVariant.LUMO_SMALL);
		button.setTooltipText(t("tabs.analyseAllHint"));
		button.addClickListener(event -> {
			List<String> missing = usernames.stream().filter(username -> !running.contains(username.toLowerCase())
					&& analysisService.findPlayer(username).isEmpty()).toList();
			if (missing.isEmpty()) {
				Notification.show(t("tabs.allThere"));
				return;
			}
			missing.forEach(username -> running.add(username.toLowerCase()));
			button.setEnabled(false);
			button.setText(t("tabs.progress", 0, missing.size()));
			createAnalyses(missing, done -> button.setText(t("tabs.progress", done, missing.size())), () -> {
				button.setText(label);
				button.setEnabled(true);
			});
		});
		return button;
	}

	/** runs the analyses one after the other; goes on if one fails or the user closes the page */
	private void createAnalyses(List<String> usernames, IntConsumer progress, Runnable whenDone) {
		UI ui = UI.getCurrent();
		PlayerDeepAnalysisPanel.poll(ui, 1);
		new Thread(() -> {
			List<String> failed = new ArrayList<>();
			for (int i = 0; i < usernames.size(); i++) {
				String username = usernames.get(i);
				try {
					// somebody else may have created it in the meantime
					if (analysisService.findPlayer(username).isEmpty()) {
						analysisService.runPlayerAnalysis(username);
					}
				}
				catch (Exception exc) {
					System.err.println(exc.getMessage());
					failed.add(username);
				}
				int done = i + 1;
				access(ui, () -> {
					running.remove(username.toLowerCase());
					progress.accept(done);
				});
			}
			access(ui, () -> {
				PlayerDeepAnalysisPanel.poll(ui, -1);
				whenDone.run();
				int created = usernames.size() - failed.size();
				Notification.show(failed.isEmpty() ? t("tabs.created", created)
						: t("tabs.createdAndFailed", created, String.join(", ", failed)),
						8000, Notification.Position.MIDDLE);
			});
		}, "player-analyses").start();
	}

	private static void access(UI ui, Command command) {
		try {
			ui.access(command);
		}
		catch (UIDetachedException exc) {
			// the page was closed, nobody is left to be told
		}
	}

	/**
	 * overview and, built when first selected, the deeper analysis of communication and play style
	 * and the messages per game with the review of contradictions
	 */
	private Component createPlayerContent(PlayerAnalysis player) {
		boolean canRequestPostmortem = requestablePostmortems().test(player.username());
		TabSheet sheet = new TabSheet();
		sheet.setWidthFull();
		sheet.add(t("tabs.overview"), new PlayerAnalysisPanel(player,
				game -> createPostmortemButton(player.username(), game, canRequestPostmortem)));
		Div deep = new Div();
		deep.setWidthFull();
		Tab deepTab = sheet.add(t("tabs.deep"), deep);
		deepTab.setTooltipText(t("tabs.deepHint"));
		DialoguePanel dialogues = new DialoguePanel(player.username(), analysisService, requestService, isAdmin());
		Tab dialoguesTab = sheet.add(t("tabs.dialogues"), dialogues);
		dialoguesTab.setTooltipText(t("tabs.dialoguesHint"));
		sheet.addSelectedChangeListener(event -> {
			if (event.getSelectedTab() == deepTab && deep.getChildren().findAny().isEmpty()) {
				deep.add(new PlayerDeepAnalysisPanel(player.username(), analysisService, questionService, requestService,
						isAdmin(), this::open));
			}
			else if (event.getSelectedTab() == dialoguesTab) {
				dialogues.refresh();
			}
		});
		return sheet;
	}

	public void open(GameAnalysis analysis) {
		open("game:" + analysis.gameId() + ":" + analysis.slot(),
				String.format("%s [%d]", analysis.username(), analysis.gameId()), analysis.getLabel(),
				() -> new GameAnalysisPanel(analysis));
	}

	private Component createPostmortemButton(String username, PlayerAnalysis.PlayedGame game, boolean canRequest) {
		if (game.slot() == null) {
			return new Span();
		}
		return PostmortemPanel.createButton(analysisService.findPostmortem(game.gameId(), game.slot(), username).isPresent(),
				canRequest, t("tabs.postmortemHint", username, game.gameId()),
				() -> openPostmortem(game.gameId(), game.slot(), username));
	}

	/** the players whose post mortems the user may have created */
	Predicate<String> requestablePostmortems() {
		return postmortemGrants.requestablePlayers(userId(), isAdmin());
	}

	/** only admins may have dossiers and reviews of messages created */
	private boolean isAdmin() {
		return authenticationContext.hasRole(AppRoles.ADMIN);
	}

	private String userId() {
		return currentUser.require().getUserId().toString();
	}

	/** the details of any game, with links to its analyses if there are some */
	public void openGame(String gameId, String name) {
		open("details:" + gameId, name == null || name.isBlank() ? gameId : name, t("tabs.game",
				name == null ? "" : name, gameId),
				() -> new GameDetailsPanel(gameId, gamesService, analysisService, matrixService, this::openGame,
						this::open, (slot, username) -> openPostmortem(Long.parseLong(gameId), slot, username),
						requestablePostmortems(),
						this::createPlayerButton, this::createAllPlayersButton));
	}

	/** the post mortem of one player in a finished game; the tab offers to create it if there is none */
	public void openPostmortem(long gameId, int slot, String username) {
		open("postmortem:" + gameId + ":" + slot + ":" + username, t("tabs.postmortem", username, gameId),
				t("tabs.postmortemHint", username, gameId),
				() -> new PostmortemPanel(gameId, slot, username, analysisService, requestService,
						requestablePostmortems().test(username),
						() -> postmortemGrants.request(userId(), isAdmin(), gameId, slot, username), this::open));
	}

	/** selects the tab if it is already open, otherwise adds it */
	private void open(String key, String title, String tooltip, Supplier<Component> content) {
		Tab tab = tabs.get(key);
		if (tab == null) {
			Span label = new Span(title);
			label.setTitle(tooltip);
			Button close = new Button(VaadinIcon.CLOSE_SMALL.create());
			close.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_ICON);
			close.setAriaLabel(t("tabs.closeTab"));
			close.setTooltipText(t("common.close"));
			tab = new Tab(label, close);
			Tab created = tab;
			close.addClickListener(event -> close(key, created));
			Scroller scroller = new Scroller(content.get());
			scroller.setSizeFull();
			add(tab, scroller);
			boolean first = tabs.isEmpty();
			tabs.put(key, tab);
			if (first) {
				onChange.run();
			}
		}
		setSelectedTab(tab);
		onOpen.run();
	}

	private void close(String key, Tab tab) {
		remove(tab);
		tabs.remove(key);
		if (tabs.isEmpty()) {
			onChange.run();
		}
	}
}

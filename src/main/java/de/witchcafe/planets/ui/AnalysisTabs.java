package de.witchcafe.planets.ui;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.Scroller;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.spring.annotation.SpringComponent;
import com.vaadin.flow.spring.annotation.UIScope;
import com.vaadin.flow.spring.security.AuthenticationContext;

import de.witchcafe.auth.AppRoles;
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

	private final GameAnalysisService analysisService;
	private final DeepQuestionService questionService;
	private final DossierRequestService requestService;
	private final GamesService gamesService;
	private final PlayerMatrixService matrixService;
	private final AuthenticationContext authenticationContext;

	AnalysisTabs(GameAnalysisService analysisService, DeepQuestionService questionService,
			DossierRequestService requestService, GamesService gamesService, PlayerMatrixService matrixService,
			AuthenticationContext authenticationContext) {
		this.analysisService = analysisService;
		this.questionService = questionService;
		this.requestService = requestService;
		this.gamesService = gamesService;
		this.matrixService = matrixService;
		this.authenticationContext = authenticationContext;
		setSizeFull();
	}

	/** called when the first tab opens or the last one closes */
	public void setOnChange(Runnable onChange) {
		this.onChange = onChange;
	}

	public boolean hasTabs() {
		return !tabs.isEmpty();
	}

	public void open(PlayerAnalysis player) {
		open("player:" + player.username().toLowerCase(), player.username(), "Spieleranalyse von " + player.username(),
				() -> createPlayerContent(player));
	}

	/**
	 * Button for lists of players: opens the player's analysis as tab. If there is none yet, it is
	 * created first, which takes some seconds (last finished games from api.planets.nu).
	 */
	Button createPlayerButton(String username) {
		String label = "Analyse";
		Button button = new Button(label, VaadinIcon.USER_CARD.create());
		button.addThemeVariants(ButtonVariant.LUMO_SMALL);
		button.setTooltipText("Spieleranalyse von " + username);
		button.setEnabled(username != null && !username.isBlank());
		button.addClickListener(event -> analysisService.findPlayer(username).ifPresentOrElse(this::open, () -> {
			// the grid creates new buttons when scrolling, so the button alone does not prevent a second run
			if (!running.add(username.toLowerCase())) {
				Notification.show("Die Spieleranalyse von " + username + " wird gerade erstellt.");
				return;
			}
			button.setEnabled(false);
			button.setText("Läuft …");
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
					Notification.show("Spieleranalyse fehlgeschlagen: " + failure, 8000, Notification.Position.MIDDLE);
					return;
				}
				analysisService.findPlayer(username).ifPresentOrElse(this::open,
						() -> Notification.show("Keine Spieleranalyse von " + username + " gefunden."));
			});
		}, "player-analysis-" + username).start();
	}

	/**
	 * overview and, built when first selected, the deeper analysis of communication and play style
	 * and the messages per game with the review of contradictions
	 */
	private Component createPlayerContent(PlayerAnalysis player) {
		TabSheet sheet = new TabSheet();
		sheet.setWidthFull();
		sheet.add("Übersicht", new PlayerAnalysisPanel(player));
		Div deep = new Div();
		deep.setWidthFull();
		Tab deepTab = sheet.add("Vertiefung", deep);
		deepTab.setTooltipText("Kommunikation und Spielverhalten");
		DialoguePanel dialogues = new DialoguePanel(player.username(), analysisService, requestService);
		Tab dialoguesTab = sheet.add("Dialoge", dialogues);
		dialoguesTab.setTooltipText("Nachrichten je Spiel in zeitlicher Reihenfolge, Widersprüche und Auffälligkeiten");
		sheet.addSelectedChangeListener(event -> {
			if (event.getSelectedTab() == deepTab && deep.getChildren().findAny().isEmpty()) {
				deep.add(new PlayerDeepAnalysisPanel(player.username(), analysisService, questionService, requestService,
						authenticationContext.hasRole(AppRoles.ADMIN), this::open));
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

	/** the details of any game, with links to its analyses if there are some */
	public void openGame(String gameId, String name) {
		open("details:" + gameId, name == null || name.isBlank() ? gameId : name, String.format("Spiel %s [%s]",
				name == null ? "" : name, gameId),
				() -> new GameDetailsPanel(gameId, gamesService, analysisService, matrixService,
						this::open, (slot, username) -> openPostmortem(Long.parseLong(gameId), slot, username)));
	}

	/** the post mortem of one player in a finished game; the tab offers to create it if there is none */
	public void openPostmortem(long gameId, int slot, String username) {
		open("postmortem:" + gameId + ":" + slot + ":" + username, "Post-mortem " + username,
				String.format("Post-mortem von %s in Spiel %d", username, gameId),
				() -> new PostmortemPanel(gameId, slot, username, analysisService, requestService, this::open));
	}

	/** selects the tab if it is already open, otherwise adds it */
	private void open(String key, String title, String tooltip, Supplier<Component> content) {
		Tab tab = tabs.get(key);
		if (tab == null) {
			Span label = new Span(title);
			label.setTitle(tooltip);
			Button close = new Button(VaadinIcon.CLOSE_SMALL.create());
			close.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_ICON);
			close.setAriaLabel("Tab schließen");
			close.setTooltipText("Schließen");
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
	}

	private void close(String key, Tab tab) {
		remove(tab);
		tabs.remove(key);
		if (tabs.isEmpty()) {
			onChange.run();
		}
	}
}

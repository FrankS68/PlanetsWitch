package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.t;

import de.witchcafe.i18n.Texts;
import de.witchcafe.i18n.TranslatedTitle;
import java.text.DateFormatSymbols;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.neo4j.core.Neo4jClient;

import com.google.gson.Gson;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Html;
import com.vaadin.flow.component.ClientCallable;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.dependency.JavaScript;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.Route;

import com.vaadin.flow.spring.annotation.SpringComponent;
import com.vaadin.flow.spring.annotation.UIScope;

import jakarta.annotation.security.PermitAll;

import de.witchcafe.base.ui.component.ViewToolbar;
import de.witchcafe.planets.GameAnalysisService;
import de.witchcafe.planets.GameArchiveService;
import de.witchcafe.planets.GameWinnersService;
import de.witchcafe.planets.GamesService;
import de.witchcafe.planets.GraphDataService;
import de.witchcafe.planets.GraphDataService.GraphData;
import de.witchcafe.planets.GraphDataService.GraphQueryException;
import de.witchcafe.planets.RecentGamesService;
import com.vaadin.flow.spring.security.AuthenticationContext;
import de.witchcafe.account.OwnPlayerService;
import de.witchcafe.account.PlayerLinkDialog;
import de.witchcafe.account.PlayerLinkService;
import de.witchcafe.auth.AppRoles;
import de.witchcafe.auth.CurrentUser;
import de.witchcafe.planets.SavedSearch;
import de.witchcafe.planets.SavedSearchService;
import de.witchcafe.planets.SlotOccupancy;
import de.witchcafe.planets.ui.GraphFilter.Condition;
import de.witchcafe.planets.ui.GraphFilter.Operator;

@PermitAll
@Route("graph")
@Menu(order = 0, icon = "vaadin:star", title = "Konstellationen")
// a classic script, not bundled: Vite wraps the UMD build as CommonJS module, so the production
// bundle never sets window.NeoVis ("NeoVis is not defined")
@JavaScript("context://neovis/neovis.js")
// one instance per browser tab: navigating away and back keeps the graph as it was
@SpringComponent
@UIScope
public class GraphView extends VerticalLayout implements TranslatedTitle, BeforeEnterObserver {

	/**
	 * The calculated view "Top Officers": the top 3 officers of each race (latest leaderboard load), their
	 * players and the games in which at least two of these players met. The whole graph is too big
	 * for the browser (about 9000 relationships on spiekeroog). %s limits the games by creation date.
	 */
	static final String TOP_OFFICERS_CYPHER = """
			MATCH (x:Officer) WITH max(x.topOfficerLoaded) AS latest
			MATCH (o:Officer)-[top:officerOf]->(p:Player) WHERE o.topOfficerLoaded = latest AND o.rank <= 3
			WITH collect(top) AS tops, collect(DISTINCT p) AS players
			WITH tops, COLLECT {
			  MATCH (p:Player)-[pi:playedIn]->(g:Game) WHERE p IN players%s
			  WITH g, collect(DISTINCT p) AS together, collect(pi) AS rels WHERE size(together) >= 2
			  UNWIND rels AS shared RETURN shared
			} AS shared
			UNWIND tops + shared AS r
			RETURN startNode(r) AS n, r, endNode(r) AS m""";

	private static final Logger log = LoggerFactory.getLogger(GraphView.class);

	/** default of the "Spiele seit" date: games created in the last six months */
	static final int DEFAULT_MONTHS = 6;

	/** "Meine Spiele" shows the user's games created in the last twelve months */
	static final int MY_GAMES_MONTHS = 12;

	private final GraphFilter filter = new GraphFilter(Condition.all());
	private GraphFilterDialog filterDialog;
	private final ComboBox<SavedSearch> savedSearches = new ComboBox<>();
	private final DatePicker gamesSince = new DatePicker();
	/** the user's name at planets.nu, null when unknown: then there is no view "Meine Spiele" */
	private final String ownName;
	/** calculated views, offered above the saved searches but never stored; myGames is null without ownName */
	private final SavedSearch myGames;
	private final SavedSearch topOfficers;
	/** true while the top officers view is the base of the graph */
	private boolean showStartView;
	/** false until the graph was drawn once; afterwards an attach only puts the drawn graph back */
	private boolean drawn;

	private final AnalysisTabs analysisTabs;
	private final GameAnalysisService analysisService;

	private final RecentGamesService recentGamesService;
	private final SavedSearchService savedSearchService;
	private final SavedSearchService.User user;
	private final Neo4jClient neo4jClient;
	private final GraphDataService graphDataService;
	private final GamesService gamesService;
	private final GameArchiveService gameArchiveService;
	private final GameWinnersService gameWinnersService;

    public GraphView(
    		SavedSearchService savedSearchService,
    		Neo4jClient neo4jClient,
    		AnalysisTabs analysisTabs,
    		GameAnalysisService analysisService,
    		RecentGamesService recentGamesService,
    		CurrentUser currentUser,
    		AuthenticationContext authenticationContext,
    		GraphDataService graphDataService,
    		GamesService gamesService,
    		GameArchiveService gameArchiveService,
    		GameWinnersService gameWinnersService,
    		OwnPlayerService ownPlayerService,
    		PlayerLinkService playerLinkService) {
        this.savedSearchService = savedSearchService;
        this.user = new SavedSearchService.User(currentUser.require().getUserId().toString(),
        		authenticationContext.hasRole(AppRoles.ADMIN));
        this.neo4jClient = neo4jClient;
        this.analysisTabs = analysisTabs;
        this.analysisService = analysisService;
        this.recentGamesService = recentGamesService;
        this.graphDataService = graphDataService;
        this.gamesService = gamesService;
        this.gameArchiveService = gameArchiveService;
        this.gameWinnersService = gameWinnersService;
        this.ownName = ownPlayerService.nameOf(user.id()).orElse(null);
        this.myGames = ownName == null ? null : new SavedSearch(t("graph.myGames"), user.id(), false);
        this.topOfficers = new SavedSearch(t("graph.topOfficers"), user.id(), false);
        setSizeFull();
        setPadding(false);

        savedSearches.setPlaceholder(t("graph.savedSearch"));
        savedSearches.setItemLabelGenerator(this::searchLabel);
        savedSearches.setClearButtonVisible(true);
        savedSearches.addValueChangeListener(e -> {
        	if (e.isFromClient() && e.getValue() != null) {
        		if (isCalculated(e.getValue())) {
        			selectCalculated(e.getValue());
        			renderFilter();
        		} else {
        			loadSearch(e.getValue());
        		}
        	}
        });
        refreshSavedSearches();

        gamesSince.setLocale(Texts.locale());
        gamesSince.setI18n(createDatePickerTexts());
        gamesSince.setPlaceholder(t("graph.gamesSince"));
        gamesSince.setTooltipText(t("graph.gamesSinceHint"));
        gamesSince.setClearButtonVisible(true);
        gamesSince.setValue(LocalDate.now().minusMonths(DEFAULT_MONTHS));
        filter.setGamesSince(gamesSince.getValue());
        gamesSince.addValueChangeListener(e -> {
        	if (e.isFromClient()) {
        		changeGamesSince(e.getValue());
        	}
        });

        add(new ViewToolbar(
        		getPageTitle(),
        		ViewToolbar.group(
        				new Button(t("graph.filter"), new Icon(VaadinIcon.FILTER), e -> getFilterDialog().open()),
        				savedSearches,
        				gamesSince,
        				createLinkButton(playerLinkService))));

        Div viz = new Div();
        viz.setId("viz");
        viz.getStyle().set("height", "90vh");
        viz.getStyle().set("width", "100%");
        viz.getStyle().set("border", "1px solid red");
        add(viz);
        add(new Html(createContextMenuDiv()));
    }
    
    /** offers "Meine Spiele" to users whose login names no player */
    private Button createLinkButton(PlayerLinkService playerLinkService) {
        Button link = new Button(t("link.title"), new Icon(VaadinIcon.LINK),
        		e -> new PlayerLinkDialog(playerLinkService, user.id()).open());
        link.setTooltipText(t("link.graphHint"));
        link.setVisible(ownName == null && PlayerLinkService.canLink(user.id()));
        return link;
    }

    /** without them the calendar would be English in every language */
    private static DatePicker.DatePickerI18n createDatePickerTexts() {
        DateFormatSymbols symbols = DateFormatSymbols.getInstance(Texts.locale());
        return new DatePicker.DatePickerI18n()
        		.setMonthNames(Arrays.stream(symbols.getMonths()).filter(month -> !month.isEmpty()).toList())
        		.setWeekdays(Arrays.stream(symbols.getWeekdays()).filter(day -> !day.isEmpty()).toList())
        		.setWeekdaysShort(Arrays.stream(symbols.getShortWeekdays()).filter(day -> !day.isEmpty()).toList())
        		.setFirstDayOfWeek(1)
        		.setToday(t("graph.today"))
        		.setCancel(t("wish.cancel"));
    }

    private boolean isCalculated(SavedSearch search) {
        return search != null && (search == myGames || search == topOfficers);
    }

    /** prepares the filter and the date for a calculated view, without drawing it */
    private void selectCalculated(SavedSearch view) {
        showStartView = view == topOfficers;
        if (showStartView) {
            filter.clear();
        } else {
            filter.reset(new Condition("Player", "name", Operator.EQUALS, ownName));
        }
        gamesSince.setValue(LocalDate.now().minusMonths(showStartView ? DEFAULT_MONTHS : MY_GAMES_MONTHS));
        filter.setGamesSince(gamesSince.getValue());
        savedSearches.setValue(view);
    }

    /** shows a saved search: its tree, or its hand edited query */
    private void loadSearch(SavedSearch search) {
        showStartView = false;
        filter.fromJson(search.getFilterJson());
        GraphFilterDialog dialog = getFilterDialog();
        dialog.setSearch(search.getName(), search.isPublic());
        if (search.getCypher() != null) {
            dialog.refresh();
            dialog.setCustomCypher(search.getCypher());
            renderCypher(search.getCypher());
        } else {
            renderFilter();
        }
    }

    private void refreshSavedSearches() {
        SavedSearch selected = savedSearches.getValue();
        List<SavedSearch> all = new ArrayList<>();
        if (myGames != null) {
            all.add(myGames);
        }
        all.add(topOfficers);
        all.addAll(savedSearchService.findVisible(user));
        savedSearches.setItems(all);
        if (isCalculated(selected)) {
            savedSearches.setValue(selected);
            return;
        }
        // reselect by name and visibility, the saved entities are new instances
        savedSearches.setValue(selected == null ? null
        		: all.stream().filter(s -> !isCalculated(s) && s.getName().equals(selected.getName()) && s.isPublic() == selected.isPublic())
        				.findFirst().orElse(null));
    }

    /** marks public searches, those of other users with their name */
    private String searchLabel(SavedSearch search) {
        if (!search.isPublic()) {
            return search.getName();
        }
        String owner = search.getOwner();
        return owner == null || owner.equals(user.id()) ? t("graph.publicSearch", search.getName())
        		: t("graph.publicSearchOf", search.getName(), owner.substring(owner.indexOf(':') + 1));
    }

    /** replaces the shown graph */
    private void renderCypher(String cypher) {
        pushFilterEntries();
        UI.getCurrent().getPage().executeJs("window.showGraph(JSON.parse($0));", loadGraph(cypher));
        loadNamedPlayers();
    }

    /** adds the result to the shown graph */
    private void addCypher(String cypher) {
        UI.getCurrent().getPage().executeJs("window.addToGraph(JSON.parse($0));", loadGraph(cypher));
    }

    /** the nodes and relationships a query finds, as JSON; an empty graph when Neo4j refuses it */
    private String loadGraph(String cypher) {
        try {
            GraphData data = graphDataService.load(cypher);
            if (data.truncated()) {
                Notification.show(t("graph.truncated"),
                        8000, Notification.Position.BOTTOM_START);
            }
            loadWinners(data.withoutWinners());
            pushOwnFinishedGames();
            return data.json();
        }
        catch (GraphQueryException e) {
            log.warn("graph query failed: {}", e.getMessage());
            Notification.show(user.admin() ? t("graph.queryFailedBecause", e.getMessage()) : t("graph.queryFailed"),
                    8000, Notification.Position.BOTTOM_START);
            return "{\"nodes\":[],\"relationships\":[]}";
        }
    }

    /** asks planets.nu in the background who won these games; the lines to them get their colour afterwards */
    private void loadWinners(List<String> gameIds) {
        if (gameIds.isEmpty()) {
            return;
        }
        UI ui = UI.getCurrent();
        PlayerDeepAnalysisPanel.poll(ui, 1);
        new Thread(() -> {
            Map<String, List<String>> winners = Map.of();
            try {
                winners = gameWinnersService.loadMissing(gameIds);
            }
            catch (Exception e) {
                log.warn("loading winners failed", e);
            }
            finally {
                String json = new Gson().toJson(winners);
                ui.access(() -> {
                    PlayerDeepAnalysisPanel.poll(ui, -1);
                    ui.getPage().executeJs("window.setWinners(JSON.parse($0));", json);
                });
            }
        }, "graph-winners").start();
    }

    /**
     * Loads the recent games of all players named in the conditions from planets.nu: those the "Spiele
     * seit" date asks for, at least the last six and at most the last twelve months.
     * The graph shows the stored data meanwhile, new games are added to it afterwards. The filter
     * still decides what is shown, e.g. a condition on the games or a later "Spiele seit" date.
     */
    private void loadNamedPlayers() {
        if (isCustomCypher()) {
            return;
        }
        List<String> names = filter.namedPlayers("name");
        List<String> accountIds = filter.namedPlayers("accountid");
        if (names.isEmpty() && accountIds.isEmpty()) {
            return;
        }
        LocalDate since = loadSince(filter.getGamesSince(), LocalDate.now());
        UI ui = UI.getCurrent();
        PlayerDeepAnalysisPanel.poll(ui, 1);
        new Thread(() -> {
            RecentGamesService.Result result = null;
            try {
                result = recentGamesService.load(names, accountIds, since);
            }
            finally {
                RecentGamesService.Result loaded = result;
                ui.access(() -> {
                    PlayerDeepAnalysisPanel.poll(ui, -1);
                    if (loaded != null) {
                        showLoadedGames(loaded);
                    }
                });
            }
        }, "graph-recent-games").start();
    }

    /** the creation date from which games are loaded; without a date the last six months as well */
    static LocalDate loadSince(LocalDate shownSince, LocalDate today) {
        LocalDate latest = today.minusMonths(DEFAULT_MONTHS);
        LocalDate earliest = today.minusMonths(MY_GAMES_MONTHS);
        if (shownSince == null || shownSince.isAfter(latest)) {
            return latest;
        }
        return shownSince.isBefore(earliest) ? earliest : shownSince;
    }

    private void showLoadedGames(RecentGamesService.Result result) {
        // the filter may have changed meanwhile: only what it matches now is added; known games are drawn again
        if ((result.newGames() > 0 || result.newStatus() > 0) && !isCustomCypher()) {
            addCypher(filter.toCypher());
        }
        if (result.newGames() > 0) {
            Notification.show(result.newGames() == 1 ? t("graph.oneNewGame")
                    : t("graph.newGames", result.newGames()));
        }
        if (!result.unknown().isEmpty()) {
            Notification.show(t("graph.unknownPlayers", String.join(", ", result.unknown())),
                    8000, Notification.Position.BOTTOM_START);
        }
        if (!result.failed().isEmpty()) {
            Notification.show(t("graph.gamesFailed", String.join(", ", result.failed())),
                    8000, Notification.Position.BOTTOM_START);
        }
    }

    private boolean isCustomCypher() {
        return filterDialog != null && filterDialog.isCustom();
    }

    private void renderFilter() {
        getFilterDialog().useTree();
        renderCypher(currentCypher());
    }

    /**
     * The filter's query. While the top officers view is shown, the top officers stay the base of the graph
     * and nodes loaded from the context menu (the filter's OR branches) are added to them.
     */
    private String currentCypher() {
        if (!showStartView) {
            return filter.toCypher();
        }
        String topOfficers = TOP_OFFICERS_CYPHER.formatted(filter.getGamesSince() == null ? ""
                : " AND g.datecreated >= " + filter.gamesSinceLiteral());
        return filter.isEmpty() ? topOfficers : topOfficers + "\nUNION\n" + filter.toCypher();
    }

    /** a query from the filter dialog replaces the calculated view */
    private void applyFromDialog(String cypher) {
        showStartView = false;
        if (isCalculated(savedSearches.getValue())) {
            savedSearches.setValue(null);
        }
        renderCypher(cypher);
    }

    /** reloads the graph with the new date; a hand edited query is left alone */
    private void changeGamesSince(LocalDate since) {
        filter.setGamesSince(since);
        if (isCustomCypher()) {
            Notification.show(t("graph.customUnchanged"));
            return;
        }
        if (filterDialog != null) {
            filterDialog.refresh();
        }
        renderCypher(currentCypher());
    }

    /** the context menu offers "remove from filter" for nodes matching one of these entries */
    private void pushFilterEntries() {
        List<Map<String, Object>> entries = filter.alternatives().stream()
        		.map(c -> Map.<String, Object>of("label", c.getLabel(), "property", c.getProperty(), "values", c.values()))
        		.toList();
        getElement().executeJs("window.filterEntries = JSON.parse($0);", new Gson().toJson(entries));
    }

    /**
     * The context menu offers the post mortem for these games: the user's finished ones. Who may not have
     * any created only gets it where there is one.
     */
    private void pushOwnFinishedGames() {
        if (ownName == null) {
            return;
        }
        Collection<String> games = neo4jClient.query("""
                MATCH (:Player {name: $name})-[:playedIn]->(g:Game {statusname: 'Finished'}) RETURN DISTINCT g.gameId""")
                .bind(ownName).to("name").fetchAs(String.class).all();
        if (!analysisTabs.requestablePostmortems().test(ownName)) {
            Set<String> existing = analysisService.findPostmortemGames(ownName);
            games = games.stream().filter(existing::contains).toList();
        }
        UI.getCurrent().getPage().executeJs("window.ownFinishedGames = JSON.parse($0);", new Gson().toJson(games));
    }

    /** Called from the context menu: removes the node from the filter and reloads the graph. */
    @ClientCallable
    public void removeFromFilter(String label, String property, String value) {
        if (filter.removeValue(label, property, value)) {
            renderFilter();
        }
    }

    private GraphFilterDialog getFilterDialog() {
        if (filterDialog == null) {
            filterDialog = new GraphFilterDialog(filter, this::applyFromDialog, savedSearchService, user, this::refreshSavedSearches);
        }
        return filterDialog;
    }

    /** Called from the context menu of a game: loads its players and adds them. */
    @ClientCallable
    public void loadGamePlayers(String gameId) {
        if (gameId.matches("[0-9]+")) {
            runInBackground("graph.menu.players", () -> gamesService.getGameInfo(gameId),
                    loaded -> addToFilter("Game", "gameId", gameId));
        }
    }

    /** Called from the context menu of a player: loads the running games and adds them. */
    @ClientCallable
    public void loadActiveGames(String name, String accountId) {
        if (isPlayer(name) && isAccountId(accountId)) {
            runInBackground("graph.menu.active", () -> gamesService.getActiveGamesByUsername(name),
                    loaded -> addToFilter("Player", "accountid", accountId));
        }
    }

    /** Called from the context menu of a player: loads all games (about 12 s for 200) and adds them. */
    @ClientCallable
    public void loadHistory(String accountId) {
        if (isAccountId(accountId)) {
            runInBackground("graph.menu.history", () -> {
                gamesService.getAccountHistory(accountId.replace(".0", ""));
                return null;
            }, loaded -> addToFilter("Player", "accountid", accountId));
        }
    }

    /** Called from the context menu of a game; can take minutes and does not change the graph. */
    @ClientCallable
    public void downloadArchive(String gameId) {
        if (gameId.matches("[0-9]+")) {
            runInBackground("graph.menu.archive", () -> gameArchiveService.downloadCompleteGame(gameId),
                    archive -> Notification.show(t("graph.archiveLoaded", gameId)));
        }
    }

    /** Called from the context menu of a player */
    @ClientCallable
    public void downloadFinishedArchives(String name) {
        if (isPlayer(name)) {
            runInBackground("graph.menu.archiveFinished", () -> gameArchiveService.downloadFinishedGames(name),
                    archives -> Notification.show(t("graph.archivesLoaded", archives.size(), name)));
        }
    }

    /** Called from the context menu of a player: analyses the last finished games and opens the result. */
    @ClientCallable
    public void analysePlayer(String name) {
        if (isPlayer(name)) {
            runInBackground("graph.menu.playerAnalysis", () -> analysisService.runPlayerAnalysis(name),
                    output -> openPlayerAnalysis(name));
        }
    }

    private static boolean isAccountId(String accountId) {
        return accountId.matches("[0-9]+(\\.0)?");
    }

    /** the name comes from the browser and goes to planets.nu and the analysis script: only known players */
    private boolean isPlayer(String name) {
        return !name.startsWith("-") && neo4jClient.query("MATCH (p:Player {name: $name}) RETURN count(p) > 0")
                .bind(name).to("name").fetchAs(Boolean.class).one().orElse(false);
    }

    /** runs the task (title is the key of its text) without blocking the page, then "done" with its result in the UI */
    private <T> void runInBackground(String title, Callable<T> task, Consumer<T> done) {
        UI ui = UI.getCurrent();
        PlayerDeepAnalysisPanel.poll(ui, 1);
        ui.getPage().executeJs("document.body.style.cursor = 'wait';");
        new Thread(() -> {
            T result = null;
            Exception failure = null;
            try {
                result = task.call();
            }
            catch (Exception e) {
                log.warn("{} failed", title, e);
                failure = e;
            }
            T loaded = result;
            boolean ok = failure == null;
            ui.access(() -> {
                PlayerDeepAnalysisPanel.poll(ui, -1);
                ui.getPage().executeJs("document.body.style.cursor = '';");
                if (ok) {
                    done.accept(loaded);
                }
                else {
                    Notification.show(t("graph.taskFailed", t(title)), 8000, Notification.Position.BOTTOM_START);
                }
            });
        }, "graph-menu").start();
    }

    /**
     * After data was loaded from the context menu: the loaded nodes become an OR branch
     * of the filter and are added to the graph without reloading it.
     */
    private void addToFilter(String label, String property, String value) {
        Condition condition = filter.addAlternative(new Condition(label, property, Operator.EQUALS, value));
        getFilterDialog().refresh();
        pushFilterEntries();
        addCypher(filter.toCypher(condition));
        notifyHiddenGames(condition);
    }

    /** tells how many of the loaded games the "Spiele seit" date hides, e.g. after "History laden" */
    private void notifyHiddenGames(Condition condition) {
        if (filter.getGamesSince() == null) {
            return;
        }
        long[] counts = neo4jClient.query(filter.countGamesCypher(condition))
                .fetchAs(long[].class)
                .mappedBy((types, row) -> new long[] { row.get("total").asLong(), row.get("shown").asLong() })
                .one().orElse(new long[] { 0, 0 });
        long hidden = counts[0] - counts[1];
        if (hidden > 0) {
            Notification.show(t("graph.hiddenGames",
                    counts[0], hidden, gamesSince.getValue().format(Texts.date())),
                    8000, Notification.Position.BOTTOM_START);
        }
    }


    /**
     * graph?player=<accountid> starts with that player and everything connected to it
     * (games, officers). Otherwise the view starts with the user's own games, or with the top
     * officers for users without a planets.nu account.
     */
    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        Condition player = event.getLocation().getQueryParameters().getSingleParameter("player")
        		.filter(accountId -> accountId.matches("[0-9]+"))
        		.map(accountId -> new Condition("Player", "accountid", Operator.EQUALS, accountId))
        		.orElse(null);
        if (player == null && drawn) {
        	// back from another view: keep the graph as it was
        	return;
        }
        if (player == null) {
        	selectCalculated(myGames != null ? myGames : topOfficers);
        } else {
        	filter.reset(player);
        	showStartView = false;
        	savedSearches.setValue(null);
        }
        if (filterDialog != null) {
        	filterDialog.refresh();
        }
        if (drawn) {
        	// the instance is kept, so a new ?player= replaces the drawn graph
        	renderCypher(currentCypher());
        }
    }

    /** opens the player analysis as tab on the right */
    private void openPlayerAnalysis(String username) {
        analysisService.findPlayer(username)
        		.ifPresentOrElse(analysisTabs::open,
        				() -> Notification.show(t("tabs.noPlayerAnalysis", username)));
    }

    /** Called from the context menu of a game: opens its details as tab on the right. */
    @ClientCallable
    public void openGameDetails(String gameId, String name) {
        if (gameId.matches("[0-9]+")) {
            analysisTabs.openGame(gameId, name);
        }
    }

    /** Called from the context menu of a game the user played: opens the post mortem or the offer to create it. */
    @ClientCallable
    public void openOwnPostmortem(String gameId) {
        if (ownName != null && gameId.matches("[0-9]+")) {
            runInBackground("graph.menu.postmortem",
                    () -> SlotOccupancy.lastOf(ownName, gamesService.getOccupancies(gameId, gamesService.loadGameDetails(gameId))),
                    stay -> stay.ifPresentOrElse(
                            own -> analysisTabs.openPostmortem(Long.parseLong(gameId), own.slot(), own.username()),
                            () -> Notification.show(t("graph.notPlayed", ownName))));
        }
    }

    /** Called from the context menu of a game */
    @ClientCallable
    public void openScores(String gameId) {
        if (gameId.matches("[0-9]+")) {
            getUI().ifPresent(ui -> ui.navigate("rawscores/" + gameId));
        }
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        // the context menu reports loaded data back to this view; after a reattach the element is new
        getElement().executeJs("window.graphView = this;");
        if (drawn) {
            // the drawn graph (positions, zoom) lives in a div outside Vaadin's control: put it back
            getElement().executeJs("window.reattachViz();");
            pushFilterEntries();
            return;
        }
        drawn = true;
        getElement().executeJs(createCSSScript());
        getElement().executeJs(createVizScriptEmbedded());
        pushFilterEntries();
        getElement().executeJs(createSetup());
        getElement().executeJs("drawembedded(JSON.parse($0))", loadGraph(currentCypher()));
        getElement().executeJs("setupContextMenu()");
        // the user's own games, or opened with ?player=
        loadNamedPlayers();
    }
    
	private String createVizScriptEmbedded() {
		return """
class Visualisation {
	setVisualisation(viz){
		this.visualisation = viz;
	}
	getVisualisation(){
		return this.visualisation;
	}
	constructor() {
		console.log("viasualisation created");
	}
}

// the nodes and relationships from the server in the form the driver of neovis would deliver them:
// one record per element, ids as {low, high}
window.graphRecords = function(data) {
	const int = (id) => ({ low: id | 0, high: Math.floor(id / 4294967296) });
	const record = (element) => ({ keys: ['element'], _fields: [element], _fieldLookup: { element: 0 } });
	return [
		...data.nodes.map(n => record({ identity: int(n.id), labels: n.labels, properties: n.properties })),
		...data.relationships.map(r => record({ identity: int(r.id), type: r.type,
			start: int(r.start), end: int(r.end), properties: r.properties }))
	];
}

window.addToGraph = function(data) {
	const records = window.graphRecords(data);
	window.visualisation.getVisualisation().updateWithFunction(() => records);
}

window.showGraph = function(data) {
	window.visualisation.getVisualisation().clearNetwork();
	window.addToGraph(data);
}

// neovis numbers the edges by their count instead of using the relationship id, so a relationship
// loaded again (additive loads from the context menu) becomes a second edge. These duplicates are
// hidden; removing them would lower the count and the next new edge would overwrite an existing one.
// The newest one stays visible, it has the current data.
window.hideDuplicateEdges = function(viz) {
	const seen = new Set();
	const duplicates = [];
	viz.edges.get().reverse().forEach(edge => {
		const key = edge.from + '-' + edge.raw.type + '-' + edge.to;
		if (!seen.has(key)) {
			seen.add(key);
		} else if (!edge.hidden) {
			duplicates.push({ id: edge.id, hidden: true });
		}
	});
	if (duplicates.length > 0) {
		viz.edges.update(duplicates);
	}
}

// winners by game id that were loaded after the graph was drawn
window.gameWinners = {};

window.setWinners = function(winners) {
	Object.assign(window.gameWinners, winners);
	const viz = window.visualisation && window.visualisation.getVisualisation();
	if (viz) window.colorOutcomes(viz);
}

const OUTCOME_COLORS = { won: '#ffd700', survived: '#2b7ce9', defeated: '#ff002b', unknown: '#9e9e9e' };

// how a finished game ended for the player at the other end of the line
window.gameOutcome = function(player, playedIn, winners) {
	const name = String(player.name).trim().toLowerCase();
	if (winners && winners.some(winner => winner.trim().toLowerCase() === name)) return 'won';
	if (playedIn.ends > 0) return 'defeated';
	return winners && playedIn.ends === 0 ? 'survived' : 'unknown';
}

// the lines from the players to finished games show the outcome, those to other games stay as they are
window.colorOutcomes = function(viz) {
	const changes = [];
	viz.edges.get().forEach(edge => {
		if (edge.raw.type !== 'playedIn') return;
		const player = viz.nodes.get(edge.from);
		const game = viz.nodes.get(edge.to);
		if (!player || !game || game.raw.properties.statusname !== 'Finished') return;
		const winners = game.raw.properties.winners || window.gameWinners[game.raw.properties.gameId];
		const color = OUTCOME_COLORS[window.gameOutcome(player.raw.properties, edge.raw.properties, winners)];
		if (!edge.color || edge.color.color !== color) {
			changes.push({ id: edge.id, width: 3, color: { color: color, highlight: color, hover: color } });
		}
	});
	if (changes.length > 0) {
		viz.edges.update(changes);
	}
}

const RACE_NAMES = ['', 'Fed', 'Lizard', 'Birds', 'Fascist', 'Privateer', 'Cyborg', 'Crystal',
	'Empire', 'Robots', 'Rebel', 'Colonies', 'Horwasp'];

// neovis draws into a div created here, not into the #viz div of the view: Vaadin creates #viz
// anew when the view is attached again, the canvas div is then moved into it with its graph
window.reattachViz = function() {
	const viz = document.getElementById('viz');
	const canvas = window.vizCanvas;
	if (!viz || !canvas) return;
	const network = window.visualisation && window.visualisation.getVisualisation().network;
	// vis already moved the view when the canvas lost its size on detach, so the view
	// remembered while the graph was visible is restored, not the current one
	const view = window.vizView || (network ? { scale: network.getScale(), position: network.getViewPosition() } : null);
	if (canvas.parentNode !== viz) viz.appendChild(canvas);
	viz.oncontextmenu = (e) => e.preventDefault();
	if (network && view) {
		// the container grows for a while after the attach and vis rescales the view on each
		// resize, so the view is put back one frame after every resize until it is quiet
		let stop;
		const restore = () => {
			requestAnimationFrame(() => network.moveTo({ scale: view.scale, position: { ...view.position } }));
			clearTimeout(stop);
			stop = setTimeout(() => network.off('resize', restore), 1500);
		};
		network.on('resize', restore);
		network.redraw();
		restore();
	}
}

// remembers zoom and position after each change made while the graph is visible
window.trackVizView = function(network) {
	if (!network || network.__viewTracked) return;
	network.__viewTracked = true;
	const remember = () => {
		const canvas = window.vizCanvas;
		if (canvas && canvas.isConnected && canvas.offsetWidth > 0) {
			window.vizView = { scale: network.getScale(), position: network.getViewPosition() };
		}
	};
	['zoom', 'dragEnd', 'animationFinished', 'stabilized'].forEach(event => network.on(event, remember));
	remember();
}

window.drawembedded = function(data) {
	const records = window.graphRecords(data);
	window.vizCanvas = document.createElement('div');
	window.vizCanvas.id = 'viz-canvas';
	window.vizCanvas.style.width = '100%';
	window.vizCanvas.style.height = '100%';
	document.getElementById('viz').appendChild(window.vizCanvas);
	var config = {
		containerId: 'viz-canvas',
		// with this function neovis opens no connection to Neo4j itself
		dataFunction: () => records,
		visConfig: {
			nodes: {
				shape: 'square'
			},
			edges: {
				arrows: {
					to: { enabled: true }
				}
			},
		},
		labels: {
			Game: {
				label: 'name',
				group: 'community',
				[NeoVis.NEOVIS_ADVANCED_CONFIG]: {
					static: {
						type: 'Game',
						shape: 'dot',
						size: 25,
						font: { size: 14, color: '#000000', background: '#ffffff' }
					},
					function: {
						// finished games yellow, all others green
						color: (node) => ({ background: node.properties.statusname === 'Finished' ? '#ffd700' : '#7ce92b' })
					}
				}
			},
			Player: {
				label: 'name',
				group: 'community',
				[NeoVis.NEOVIS_ADVANCED_CONFIG]: {
					static: {
						type: 'Player',
						shape: 'square',
						size: 25,
						color: { background: '#ff002b' },
						font: { size: 14, color: '#000080', background: '#ffffff' }
					}
				}
			},
			Officer: {
				label: 'username',
				[NeoVis.NEOVIS_ADVANCED_CONFIG]: {
					static: {
						type: 'Officer',
						shape: 'triangle',
						size: 12,
						color: { background: '#b388ff', border: '#6a1b9a' },
						font: { size: 10, color: '#000000', background: '#ffffff' }
					},
					function: {
						// race and rank in the top officer list, e.g. "Cyborg #3"
						label: (node) => RACE_NAMES[Number(node.properties.raceid)] + ' #' + node.properties.rank,
						title: (node) => node.properties.username + ': ' + node.properties.levelname + ', Rating ' + node.properties.rating
					}
				}
			},
			OfficerSnapshot: {
				[NeoVis.NEOVIS_ADVANCED_CONFIG]: {
					static: {
						type: 'OfficerSnapshot',
						shape: 'dot',
						size: 4,
						color: { background: '#9e9e9e', border: '#757575' },
						font: { size: 8, color: '#9e9e9e' }
					},
					function: {
						label: (node) => String(node.properties.day)
					}
				}
			}
		},
		relationships: {
			INTERACTS: {
				value: 'weight',
				[NeoVis.NEOVIS_ADVANCED_CONFIG]: {
					function: {
						title: NeoVis.objectToTitleHtml
					},
				}
			}
		}
	};

	window.visualisation = new Visualisation();
	console.log('here the magic breaks');
	debugger;
	window.visualisation.setVisualisation(new NeoVis.default(config));
	const viz = window.visualisation.getVisualisation();
	viz.registerOnEvent('error', event => console.error('graph not drawn', event.error));
	viz.registerOnEvent('completed', () => {
		hideDuplicateEdges(viz);
		colorOutcomes(viz);
		window.trackVizView(viz.network);
	});
	viz.render();
	console.log(window.visualisation.getVisualisation());

}
""";
	}

	private String createSetup() {
		return """
// opens a context menu at the mouse pointer. "fixed" does not always count from the window: the split
// layout around the view (while an analysis tab is open) has "contain: layout" and becomes the origin,
// so the menu is first put at 0/0 to measure where that is
window.openMenuAt = function(menu, event) {
	menu.style.position = 'fixed';
	menu.style.left = '0px';
	menu.style.top = '0px';
	menu.style.display = 'block';
	const origin = menu.getBoundingClientRect();
	// not beyond the right and lower edge, there is little room on a phone
	const x = Math.max(0, Math.min(event.clientX, window.innerWidth - origin.width));
	const y = Math.max(0, Math.min(event.clientY, window.innerHeight - origin.height));
	menu.style.left = (x - origin.left) + 'px';
	menu.style.top = (y - origin.top) + 'px';
}

window.setupContextMenu = function() {
    const viz = window.visualisation.getVisualisation();
    
    // Wir registrieren den Rechtsklick direkt über das vis.js Netzwerk-Event
    viz.registerOnEvent("completed", (e) => {
        console.log("Netzwerk ist bereit, binde Kontextmenü...");
        
        if (viz.network) {
            const openMenu = function (params, position) {
                // looked up each time: the menus are created anew when the view is attached again
                const gameMenu = document.getElementById('game-context-menu');
                const playerMenu = document.getElementById('player-context-menu');

		        const nodeId = viz.network.getNodeAt(params.pointer.DOM);
		
		        if (nodeId) {
		            console.log("Knoten gefunden!", nodeId);
		            selectedNodeData = viz.nodes.get(nodeId);
		            const inFilter = findFilterEntry(selectedNodeData) !== undefined;
		            document.querySelectorAll('.filter-remove').forEach(li => li.style.display = inFilter ? '' : 'none');
		        	if (selectedNodeData.type == 'Player'){
						console.log("Player Knoten gefunden!", nodeId);
						gameMenu.style.display = 'none';
						openMenuAt(playerMenu, position);
		        	}
		        	else if (selectedNodeData.type == 'Game'){
						console.log("Game Knoten gefunden!", nodeId);
						playerMenu.style.display = 'none';
						const own = (window.ownFinishedGames || []).includes(String(selectedNodeData.raw.properties.gameId));
						document.querySelectorAll('.own-postmortem').forEach(li => li.style.display = own ? '' : 'none');
						openMenuAt(gameMenu, position);
		        	}
		        	else{
						console.log("unbekannten Knoten gefunden!", nodeId);
						playerMenu.style.display = 'none';
						gameMenu.style.display = 'none';
		        	}
		
		        } else {
		            console.log("Rechtsklick auf Hintergrund (ID: undefined)");
					playerMenu.style.display = 'none';
		            gameMenu.style.display = 'none';
		        }
            };
            viz.network.on("oncontext", function (params) {
                params.event.preventDefault();
                openMenu(params, params.event);
            });
            // touch screens have no right click: a long press opens the menu, a tap elsewhere closes it
            viz.network.on("hold", function (params) {
                if (params.event.pointerType !== 'mouse') {
                    openMenu(params, { clientX: params.event.center.x, clientY: params.event.center.y });
                }
            });
            viz.network.on("click", closeMenus);
        }
    });

    // Wichtig: Wir müssen trotzdem den Browser-Rechtsklick auf dem ganzen Div blockieren
    document.getElementById('viz').oncontextmenu = (e) => e.preventDefault();
}

// the filter entry (label, property, values) that brings this node into the graph, if any
window.findFilterEntry = function(node) {
	const labels = node.raw.labels;
	const props = node.raw.properties;
	return (window.filterEntries || []).find(e =>
		labels.includes(e.label) && props[e.property] != null && e.values.includes(String(props[e.property])));
}

window.handleMenuAction = function(type) {
	if (!selectedNodeData) return;
	const p = selectedNodeData.raw.properties;

	if (type === 'removeFilter'){
		const entry = findFilterEntry(selectedNodeData);
		if (entry) window.graphView.$server.removeFromFilter(entry.label, entry.property, String(p[entry.property]));
	}

	if (type === 'players') window.graphView.$server.loadGamePlayers(String(p.gameId));
	if (type === 'scores') window.graphView.$server.openScores(String(p.gameId));
	if (type === 'details') window.graphView.$server.openGameDetails(String(p.gameId), p.name || '');
	if (type === 'postmortem') window.graphView.$server.openOwnPostmortem(String(p.gameId));
	if (type === 'active') window.graphView.$server.loadActiveGames(String(p.name), String(p.accountid));
	if (type === 'history') window.graphView.$server.loadHistory(String(p.accountid));
	if (type === 'archive') window.graphView.$server.downloadArchive(String(p.gameId));
	if (type === 'archiveFinished') window.graphView.$server.downloadFinishedArchives(String(p.name));
	if (type === 'playerAnalysis') window.graphView.$server.analysePlayer(String(p.name));

	closeMenus();
}

window.closeMenus = function() {
	document.getElementById('player-context-menu').style.display = 'none';
	document.getElementById('game-context-menu').style.display = 'none';
}

	""";
	}



	private String createLabelSection() {
		return """
		labels: {"""+
				createGame2LabelSection()+","+
				createPlayerLabelSection()+","+
				createParticipationLabelSection()+"""
		},
		""";
	}
	private String createRelationshipSection() {
		return """
	relationships: {
        "playedIn": {
            "caption":  "race",
            [NeoVis.NEOVIS_ADVANCED_CONFIG]: {
                static: {
                    arrows: { to: { enabled: true } }, // Pfeilrichtung anzeigen
                    color: "#840084",
                    font: { size: 10 }
                }
            }
        },
        // Fallback für alle anderen Relationen
        "*": {
            "caption": false, // Zeigt keinen Text an
            [NeoVis.NEOVIS_ADVANCED_CONFIG]: {
                static: {
                    arrows: { to: { enabled: true } }
                }
            }
        }
    },
		""";
	}

	private String createContextMenuDiv() {
		return "<div><div id=\"game-context-menu\">" + menuItem("players") + menuItem("scores") + menuItem("details")
				+ menuItem("postmortem")
				+ menuItem("archive") + menuItem("removeFilter")
				+ "</div><div id=\"player-context-menu\">" + menuItem("active") + menuItem("history") + menuItem("archiveFinished")
				+ menuItem("playerAnalysis") + menuItem("removeFilter") + "</div></div>";
	}

	/** action as in handleMenuAction, its text is "graph.menu.*" */
	private static String menuItem(String action) {
		// these two are only shown for some of the nodes
		String cssClass = switch (action) {
		case "removeFilter" -> " class=\"filter-remove\"";
		case "postmortem" -> " class=\"own-postmortem\"";
		default -> "";
		};
		return String.format("<li%s onclick=\"handleMenuAction('%s')\">%s</li>", cssClass, action, t("graph.menu." + action));
	}

	private String createPlayerLabelSection() {
		return """
		    "Player": {
		        "caption":"name",
		        "id": "elementId",
		        [NeoVis.NEOVIS_ADVANCED_CONFIG]: {
		            static: {
						color: "#ff8c00", // Orange
		                font: {
		                    size: 14,      // Kleinerer, lesbarer Wert
		                    color: '#340034',
		                    strokeWidth: 0, // Entfernt hässliche Umrandungen
		                    face: 'arial'
		                }
		            }
		        }
		    }
		    """;
	}

	private String createParticipationLabelSection() {
		return """
		    "Participation": {
		        [NeoVis.NEOVIS_ADVANCED_CONFIG]: {
		            static: {
						color: "#008cff", // Orange
		                font: {
		                    size: 14,      // Kleinerer, lesbarer Wert
		                    color: '#340034',
		                    strokeWidth: 0, // Entfernt hässliche Umrandungen
		                    face: 'arial'
		                }
		            }
		        }
		    }
		    """;
	}

	private String createCSSScript() {
		return "const style = document.createElement('style');" +
		        "style.textContent = `" +createMenuCSS()+
		        "`;" +
		        "document.head.appendChild(style);";
	}

	private String createMenuCSS() {
		return """
#game-context-menu {
    display: none;
    position: fixed;
	/* Ein absurd hoher Z-Index, um Vaadin-Overlays zu schlagen */
    z-index: 9999999 !important; 
    
    /* Das hier ist entscheidend: */
    pointer-events: auto !important;    
    
    background: #309bff;
    border: 1px solid #d0d0d0;
    box-shadow: 0 4px 12px rgba(0,0,0,0.15);
    border-radius: 6px;
    min-width: 180px;
    overflow: hidden; /* Damit die abgerundeten Ecken auch beim Hover sichtbar bleiben */
}

#player-context-menu {
    display: none;
    position: fixed;
	/* Ein absurd hoher Z-Index, um Vaadin-Overlays zu schlagen */
    z-index: 9999999 !important; 
    
    /* Das hier ist entscheidend: */
    pointer-events: auto !important;    
    
    background: #ff9b30;
    border: 1px solid #d0d0d0;
    box-shadow: 0 4px 12px rgba(0,0,0,0.15);
    border-radius: 6px;
    min-width: 180px;
    overflow: hidden; /* Damit die abgerundeten Ecken auch beim Hover sichtbar bleiben */
}

.menu-list {
    list-style: none;
    margin: 0;
    padding: 5px 0;
    font-family: sans-serif;
    font-size: 14px;
}

.menu-list li {
    padding: 10px 15px;
    cursor: pointer;
    color: #333;
    transition: background 0.1s;
}

#game-context-menu li:hover {
    background-color: #007bff !important;
    color: white !important;
}

#player-context-menu li:hover {
    background-color: #ff7b00 !important;
    color: white !important;
}

.menu-divider {
    height: 1px;
    background-color: #eee;
    margin: 5px 0 !important;
    cursor: default !important;
}		    """;
	}

	private String createGame2LabelSection() {
		return """
			"Game": {
				"caption":"name",
				"id": "elementId",
				[NeoVis.NEOVIS_ADVANCED_CONFIG]: {
					static: { shape: 'dot', size: 25, color: { background: '#2b7ce9' } }
				}
			}
		    """;
	}

	private String createGameLabelSection() {
		return """
		    "Game": {
		        label: "name",
				[NeoVis.NEOVIS_ADVANCED_CONFIG]: {
				            function: {
				                title: (node) => {
				                    const props = node.properties;
				                    return `
				                        <strong>${props.name}</strong><br>
				                        Status: ${props.statusname}<br>
				                        <a href="https://deine-seite.de/game/${props.gameId}" style="color: lightblue;">
				                           Zum Spiel Details
				                        </a>
				                    `;
				                }
				            }
				        },
		            [NeoVis.NEOVIS_ADVANCED_CONFIG]: {
		            static: {
						color: "#2b7ce9", // Ein schönes Blau
		                font: {
		                    size: 14,      // Kleinerer, lesbarer Wert
		                    color: '#343400',
		                    strokeWidth: 0, // Entfernt hässliche Umrandungen
		                    face: 'arial'
		                }
		            }
		        }
		    }
		    """;
	}
}

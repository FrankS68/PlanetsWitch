package de.witchcafe.planets.ui;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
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
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;

import com.vaadin.flow.spring.annotation.SpringComponent;
import com.vaadin.flow.spring.annotation.UIScope;

import jakarta.annotation.security.PermitAll;

import de.witchcafe.base.ui.component.ViewToolbar;
import de.witchcafe.planets.GameAnalysisService;
import de.witchcafe.planets.RecentGamesService;
import com.vaadin.flow.spring.security.AuthenticationContext;
import de.witchcafe.auth.AppRoles;
import de.witchcafe.auth.CurrentUser;
import de.witchcafe.planets.SavedSearch;
import de.witchcafe.planets.SavedSearchService;
import de.witchcafe.planets.ui.GraphFilter.Condition;
import de.witchcafe.planets.ui.GraphFilter.Operator;

@PermitAll
@Route("graph")
@PageTitle("Konstellationen")
@Menu(order = 0, icon = "vaadin:star", title = "Konstellationen")
// a classic script, not bundled: Vite wraps the UMD build as CommonJS module, so the production
// bundle never sets window.NeoVis ("NeoVis is not defined")
@JavaScript("context://neovis/neovis.js")
// one instance per browser tab: navigating away and back keeps the graph as it was
@SpringComponent
@UIScope
public class GraphView extends VerticalLayout implements BeforeEnterObserver {

	/**
	 * Start view without a filter: the top 3 officers of each race (latest leaderboard load), their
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

	/** default of the "Spiele seit" date: games created in the last six months */
	static final int DEFAULT_MONTHS = 6;

	private final GraphFilter filter = new GraphFilter(Condition.all());
	private GraphFilterDialog filterDialog;
	private final ComboBox<SavedSearch> savedSearches = new ComboBox<>();
	private final DatePicker gamesSince = new DatePicker();
	/** true while the top officers start view is the base of the graph (opened without ?player=) */
	private boolean showStartView;
	/** false until the graph was drawn once; afterwards an attach only puts the drawn graph back */
	private boolean drawn;

	private final AnalysisTabs analysisTabs;
	private final GameAnalysisService analysisService;

	private final RecentGamesService recentGamesService;
	private final SavedSearchService savedSearchService;
	private final SavedSearchService.User user;
	private final Neo4jClient neo4jClient;
	private final String neo4jUri;
	private final String neo4jUser;
	private final String neo4jPassword;

    public GraphView(
    		SavedSearchService savedSearchService,
    		Neo4jClient neo4jClient,
    		AnalysisTabs analysisTabs,
    		GameAnalysisService analysisService,
    		RecentGamesService recentGamesService,
    		CurrentUser currentUser,
    		AuthenticationContext authenticationContext,
    		// the browser connects itself, so in docker it needs the host's address, not the service name
    		@Value("${planetswitch.graph.neo4j-uri:${spring.neo4j.uri}}") String neo4jUri,
    		@Value("${spring.neo4j.authentication.username}") String neo4jUser,
    		@Value("${spring.neo4j.authentication.password:}") String neo4jPassword) {
        this.savedSearchService = savedSearchService;
        this.user = new SavedSearchService.User(currentUser.require().getUserId().toString(),
        		authenticationContext.hasRole(AppRoles.ADMIN));
        this.neo4jClient = neo4jClient;
        this.analysisTabs = analysisTabs;
        this.analysisService = analysisService;
        this.recentGamesService = recentGamesService;
        this.neo4jUri = neo4jUri;
        this.neo4jUser = neo4jUser;
        this.neo4jPassword = neo4jPassword;
        setSizeFull();
        setPadding(false);

        savedSearches.setPlaceholder("Gespeicherte Suche ...");
        savedSearches.setItemLabelGenerator(this::searchLabel);
        savedSearches.setClearButtonVisible(true);
        savedSearches.addValueChangeListener(e -> {
        	if (e.isFromClient() && e.getValue() != null) {
        		loadSearch(e.getValue());
        	}
        });
        refreshSavedSearches();

        gamesSince.setLocale(Locale.GERMANY);
        gamesSince.setPlaceholder("Spiele seit ...");
        gamesSince.setTooltipText("Nur Spiele, die an oder nach diesem Tag erstellt wurden; leer = alle Spiele");
        gamesSince.setClearButtonVisible(true);
        gamesSince.setValue(LocalDate.now().minusMonths(DEFAULT_MONTHS));
        filter.setGamesSince(gamesSince.getValue());
        gamesSince.addValueChangeListener(e -> {
        	if (e.isFromClient()) {
        		changeGamesSince(e.getValue());
        	}
        });

        add(new ViewToolbar(
        		"Konstellationen",
        		ViewToolbar.group(
        				new Button("Filter", new Icon(VaadinIcon.FILTER), e -> getFilterDialog().open()),
        				savedSearches,
        				gamesSince)));

        Div viz = new Div();
        viz.setId("viz");
        viz.getStyle().set("height", "90vh");
        viz.getStyle().set("width", "100%");
        viz.getStyle().set("border", "1px solid red");
        add(viz);
        add(new Html(createContextMenuDiv()));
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
        List<SavedSearch> all = savedSearchService.findVisible(user);
        savedSearches.setItems(all);
        // reselect by name and visibility, the saved entities are new instances
        savedSearches.setValue(selected == null ? null
        		: all.stream().filter(s -> s.getName().equals(selected.getName()) && s.isPublic() == selected.isPublic())
        				.findFirst().orElse(null));
    }

    /** marks public searches, those of other users with their name */
    private String searchLabel(SavedSearch search) {
        if (!search.isPublic()) {
            return search.getName();
        }
        String owner = search.getOwner();
        return search.getName() + (owner == null || owner.equals(user.id()) ? " (öffentlich)"
        		: " (öffentlich, von " + owner.substring(owner.indexOf(':') + 1) + ")");
    }

    /** replaces the shown graph */
    private void renderCypher(String cypher) {
        pushFilterEntries();
        UI.getCurrent().getPage().executeJs("window.updateWithCypher($0);", cypher);
        loadNamedPlayers();
    }

    /**
     * Loads the games of the last six months of all players named in the conditions from planets.nu.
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
        UI ui = UI.getCurrent();
        PlayerDeepAnalysisPanel.poll(ui, 1);
        new Thread(() -> {
            RecentGamesService.Result result = null;
            try {
                result = recentGamesService.load(names, accountIds, LocalDate.now().minusMonths(DEFAULT_MONTHS));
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

    private void showLoadedGames(RecentGamesService.Result result) {
        if (result.newGames() > 0) {
            // the filter may have changed meanwhile: only what it matches now is added
            if (!isCustomCypher()) {
                UI.getCurrent().getPage().executeJs(
                        "window.visualisation.getVisualisation().updateWithCypher($0);", filter.toCypher());
            }
            Notification.show(result.newGames() == 1 ? "1 neues Spiel der genannten Spieler geladen."
                    : result.newGames() + " neue Spiele der genannten Spieler geladen.");
        }
        if (!result.unknown().isEmpty()) {
            Notification.show("Spieler nicht gefunden (Groß-/Kleinschreibung beachten): " + String.join(", ", result.unknown()),
                    8000, Notification.Position.BOTTOM_START);
        }
        if (!result.failed().isEmpty()) {
            Notification.show("Spiele konnten nicht geladen werden: " + String.join(", ", result.failed()),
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
     * The filter's query. While the start view is shown, the top officers stay the base of the graph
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

    /** a query from the filter dialog replaces the start view */
    private void applyFromDialog(String cypher) {
        showStartView = false;
        renderCypher(cypher);
    }

    /** reloads the graph with the new date; a hand edited query is left alone */
    private void changeGamesSince(LocalDate since) {
        filter.setGamesSince(since);
        if (isCustomCypher()) {
            Notification.show("Die handgeschriebene Abfrage kennt keinen Zeitraum, der Graph bleibt unverändert.");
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

    /**
     * Called from the context menu after data was loaded: the loaded nodes become an OR branch
     * of the filter and are added to the graph without reloading it.
     */
    @ClientCallable
    public void addToFilter(String label, String property, String value) {
        Condition condition = filter.addAlternative(new Condition(label, property, Operator.EQUALS, value));
        getFilterDialog().refresh();
        pushFilterEntries();
        getElement().executeJs("window.visualisation.getVisualisation().updateWithCypher($0);", filter.toCypher(condition));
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
            Notification.show(String.format(
                    "%d Spiele geladen, %d davon wegen „Spiele seit %s“ ausgeblendet. Datum leeren, um alle zu sehen.",
                    counts[0], hidden, gamesSince.getValue().format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))),
                    8000, Notification.Position.BOTTOM_START);
        }
    }


    /**
     * graph?player=<accountid> starts with that player and everything connected to it
     * (games, officers) instead of the top officers start view.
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
        	filter.clear();
        } else {
        	filter.reset(player);
        }
        showStartView = filter.isEmpty();
        if (filterDialog != null) {
        	filterDialog.refresh();
        }
        if (drawn) {
        	// the instance is kept, so a new ?player= replaces the drawn graph
        	renderCypher(currentCypher());
        }
    }

    /** Called from the context menu after the player analysis was written: opens it as tab on the right. */
    @ClientCallable
    public void openPlayerAnalysis(String username) {
        analysisService.findPlayer(username)
        		.ifPresentOrElse(analysisTabs::open,
        				() -> Notification.show("Keine Spieleranalyse von " + username + " gefunden."));
    }

    /** Called from the context menu of a game: opens its details as tab on the right. */
    @ClientCallable
    public void openGameDetails(String gameId, String name) {
        if (gameId.matches("[0-9]+")) {
            analysisTabs.openGame(gameId, name);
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
        getElement().executeJs(withNeo4jConfig(createVizScriptEmbedded()));
        pushFilterEntries();
        getElement().executeJs(createSetup());
        getElement().executeJs("drawembedded()");
        getElement().executeJs("setupContextMenu()");
        // opened with ?player=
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
	
	updateWithFunction(cypher){
		this.visualisation.updateWithFunction(cypher);
	}
	constructor() {
		console.log("viasualisation created");
	}
}

window.updateWithCypher2 = function(cypher) {
	window.visualisation.getVisualisation().clearNetwork().then()
	window.visualisation.getVisualisation().updateWithCypher(cypher);
	window.visualisation.getVisualisation().render();
}

window.updateWithCypher = function(cypher) {
    const viz = window.visualisation.getVisualisation();
    viz.clearNetwork();

    const checkAndLoad = () => {
        if (viz.nodes.length === 0) {
            viz.updateWithCypher(cypher);
        } else {
            // Falls noch Knoten da sind, warte noch 10ms
            setTimeout(checkAndLoad, 10);
        }
    };
    checkAndLoad();
}

// neovis numbers the edges by their count instead of using the relationship id, so a relationship
// loaded again (additive loads from the context menu) becomes a second edge. These duplicates are
// hidden; removing them would lower the count and the next new edge would overwrite an existing one.
window.hideDuplicateEdges = function(viz) {
	const seen = new Set();
	const duplicates = [];
	viz.edges.get().forEach(edge => {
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

window.drawembedded = function() {
	window.vizCanvas = document.createElement('div');
	window.vizCanvas.id = 'viz-canvas';
	window.vizCanvas.style.width = '100%';
	window.vizCanvas.style.height = '100%';
	document.getElementById('viz').appendChild(window.vizCanvas);
	var config = {
		containerId: 'viz-canvas',
		neo4j: {
			serverUrl: __NEO4J_URI__,
			serverUser: __NEO4J_USER__,
			serverPassword: __NEO4J_PASSWORD__,
			// not by "bolt+s://": neovis always adds its own defaults for these two options
			driverConfig: window.location.protocol === "https:"
				? { encrypted: true, trust: "TRUST_SYSTEM_CA_SIGNED_CERTIFICATES" }
				: { encrypted: false }
		},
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
		initialCypher: __INITIAL_CYPHER__,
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
	viz.registerOnEvent('completed', () => {
		hideDuplicateEdges(viz);
		window.trackVizView(viz.network);
	});
	viz.render();
	console.log(window.visualisation.getVisualisation());

}
""";
	}

	private String createInitialCypher() {
		return """
		    initialCypher: "MATCH path=(:Player)-[:playedIn]->(:Game) RETURN path"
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
	menu.style.left = (event.clientX - origin.left) + 'px';
	menu.style.top = (event.clientY - origin.top) + 'px';
}

window.setupContextMenu = function() {
    const viz = window.visualisation.getVisualisation();
    
    // Wir registrieren den Rechtsklick direkt über das vis.js Netzwerk-Event
    viz.registerOnEvent("completed", (e) => {
        console.log("Netzwerk ist bereit, binde Kontextmenü...");
        
        if (viz.network) {
            viz.network.on("oncontext", function (params) {
                params.event.preventDefault();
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
						openMenuAt(playerMenu, params.event);
		        	}
		        	else if (selectedNodeData.type == 'Game'){
						console.log("Game Knoten gefunden!", nodeId);
						playerMenu.style.display = 'none';
						openMenuAt(gameMenu, params.event);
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
            });
        }
    });

    // Wichtig: Wir müssen trotzdem den Browser-Rechtsklick auf dem ganzen Div blockieren
    document.getElementById('viz').oncontextmenu = (e) => e.preventDefault();
}

// loads the data into neo4j, then the view adds the node as OR branch to the filter and to the graph
// loading a history can take some seconds (about 12 s for 200 games), so show the wait cursor
window.loadAndAdd = function(url, label, property, value) {
	document.body.style.cursor = 'wait';
	fetch(url).then(res => res.text()).then(text => {
		console.log(text);
		return window.graphView.$server.addToFilter(label, property, value);
	}).finally(() => document.body.style.cursor = '');
}

// the filter entry (label, property, values) that brings this node into the graph, if any
window.findFilterEntry = function(node) {
	const labels = node.raw.labels;
	const props = node.raw.properties;
	return (window.filterEntries || []).find(e =>
		labels.includes(e.label) && props[e.property] != null && e.values.includes(String(props[e.property])));
}

window.handleMenuAction = function(type) {
	var reset = false;
	if (!selectedNodeData) return;
	const p = selectedNodeData.raw.properties;

	if (type === 'removeFilter'){
		const entry = findFilterEntry(selectedNodeData);
		if (entry) window.graphView.$server.removeFromFilter(entry.label, entry.property, String(p[entry.property]));
		reset = true;
	}

	if (type === 'players'){
		loadAndAdd(`/api/gameinfos/${p.gameId}`, 'Game', 'gameId', p.gameId);
		reset = true;
	}
	if (type === 'scores') window.graphView.$server.openScores(String(p.gameId));
	if (type === 'details') window.graphView.$server.openGameDetails(String(p.gameId), p.name || '');
	if (type === 'active'){
		loadAndAdd(`/api/active/${p.name}`, 'Player', 'accountid', p.accountid);
		reset = true;
	}
	if (type === 'history'){
		loadAndAdd(`/api/history/${p.accountid}`, 'Player', 'accountid', p.accountid);
		reset = true;
	}
	// archive downloads can take minutes and don't change the graph, so only report the result
	if (type === 'archive'){
		fetch(`/api/archive/${p.gameId}`).then(res => res.text()).then(alert);
	}
	if (type === 'archiveFinished'){
		fetch(`/api/archive/finished/${p.name}`).then(res => res.text()).then(alert);
	}
	// the analysis of the last finished games takes some seconds, then it opens as tab on the right
	if (type === 'playerAnalysis'){
		document.body.style.cursor = 'wait';
		fetch(`/api/playeranalysis/${encodeURIComponent(p.name)}`).then(res => {
			document.body.style.cursor = '';
			if (res.ok) window.graphView.$server.openPlayerAnalysis(p.name);
			else res.text().then(text => alert('Spieleranalyse fehlgeschlagen: ' + text));
		});
	}
	if (['archive', 'archiveFinished', 'playerAnalysis', 'scores', 'details'].includes(type)){
		document.getElementById('player-context-menu').style.display = 'none';
		document.getElementById('game-context-menu').style.display = 'none';
	}

	if (reset){
		document.getElementById('player-context-menu').style.display = 'none';
		document.getElementById('game-context-menu').style.display = 'none';
	}
}

	""";
	}

	/*

	
	// 'viz' ist deine Neovis-Instanz
	viz.registerOnEvent("clickNode", (event) => {
	    const nodeId = event.node.id; // Die interne ID oder ein Property
	    
	    // Neues Query aufbauen: Zeige alles, was mit diesem Knoten verbunden ist
	    const newQuery = `MATCH (n)-[r]-(m) WHERE id(n) = ${nodeId} RETURN n, r, m`;
	    
	    // Den Graphen mit dem neuen Query aktualisieren
	    viz.renderWithCypher(newQuery);
	});

	function selectPlayer(playerName) {
	    const query = `MATCH (p:Player {name: '${playerName}'})-[r]->(m) RETURN p, r, m`;
	    viz.renderWithCypher(query);
	}
	
	Zusammenfassung für dein Vorhaben:
		Event: clickNode registrieren.

		Aktion: Das angeklickte Element identifizieren (z. B. node.properties.name).

		Update: viz.renderWithCypher("MATCH ...") ausführen.	 */
	private String createNeo4JSection() {
		return """
		neo4j: {
		    serverUrl: __NEO4J_URI__,
		    serverUser: __NEO4J_USER__,
		    serverPassword: __NEO4J_PASSWORD__,
            driverConfig: { encrypted: false }
		},""";
	}

	/**
	 * neovis connects from the browser, so the connection data from the spring config
	 * (spring.neo4j.*, password in planets-credentials.properties) is inserted as JS strings.
	 */
	private String withNeo4jConfig(String script) {
		Gson gson = new Gson();
		return script
				.replace("__NEO4J_URI__", neo4jUriScript(gson.toJson(neo4jUri)))
				.replace("__NEO4J_USER__", gson.toJson(neo4jUser))
				.replace("__NEO4J_PASSWORD__", gson.toJson(neo4jPassword))
				.replace("__INITIAL_CYPHER__", gson.toJson(currentCypher()));
	}

	/**
	 * JS expression for the address of Neo4j: on a http page the configured one. On a https page the
	 * browser refuses unencrypted connections, so there the graph uses the address of the page
	 * itself; the reverse proxy passes these websockets on to Neo4j (see deploy/planetswitch.caddy).
	 */
	static String neo4jUriScript(String configuredUri) {
		return "(window.location.protocol === \"https:\""
				+ " ? \"bolt://\" + window.location.hostname + \":\" + (window.location.port || \"443\")"
				+ " : " + configuredUri + ")";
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
		return """
	<div>
    <div id="game-context-menu">
        <li onclick="handleMenuAction('players')">Spieler laden</li>
        <li onclick="handleMenuAction('scores')">🌐 Scores öffnen</li>
        <li onclick="handleMenuAction('details')">📋 Details anzeigen</li>
        <li onclick="handleMenuAction('archive')">Archiv laden</li>
        <li class="filter-remove" onclick="handleMenuAction('removeFilter')">Aus Filter entfernen</li>
    </div>
    <div id="player-context-menu">
        <li onclick="handleMenuAction('active')">Aktive Spiele laden</li>
        <li onclick="handleMenuAction('history')">History laden</li>
        <li onclick="handleMenuAction('archiveFinished')">Beendete Spiele archivieren</li>
        <li onclick="handleMenuAction('playerAnalysis')">Spieleranalyse</li>
        <li class="filter-remove" onclick="handleMenuAction('removeFilter')">Aus Filter entfernen</li>
    </div>		
	</div>
    """;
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

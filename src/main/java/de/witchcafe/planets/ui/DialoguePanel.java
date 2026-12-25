package de.witchcafe.planets.ui;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.data.renderer.LitRenderer;
import com.vaadin.flow.shared.Registration;

import de.witchcafe.planets.DialogueReview;
import de.witchcafe.planets.DialogueReview.Finding;
import de.witchcafe.planets.DialogueReview.Review;
import de.witchcafe.planets.DossierRequestService;
import de.witchcafe.planets.DossierRequestService.Request;
import de.witchcafe.planets.GameAnalysis;
import de.witchcafe.planets.GameAnalysis.Message;
import de.witchcafe.planets.GameAnalysisService;
import de.witchcafe.planets.PlayerDeepAnalysis;
import de.witchcafe.planets.PlayerDeepAnalysis.DeepGame;

/**
 * The tab "Dialoge" of the player analysis: all messages of one game in the order they were written, and
 * the review of contradictions and oddities (tools/dialogue.py), which a button requests. The games are
 * those of the dossier shown by {@link PlayerDeepAnalysisPanel}.
 */
class DialoguePanel extends VerticalLayout {

	private static final String ALL_PARTNERS = "alle Mitspieler";

	private final String username;
	private final GameAnalysisService service;
	private final DossierRequestService requestService;
	private final boolean canRequest;
	/** the dossier shown, null if there is none yet */
	private PlayerDeepAnalysis shown;
	private final VerticalLayout content = new VerticalLayout();
	/** ends the waiting for the open request, if there is one */
	private Runnable waiting;

	DialoguePanel(String username, GameAnalysisService service, DossierRequestService requestService, boolean canRequest) {
		this.username = username;
		this.service = service;
		this.requestService = requestService;
		this.canRequest = canRequest;
		setPadding(false);
		content.setPadding(false);
	}

	/** reads the dossier again; game, filters and scroll position stay if it has not changed */
	void refresh() {
		PlayerDeepAnalysis deep = service.findDeep(username).orElse(null);
		if (deep != null && deep.equals(shown)) {
			return;
		}
		shown = deep;
		stopWaiting();
		removeAll();
		if (deep == null || deep.games().isEmpty()) {
			add(new Paragraph(String.format("Für %s gibt es noch keine Dialoge. Sie entstehen zusammen mit dem Dossier "
					+ "im Tab „Vertiefung“.", username)));
			return;
		}
		Select<DeepGame> game = new Select<>();
		game.setLabel("Spiel");
		game.setWidth("min(100%, 40em)");
		game.setItemLabelGenerator(DialoguePanel::describe);
		game.setItems(deep.games());
		game.addValueChangeListener(event -> show(event.getValue()));
		add(game, content);
		game.setValue(deep.games().get(0));
	}

	private static String describe(DeepGame game) {
		return String.format("%s – %s – %d Nachrichten", game.getLabel(), TopOfficerChartView.raceLabel(game.race()),
				game.communication().sent() + game.communication().received());
	}

	@Override
	protected void onDetach(DetachEvent event) {
		// also closes the waiting when the tab goes; the next refresh shows the result
		if (waiting != null) {
			stopWaiting();
			shown = null;
		}
	}

	private void show(DeepGame game) {
		stopWaiting();
		content.removeAll();
		GameAnalysis analysis = service.find(game.gameId(), game.slot(), username).orElse(null);
		List<Message> messages = analysis == null ? List.of()
				: analysis.messages().stream().filter(message -> !message.text().isBlank()).toList();
		if (messages.isEmpty()) {
			content.add(new Paragraph(analysis == null ? "Die Spielanalyse zu diesem Spiel fehlt."
					: "In diesem Spiel wurden keine Nachrichten gewechselt."));
			return;
		}
		Review review = service.findDialogue(game.gameId(), game.slot(), username).map(DialogueReview::review).orElse(null);
		MessageList list = new MessageList(messages, review == null ? List.of() : review.findings(), strategyTexts(game));
		if (canRequest) {
			content.add(createRequestRow(game, review));
		}
		if (review != null) {
			content.add(createReview(review, list));
		}
		content.add(new H4("Nachrichten in zeitlicher Reihenfolge"));
		if (messages.stream().anyMatch(message -> message.id() == null)) {
			Span hint = new Span("Innerhalb eines Zugs stehen hier noch die erhaltenen vor den eigenen Nachrichten; "
					+ "die genaue Reihenfolge kommt mit der Bewertung.");
			hint.getStyle().set("color", "var(--lumo-secondary-text-color)");
			content.add(hint);
		}
		content.add(list);
	}

	private Set<String> strategyTexts(DeepGame game) {
		return shown.strategyQuotes().stream().filter(quote -> quote.gameId() == game.gameId())
				.map(quote -> quote.turn() + ":" + quote.text()).collect(Collectors.toSet());
	}

	private HorizontalLayout createRequestRow(DeepGame game, Review review) {
		Button start = new Button(review == null ? "Dialoge bewerten lassen" : "Neu bewerten lassen");
		start.setTooltipText("Aletheia sucht Widersprüche und Auffälligkeiten und vergleicht die Aussagen mit den Zugdaten, "
				+ "dauert ein bis drei Minuten");
		if (review == null) {
			start.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
		}
		Span state = new Span();
		state.getStyle().set("color", "var(--lumo-secondary-text-color)");
		Runnable showState = () -> {
			Request request = requestService.findDialogue(game.gameId(), game.slot(), username).orElse(null);
			start.setEnabled(request == null || !request.isOpen());
			state.setText(request == null || "done".equals(request.state()) ? "" : PlayerDeepAnalysisPanel.describe(request));
		};
		showState.run();
		start.addClickListener(event -> {
			try {
				requestService.requestDialogue(game.gameId(), game.slot(), username);
				showState.run();
				waitForRequest(game, showState);
			}
			catch (IOException exc) {
				Notification.show("Auftrag nicht gespeichert: " + exc.getMessage(), 8000, Notification.Position.MIDDLE);
			}
		});
		if (isRequestOpen(game)) {
			waitForRequest(game, showState);
		}
		HorizontalLayout row = new HorizontalLayout(start, state);
		row.setAlignItems(FlexComponent.Alignment.BASELINE);
		return row;
	}

	private boolean isRequestOpen(DeepGame game) {
		return requestService.findDialogue(game.gameId(), game.slot(), username).filter(Request::isOpen).isPresent();
	}

	/** follows the open request and shows the game again when it is finished */
	private void waitForRequest(DeepGame game, Runnable showState) {
		stopWaiting();
		UI ui = UI.getCurrent();
		PlayerDeepAnalysisPanel.poll(ui, 1);
		Registration registration = ui.addPollListener(event -> {
			if (isRequestOpen(game)) {
				showState.run();
			}
			else {
				show(game);
			}
		});
		waiting = () -> {
			registration.remove();
			PlayerDeepAnalysisPanel.poll(ui, -1);
		};
	}

	private void stopWaiting() {
		if (waiting != null) {
			Runnable stop = waiting;
			waiting = null;
			stop.run();
		}
	}

	private static VerticalLayout createReview(Review review, MessageList list) {
		VerticalLayout layout = new VerticalLayout(new H4("Widersprüche und Auffälligkeiten"));
		layout.setPadding(false);
		layout.setSpacing(false);
		review.summary().forEach(paragraph -> layout.add(new Paragraph(paragraph)));
		if (review.findings().isEmpty()) {
			layout.add(new Span("Keine Widersprüche oder Auffälligkeiten gefunden."));
			return layout;
		}
		UnorderedList findings = new UnorderedList();
		for (Finding finding : review.findings()) {
			Span title = new Span(String.format("%s (%s, %s): %s", finding.kind(), finding.player(), finding.confidence(),
					finding.title()));
			title.getStyle().set("font-weight", "600");
			Paragraph text = new Paragraph(finding.text());
			text.getStyle().set("margin", "0");
			HorizontalLayout sources = new HorizontalLayout(new Span("Nachrichten:"));
			sources.setWrap(true);
			finding.messages().forEach(id -> list.find(id).ifPresent(message -> {
				Button jump = new Button(String.format("Zug %d %s %s", message.turn(), isOwn(message) ? "an" : "von",
						partners(message)), event -> list.jumpTo(message));
				jump.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
				sources.add(jump);
			}));
			ListItem item = new ListItem(title, text, sources);
			item.getStyle().set("margin-bottom", "var(--lumo-space-s)");
			findings.add(item);
		}
		Span written = new Span("Bewertet von Aletheia am " + review.written().replace('T', ' ').substring(0, 16));
		written.getStyle().set("color", "var(--lumo-secondary-text-color)");
		layout.add(findings, written);
		return layout;
	}

	/** the messages below each other, own ones indented, with filters; findings are noted at their messages */
	private static class MessageList extends VerticalLayout {

		private static final String TEMPLATE = """
				<div style="white-space: normal; margin-left: ${item.own ? '4em' : '0'}; margin-right: ${item.own ? '0' : '4em'}">
				<div style="color: var(--lumo-secondary-text-color); font-size: var(--lumo-font-size-s)">${item.head}</div>
				<div style="white-space: pre-wrap; overflow-wrap: anywhere">${item.text}</div>
				<div style="color: var(--lumo-error-text-color); font-size: var(--lumo-font-size-s)">${item.findings}</div>
				</div>""";

		private final List<Message> messages;
		private final Grid<Message> grid = new Grid<>();
		private final Select<String> partner = new Select<>();
		private final Checkbox strategyOnly = new Checkbox("nur Pläne und Strategien");
		private final Checkbox findingsOnly = new Checkbox("nur mit Befund");
		private List<Message> visible = List.of();

		MessageList(List<Message> messages, List<Finding> findings, Set<String> strategyTexts) {
			this.messages = messages;
			setPadding(false);
			Map<Long, String> notes = new HashMap<>();
			findings.forEach(finding -> new HashSet<>(finding.messages())
					.forEach(id -> notes.merge(id, finding.kind() + ": " + finding.title(), (a, b) -> a + " · " + b)));

			partner.setLabel("Mitspieler");
			partner.setItems(Stream.concat(Stream.of(ALL_PARTNERS), messages.stream().flatMap(message -> message.recipients().stream())
					.distinct().sorted(String.CASE_INSENSITIVE_ORDER)).toList());
			partner.setValue(ALL_PARTNERS);
			findingsOnly.setVisible(!notes.isEmpty());
			Span count = new Span();

			grid.addThemeVariants(GridVariant.LUMO_NO_BORDER, GridVariant.LUMO_WRAP_CELL_CONTENT);
			grid.setHeight("70vh");
			grid.setSelectionMode(Grid.SelectionMode.NONE);
			grid.addColumn(LitRenderer.<Message>of(TEMPLATE)
					.withProperty("own", DialoguePanel::isOwn)
					.withProperty("head", message -> String.format("Zug %d · %s %s", message.turn(), isOwn(message) ? "an" : "von",
							String.join(", ", message.recipients().stream().distinct().toList())))
					.withProperty("text", Message::text)
					.withProperty("findings", message -> message.id() == null ? "" : notes.getOrDefault(message.id(), "")));

			Runnable filter = () -> {
				visible = messages.stream()
						.filter(message -> ALL_PARTNERS.equals(partner.getValue()) || message.recipients().contains(partner.getValue()))
						.filter(message -> !strategyOnly.getValue() || strategyTexts.contains(message.turn() + ":" + message.text()))
						.filter(message -> !findingsOnly.getValue() || message.id() != null && notes.containsKey(message.id()))
						.toList();
				grid.setItems(visible);
				count.setText(String.format("%d von %d Nachrichten", visible.size(), messages.size()));
			};
			partner.addValueChangeListener(event -> filter.run());
			strategyOnly.addValueChangeListener(event -> filter.run());
			findingsOnly.addValueChangeListener(event -> filter.run());
			filter.run();
			HorizontalLayout filters = new HorizontalLayout(partner, strategyOnly, findingsOnly, count);
			filters.setAlignItems(FlexComponent.Alignment.BASELINE);
			filters.setWrap(true);
			add(filters, grid);
		}

		Optional<Message> find(long id) {
			return messages.stream().filter(message -> message.id() != null && message.id() == id).findFirst();
		}

		/** scrolls to the message; filters that hide it are switched off */
		void jumpTo(Message target) {
			if (!visible.contains(target)) {
				partner.setValue(ALL_PARTNERS);
				strategyOnly.setValue(false);
				findingsOnly.setValue(false);
			}
			grid.scrollToIndex(visible.indexOf(target));
			grid.scrollIntoView();
		}
	}

	/** the first two names, for buttons */
	private static String partners(Message message) {
		List<String> names = message.recipients().stream().distinct().toList();
		return names.size() <= 2 ? String.join(", ", names) : String.format("%s und %d weitere", names.get(0), names.size() - 1);
	}

	private static boolean isOwn(Message message) {
		return "out".equals(message.direction());
	}
}

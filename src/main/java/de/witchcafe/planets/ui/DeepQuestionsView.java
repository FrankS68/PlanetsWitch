package de.witchcafe.planets.ui;

import java.util.List;
import java.util.Optional;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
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
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;

import de.witchcafe.auth.AppRoles;
import de.witchcafe.base.ui.component.NarrowScreen;
import de.witchcafe.planets.DeepQuestion;
import de.witchcafe.planets.DeepQuestionService;
import de.witchcafe.planets.GameAnalysisService;
import de.witchcafe.planets.PlayerDeepAnalysis;
import de.witchcafe.planets.PlayerDeepAnalysis.Answer;

/**
 * The questions the deep player analyses (dossiers) answer: the automatic ones from the numbers
 * of tools/player_deep_analysis.py and the ones Aletheia answers per dossier. New questions added
 * here are answered by Aletheia in her next daily runs. Only for admins.
 */
@Route("vertiefung-fragen")
@PageTitle("Vertiefungsfragen")
@RolesAllowed(AppRoles.ADMIN)
@Menu(order = 0.5, icon = "vaadin:question-circle-o", title = "Vertiefungsfragen")
public class DeepQuestionsView extends VerticalLayout implements BeforeEnterObserver {

	private record Row(PlayerDeepAnalysis dossier, Optional<Answer> answer) {
	}

	private final DeepQuestionService questionService;
	private final GameAnalysisService analysisService;
	private final AnalysisTabs analysisTabs;
	private final Grid<DeepQuestion> grid = new Grid<>();
	private final Span dossiersLine = new Span();
	private final VerticalLayout answerArea = new VerticalLayout();
	private List<PlayerDeepAnalysis> dossiers = List.of();

	DeepQuestionsView(DeepQuestionService questionService, GameAnalysisService analysisService, AnalysisTabs analysisTabs) {
		this.questionService = questionService;
		this.analysisService = analysisService;
		this.analysisTabs = analysisTabs;

		add(new H3("Fragen der Vertiefung"));
		add(new Paragraph("Jedes Dossier (Tab „Vertiefung“ einer Spieleranalyse) beantwortet diese Fragen. "
				+ "Die automatischen beantworten die Zahlen der Auswertung, die übrigen beantwortet Aletheia aus den "
				+ "Nachrichten und Spielverläufen. Die App frischt die Dossiers jeden Morgen um 05:30 mit neu beendeten "
				+ "Spielen auf. Aletheia beantwortet bei ihrem täglichen Lauf um 09:30 neue Fragen und erneuert "
				+ "veraltete Antworten, höchstens 3 Dossiers pro Lauf. Für ein einzelnes Dossier startest du sie mit "
				+ "dem Knopf im Tab „Vertiefung“."));
		dossiersLine.getStyle().set("color", "var(--lumo-secondary-text-color)");
		add(dossiersLine);

		TextArea text = new TextArea("Neue Frage an Aletheia");
		text.setPlaceholder("z. B. Wie verhält er sich gegenüber Spielern, die deutlich schwächer sind?");
		text.setWidth("40em");
		text.setMaxLength(500);
		Button addButton = new Button("Frage hinzufügen", event -> {
			if (text.getValue().isBlank()) {
				return;
			}
			DeepQuestion question = questionService.add(text.getValue());
			text.clear();
			refresh();
			grid.select(question);
			Notification.show("Frage hinzugefügt. Aletheia beantwortet sie ab ihrem nächsten Lauf.", 4000,
					Notification.Position.BOTTOM_START);
		});
		addButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
		HorizontalLayout addRow = new HorizontalLayout(text, addButton);
		addRow.setAlignItems(FlexComponent.Alignment.BASELINE);
		add(addRow);

		grid.addColumn(DeepQuestion::text).setHeader("Frage").setFlexGrow(1);
		Grid.Column<DeepQuestion> answeredBy = grid.addColumn(question -> question.isAuto() ? "automatisch: " + question.section() : "Aletheia")
				.setHeader("Beantwortet durch").setAutoWidth(true).setFlexGrow(0);
		Grid.Column<DeepQuestion> origin = grid.addColumn(question -> ("frank".equals(question.origin()) ? "Frank, " : "Standard, ") + question.added())
				.setHeader("Herkunft").setAutoWidth(true).setFlexGrow(0);
		Grid.Column<DeepQuestion> state = grid.addColumn(this::status).setHeader("Stand").setAutoWidth(true).setFlexGrow(0);
		grid.addComponentColumn(question -> {
			Checkbox active = new Checkbox(question.active());
			active.setEnabled(!question.isAuto());
			active.setTooltipText(question.isAuto() ? "Automatische Fragen gehören zur Auswertung"
					: "Inaktive Fragen beantwortet Aletheia nicht mehr; vorhandene Antworten bleiben");
			active.addValueChangeListener(event -> {
				questionService.setActive(question.id(), event.getValue());
				refresh();
			});
			return active;
		}).setHeader("Aktiv").setAutoWidth(true).setFlexGrow(0);
		grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES, GridVariant.LUMO_WRAP_CELL_CONTENT);
		NarrowScreen.hideColumns(grid, List.of(answeredBy, origin, state));
		grid.setAllRowsVisible(true);
		grid.addSelectionListener(event -> showAnswers(event.getFirstSelectedItem().orElse(null)));
		add(new Span("Klick auf eine Frage zeigt die Antworten aus allen Dossiers."), grid);

		answerArea.setPadding(false);
		add(answerArea);
	}

	@Override
	public void beforeEnter(BeforeEnterEvent event) {
		refresh();
	}

	private void refresh() {
		dossiers = analysisService.findAllDeep();
		dossiersLine.setText(dossiers.isEmpty() ? "Noch keine Dossiers. Eine Vertiefung erzeugst du im Tab „Vertiefung“ einer Spieleranalyse."
				: "Dossiers: " + String.join(", ", dossiers.stream().map(dossier -> String.format("%s (Daten seit %s)",
						dossier.username(), day(dossier.dataSince()))).toList()));
		DeepQuestion selected = grid.asSingleSelect().getValue();
		List<DeepQuestion> questions = questionService.findAll();
		grid.setItems(questions);
		if (selected != null) {
			questions.stream().filter(question -> question.id().equals(selected.id())).findFirst().ifPresent(grid::select);
		}
	}

	private static String day(String timestamp) {
		return timestamp == null ? "?" : timestamp.substring(0, Math.min(10, timestamp.length()));
	}

	private String status(DeepQuestion question) {
		if (dossiers.isEmpty()) {
			return "–";
		}
		if (question.isAuto()) {
			return String.format("in allen %d Dossiers", dossiers.size());
		}
		long current = dossiers.stream().filter(dossier -> dossier.answer(question.id()).filter(dossier::isCurrent).isPresent()).count();
		long outdated = dossiers.stream().filter(dossier -> dossier.answer(question.id()).filter(answer -> !dossier.isCurrent(answer)).isPresent()).count();
		long open = dossiers.size() - current - outdated;
		return String.format("%d beantwortet, %d veraltet, %d offen%s", current, outdated, open, question.active() ? "" : " (inaktiv)");
	}

	private void showAnswers(DeepQuestion question) {
		answerArea.removeAll();
		if (question == null) {
			return;
		}
		answerArea.add(new H4(question.text()));
		if (question.isAuto()) {
			answerArea.add(new Span(String.format("Steht in jedem Dossier im Abschnitt „%s“. Klick auf einen Spieler öffnet seine Analyse.",
					question.section())));
		}
		Grid<Row> answers = new Grid<>();
		answers.addColumn(row -> row.dossier().username()).setHeader("Spieler").setAutoWidth(true).setFlexGrow(0);
		if (!question.isAuto()) {
			answers.addColumn(row -> row.answer().map(answer -> row.dossier().isCurrent(answer)
					? "aktuell (" + day(answer.answered()) + ")" : "veraltet (" + day(answer.answered()) + ")").orElse("offen"))
					.setHeader("Stand").setAutoWidth(true).setFlexGrow(0);
			answers.addColumn(row -> row.answer().map(Answer::text).orElse("")).setHeader("Antwort von Aletheia").setFlexGrow(1);
		}
		answers.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_WRAP_CELL_CONTENT);
		answers.setAllRowsVisible(true);
		answers.setItems(dossiers.stream().map(dossier -> new Row(dossier, dossier.answer(question.id()))).toList());
		answers.addItemClickListener(event -> analysisService.findAllPlayers().stream()
				.filter(player -> player.username().equalsIgnoreCase(event.getItem().dossier().username()))
				.findFirst().ifPresent(analysisTabs::open));
		answerArea.add(answers);
	}
}

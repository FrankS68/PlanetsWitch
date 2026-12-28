package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.data;
import static de.witchcafe.i18n.Texts.t;

import de.witchcafe.i18n.TranslatedTitle;
import java.util.List;
import java.util.Optional;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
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
@RolesAllowed(AppRoles.ADMIN)
@Menu(order = 0.5, icon = "vaadin:question-circle-o", title = "Vertiefungsfragen")
public class DeepQuestionsView extends VerticalLayout implements TranslatedTitle, BeforeEnterObserver {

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

		add(new H3(t("questions.title")));
		add(new Paragraph(t("questions.intro")));
		dossiersLine.getStyle().set("color", "var(--lumo-secondary-text-color)");
		add(dossiersLine);

		TextArea text = new TextArea(t("questions.new"));
		text.setPlaceholder(t("questions.example"));
		text.setWidth("40em");
		text.setMaxLength(500);
		Button addButton = new Button(t("questions.add"), event -> {
			if (text.getValue().isBlank()) {
				return;
			}
			DeepQuestion question = questionService.add(text.getValue());
			text.clear();
			refresh();
			grid.select(question);
			Notification.show(t("questions.added"), 4000,
					Notification.Position.BOTTOM_START);
		});
		addButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
		HorizontalLayout addRow = new HorizontalLayout(text, addButton);
		addRow.setAlignItems(FlexComponent.Alignment.BASELINE);
		add(addRow);

		Grid.Column<DeepQuestion> questionText = grid.addColumn(question -> data(question.text())).setHeader(t("questions.question")).setFlexGrow(1);
		Grid.Column<DeepQuestion> answeredBy = grid.addColumn(question -> question.isAuto() ? t("questions.automatic", data(question.section())) : "Aletheia")
				.setHeader(t("questions.answeredBy")).setWidth("10rem").setFlexGrow(0);
		Grid.Column<DeepQuestion> origin = grid.addColumn(question -> "frank".equals(question.origin()) ? "Frank, " + unbroken(question.added())
				: t("questions.standard", unbroken(question.added())))
				.setHeader(t("questions.origin")).setWidth("6.5rem").setFlexGrow(0);
		Grid.Column<DeepQuestion> state = grid.addColumn(this::status).setHeader(t("common.state")).setWidth("8.5rem").setFlexGrow(0);
		grid.addComponentColumn(question -> {
			Checkbox active = new Checkbox(question.active());
			active.setEnabled(!question.isAuto());
			active.setTooltipText(question.isAuto() ? t("questions.autoHint")
					: t("questions.activeHint"));
			active.addValueChangeListener(event -> {
				questionService.setActive(question.id(), event.getValue());
				refresh();
			});
			return active;
		}).setHeader(t("questions.active")).setAutoWidth(true).setFlexGrow(0);
		grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES, GridVariant.LUMO_WRAP_CELL_CONTENT);
		NarrowScreen.hideColumns(grid, List.of(answeredBy, origin, state));
		keepReadable(questionText);
		grid.setAllRowsVisible(true);
		grid.addSelectionListener(event -> showAnswers(event.getFirstSelectedItem().orElse(null)));
		add(new Span(t("questions.clickHint")), grid);

		answerArea.setPadding(false);
		add(answerArea);
	}

	@Override
	public void beforeEnter(BeforeEnterEvent event) {
		refresh();
	}

	private void refresh() {
		dossiers = analysisService.findAllDeep();
		dossiersLine.setText(dossiers.isEmpty() ? t("questions.noDossiers")
				: t("questions.dossiers", String.join(", ", dossiers.stream().map(dossier -> t("questions.dossier",
						dossier.username(), day(dossier.dataSince()))).toList())));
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
			return t("questions.inAll", dossiers.size());
		}
		long current = dossiers.stream().filter(dossier -> dossier.answer(question.id()).filter(dossier::isCurrent).isPresent()).count();
		long outdated = dossiers.stream().filter(dossier -> dossier.answer(question.id()).filter(answer -> !dossier.isCurrent(answer)).isPresent()).count();
		long open = dossiers.size() - current - outdated;
		return t(question.active() ? "questions.status" : "questions.statusInactive", current, outdated, open);
	}

	/** keeps dates in the text from being wrapped at their hyphens */
	private static String unbroken(String text) {
		return text == null ? "" : text.replace('-', '\u2011');
	}

	private static String answerState(Row row) {
		return row.answer().map(answer -> t(row.dossier().isCurrent(answer) ? "questions.current" : "questions.outdated", day(answer.answered())))
				.orElse(t("questions.open"));
	}

	private static Div secondary(String text) {
		Div div = new Div(text);
		div.getStyle().set("color", "var(--lumo-secondary-text-color)").set("font-size", "var(--lumo-font-size-xs)");
		return div;
	}

	/** the column with the long text takes the rest of the width, but never less than this; then the table scrolls sideways */
	private static <T> void keepReadable(Grid.Column<T> column) {
		NarrowScreen.observe(column.getGrid(), narrow -> column.setWidth(narrow ? "10rem" : "18rem"));
	}

	private void showAnswers(DeepQuestion question) {
		answerArea.removeAll();
		if (question == null) {
			return;
		}
		answerArea.add(new H4(data(question.text())));
		if (question.isAuto()) {
			answerArea.add(new Span(t("questions.inSection",
					data(question.section()))));
		}
		Grid<Row> answers = new Grid<>();
		Grid.Column<Row> name = answers.addColumn(row -> row.dossier().username()).setHeader(t("common.player")).setAutoWidth(true).setFlexGrow(0);
		if (!question.isAuto()) {
			Grid.Column<Row> state = answers.addColumn(DeepQuestionsView::answerState).setHeader(t("common.state")).setAutoWidth(true).setFlexGrow(0);
			// phones: one column for both, so that the answer gets the space
			Grid.Column<Row> playerAndState = answers.addComponentColumn(row -> new Div(new Div(row.dossier().username()), secondary(unbroken(answerState(row)))))
					.setHeader(t("common.player")).setWidth("7rem").setFlexGrow(0);
			Grid.Column<Row> text = answers.addColumn(row -> row.answer().map(Answer::text).orElse("")).setHeader(t("questions.answer")).setFlexGrow(1);
			NarrowScreen.switchColumns(answers, List.of(name, state), List.of(playerAndState));
			keepReadable(text);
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

package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.t;

import de.witchcafe.i18n.TranslatedTitle;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.PermitAll;

import de.witchcafe.planets.PlayerMatrixService;

/**
 * Shows for one game which of its players have played together before; selecting a cell lists the
 * shared games. Not in the menu, the matrix is also a tab of the game details. The game can be given in the address, e.g. /playermatrix?game=689819
 * Idea: player-affinity-tool by derblondehans.
 */
@Route("playermatrix")
@PermitAll
public class PlayerMatrixView extends VerticalLayout implements TranslatedTitle, BeforeEnterObserver {

	private final TextField gameField = new TextField(t("common.gameId"));
	private final Button loadButton = new Button(t("matrix.load"));
	private final Span status = new Span();
	private final PlayerMatrixPanel matrix;

	PlayerMatrixView(PlayerMatrixService matrixService, AnalysisTabs analysisTabs) {
		matrix = new PlayerMatrixPanel(matrixService, analysisTabs::openGame);
		gameField.setAllowedCharPattern("[0-9]");
		gameField.setPlaceholder(t("matrix.example"));
		loadButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
		loadButton.addClickListener(event -> open());
		loadButton.addClickShortcut(Key.ENTER);
		HorizontalLayout form = new HorizontalLayout(gameField, loadButton, status);
		form.setAlignItems(FlexComponent.Alignment.BASELINE);
		add(form, new Span(t("matrix.intro")), matrix);
	}

	@Override
	public void beforeEnter(BeforeEnterEvent event) {
		event.getLocation().getQueryParameters().getSingleParameter("game")
				.filter(id -> id.matches("\\d{1,10}")).ifPresent(id -> {
					gameField.setValue(id);
					load(id);
				});
	}

	private void open() {
		String id = gameField.getValue().strip();
		if (!id.matches("\\d{1,10}")) {
			status.setText(t("matrix.enterId"));
			return;
		}
		UI.getCurrent().getPage().getHistory().replaceState(null, "playermatrix?game=" + id);
		load(id);
	}

	private void load(String id) {
		loadButton.setEnabled(false);
		status.setText("");
		matrix.load(id, () -> loadButton.setEnabled(true));
	}
}

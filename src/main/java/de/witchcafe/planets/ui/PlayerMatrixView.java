package de.witchcafe.planets.ui;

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
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.auth.AnonymousAllowed;

import de.witchcafe.planets.PlayerMatrixService;

/**
 * Shows for one game which of its players have played together before; selecting a cell lists the
 * shared games. The game can be given in the address, e.g. /playermatrix?game=689819
 * Idea: player-affinity-tool by derblondehans.
 */
@Route("playermatrix")
@PageTitle("Spieler-Matrix")
@AnonymousAllowed
@Menu(order = 0, icon = "vaadin:grid", title = "Spieler-Matrix")
public class PlayerMatrixView extends VerticalLayout implements BeforeEnterObserver {

	private final TextField gameField = new TextField("Spiel-ID");
	private final Button loadButton = new Button("Matrix laden");
	private final Span status = new Span();
	private final PlayerMatrixPanel matrix;

	PlayerMatrixView(PlayerMatrixService matrixService) {
		matrix = new PlayerMatrixPanel(matrixService);
		gameField.setAllowedCharPattern("[0-9]");
		gameField.setPlaceholder("z. B. 689819");
		loadButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
		loadButton.addClickListener(event -> open());
		loadButton.addClickShortcut(Key.ENTER);
		HorizontalLayout form = new HorizontalLayout(gameField, loadButton, status);
		form.setAlignItems(FlexComponent.Alignment.BASELINE);
		add(form, new Span("Lädt die Spieler und ihre Historien direkt von planets.nu. Gespeichert wird nichts."), matrix);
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
			status.setText("Bitte eine Spiel-ID eingeben");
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

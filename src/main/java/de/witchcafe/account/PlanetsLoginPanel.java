package de.witchcafe.account;

import static de.witchcafe.i18n.Texts.t;

import java.util.List;
import java.util.stream.Collectors;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;

import de.witchcafe.auth.domain.AppUser;
import de.witchcafe.i18n.TextException;

/** For admins: turn the login with planets.nu name and password on or off. */
public class PlanetsLoginPanel extends VerticalLayout {

    private final PlanetsLoginSwitch planetsLogin;

    public PlanetsLoginPanel(PlanetsLoginSwitch planetsLogin) {
        this.planetsLogin = planetsLogin;
        setPadding(false);
        boolean on = planetsLogin.isOn();
        add(new H2(t("planetsLogin.title")), new Paragraph(t(on ? "planetsLogin.on" : "planetsLogin.off")));
        Button button = new Button(t(on ? "planetsLogin.turnOff" : "planetsLogin.turnOn"));
        button.addThemeVariants(ButtonVariant.LUMO_SMALL);
        if (on) {
            List<AppUser> others = planetsLogin.otherAdmins();
            button.addThemeVariants(ButtonVariant.LUMO_ERROR);
            button.addClickListener(event -> confirmTurnOff(others));
            if (others.isEmpty()) {
                button.setEnabled(false);
                add(new Paragraph(t("planetsLogin.noOtherAdmin")));
            }
        } else {
            button.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            button.addClickListener(event -> change(planetsLogin::turnOn));
        }
        add(button);
    }

    private void confirmTurnOff(List<AppUser> others) {
        ConfirmDialog dialog = new ConfirmDialog();
        dialog.setHeader(t("planetsLogin.turnOff"));
        dialog.setText(t("planetsLogin.confirm", others.stream()
                .map(user -> user.getName() + " (" + user.getProvider() + ")").collect(Collectors.joining(", "))));
        dialog.setCancelable(true);
        dialog.setCancelText(t("wish.cancel"));
        dialog.setConfirmText(t("planetsLogin.turnOff"));
        dialog.setConfirmButtonTheme("error primary");
        dialog.addConfirmListener(event -> change(planetsLogin::turnOff));
        dialog.open();
    }

    private void change(Runnable change) {
        try {
            change.run();
            // the list of login buttons on the same page depends on it
            UI.getCurrent().getPage().reload();
        } catch (TextException e) {
            Notification.show(e.getMessage(), 8000, Notification.Position.MIDDLE)
                    .addThemeVariants(NotificationVariant.LUMO_ERROR);
        }
    }
}

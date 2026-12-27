package de.witchcafe.feedback;

import static de.witchcafe.i18n.Texts.t;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.Autocomplete;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;

import de.witchcafe.feedback.VikunjaClient.VikunjaException;

/** Where "Das ist doof" sends the wishes, for admins. The stored token is never shown again. */
public class VikunjaPanel extends VerticalLayout {

    final TextField url = new TextField(t("vikunja.address"));
    final TextField project = new TextField(t("vikunja.project"));
    final PasswordField token = new PasswordField(t("vikunja.token"));
    final Button forget = new Button(t("vikunja.forget"));
    final Button test = new Button(t("vikunja.test"));
    final Button save = new Button(t("common.save"));

    private final WishService wishes;

    public VikunjaPanel(WishService wishes) {
        this.wishes = wishes;
        setMaxWidth("640px");
        VikunjaSettings settings = wishes.settings();

        Paragraph intro = new Paragraph(t("vikunja.intro"));

        url.setWidthFull();
        url.setPlaceholder("https://vikunja.fritz.box");
        url.setValue(settings.getBaseUrl());
        project.setWidthFull();
        project.setPlaceholder(t("vikunja.projectPlaceholder"));
        project.setHelperText(t("vikunja.projectHelper"));
        if (settings.getProjectId() != null) project.setValue(settings.getProjectId().toString());
        // pasted address of the project: take the number and, if missing, the address of Vikunja from it
        project.addValueChangeListener(e -> {
            String link = e.getValue();
            Long id = WishService.projectId(link);
            if (id == null) {
                project.setInvalid(!link.isBlank());
                project.setErrorMessage(t("vikunja.projectInvalid"));
                return;
            }
            project.setInvalid(false);
            String base = WishService.baseUrl(link);
            if (base != null && url.getValue().isBlank()) url.setValue(base);
            if (!link.strip().equals(id.toString())) project.setValue(id.toString());
        });

        token.setWidthFull();
        token.setRevealButtonVisible(false);
        // otherwise browsers like to fill in a stored password
        token.setAutocomplete(Autocomplete.NEW_PASSWORD);
        token.setHelperText(t("vikunja.tokenHelper", VikunjaClient.RIGHT_PROJECT, VikunjaClient.RIGHT_TASK,
                VikunjaClient.RIGHT_STATUS));
        token.setPlaceholder(settings.hasApiToken() ? t("vikunja.tokenSaved") : "");

        forget.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_SMALL);
        forget.setVisible(settings.hasApiToken());
        forget.addClickListener(e -> {
            wishes.forgetToken();
            token.setPlaceholder("");
            forget.setVisible(false);
            Notification.show(t("vikunja.tokenDeleted"), 2000, Notification.Position.BOTTOM_START);
        });

        test.addClickListener(e -> test());
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        save.addClickListener(e -> save());

        add(intro, url, project, token, forget, new HorizontalLayout(test, save));
    }

    private Long projectId() {
        return WishService.projectId(project.getValue());
    }

    private void test() {
        try {
            String title = wishes.test(url.getValue(), projectId(), token.getValue());
            Notification.show(t("vikunja.connected", title), 4000, Notification.Position.BOTTOM_START)
                    .addThemeVariants(NotificationVariant.LUMO_SUCCESS);
        } catch (VikunjaException ex) {
            Notification.show(ex.getMessage(), 8000, Notification.Position.MIDDLE)
                    .addThemeVariants(NotificationVariant.LUMO_ERROR);
        }
    }

    private void save() {
        VikunjaSettings saved = wishes.save(url.getValue(), projectId(), token.getValue());
        token.clear();
        token.setPlaceholder(saved.hasApiToken() ? t("vikunja.tokenSaved") : "");
        forget.setVisible(saved.hasApiToken());
        Notification.show(t(saved.isComplete() ? "vikunja.saved" : saved.getBaseUrl().isBlank() ? "vikunja.addressMissing"
                : saved.getProjectId() == null ? "vikunja.projectMissing" : "vikunja.tokenMissing"),
                3000, Notification.Position.BOTTOM_START);
    }
}

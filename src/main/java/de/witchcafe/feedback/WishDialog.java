package de.witchcafe.feedback;

import static de.witchcafe.i18n.Texts.t;

import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.KeyModifier;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.data.value.ValueChangeMode;

/** "Das ist doof": write down what is annoying or missing. */
public class WishDialog extends Dialog {

    final TextArea text = new TextArea(t("wish.question"));
    final Button send = new Button(t("wish.send"));

    public WishDialog(WishService wishes, WishService.Context context) {
        setHeaderTitle(t("wish.title"));
        setWidth("min(560px, 95vw)");

        text.setWidthFull();
        text.setMinHeight("160px");
        text.setMaxLength(Wish.TEXT_LENGTH);
        text.setPlaceholder(t("wish.example"));
        text.setHelperText(t("wish.helper", context.page()));
        text.setValueChangeMode(ValueChangeMode.EAGER);
        text.setAutofocus(true);
        add(text);

        send.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        send.setEnabled(false);
        send.setDisableOnClick(true);
        text.addValueChangeListener(e -> send.setEnabled(!e.getValue().isBlank()));
        send.addClickShortcut(Key.ENTER, KeyModifier.CONTROL).listenOn(this);
        send.addClickListener(e -> {
            wishes.submit(text.getValue(), context);
            close();
            Notification.show(t("wish.thanks"),
                    8000, Notification.Position.BOTTOM_START).addThemeVariants(NotificationVariant.LUMO_SUCCESS);
        });
        Button cancel = new Button(t("wish.cancel"), e -> close());
        cancel.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        getFooter().add(cancel, send);
    }
}

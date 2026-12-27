package de.witchcafe.feedback;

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

    final TextArea text = new TextArea("Was ist doof? Was wäre besser?");
    final Button send = new Button("Wunsch abschicken");

    public WishDialog(WishService wishes, WishService.Context context) {
        setHeaderTitle("👎 Das ist doof");
        setWidth("min(560px, 95vw)");

        text.setWidthFull();
        text.setMinHeight("160px");
        text.setMaxLength(Wish.TEXT_LENGTH);
        text.setPlaceholder("z. B. „In der Game List möchte ich nach Rasse filtern können.“");
        text.setHelperText("Die erste Zeile wird der Titel. Die Seite („" + context.page() + "“) und dein Name gehen mit.");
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
            Notification.show("Danke! Deinen Wunsch und wie weit er ist findest du unter „Meine Wünsche“ im Menü.",
                    8000, Notification.Position.BOTTOM_START).addThemeVariants(NotificationVariant.LUMO_SUCCESS);
        });
        Button cancel = new Button("Abbrechen", e -> close());
        cancel.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        getFooter().add(cancel, send);
    }
}

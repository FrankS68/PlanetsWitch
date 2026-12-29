package de.witchcafe.account;

import static de.witchcafe.i18n.Texts.t;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.OrderedList;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;

import de.witchcafe.i18n.TextException;

/** Links the user's login with their planets.nu account by a code in its description, or removes the link. */
public class PlayerLinkDialog extends Dialog {

    private final PlayerLinkService links;
    private final String userId;
    /** the pages were built for the old player, so they have to be loaded again */
    private boolean changed;

    final TextField name = new TextField(t("link.name"));
    final Button check = new Button(t("link.check"));

    public PlayerLinkDialog(PlayerLinkService links, String userId) {
        this.links = links;
        this.userId = userId;
        setHeaderTitle(t("link.title"));
        setWidth("min(560px, 95vw)");
        links.find(userId).ifPresentOrElse(this::showLink, this::showCode);
        addOpenedChangeListener(event -> {
            if (!event.isOpened() && changed) {
                UI.getCurrent().getPage().reload();
            }
        });
    }

    private void showCode() {
        Span code = new Span(links.startCode(userId));
        code.setId("link-code");
        code.getStyle().set("font-family", "monospace").set("font-weight", "bold").set("user-select", "all");
        Anchor planets = new Anchor("https://planets.nu", "planets.nu", AnchorTarget.BLANK);

        add(new Paragraph(t("link.intro")),
                new OrderedList(
                        new ListItem(new Span(t("link.stepCode") + " "), code),
                        new ListItem(new Span(t("link.stepProfile") + " "), planets),
                        new ListItem(t("link.stepCheck"))),
                name,
                new Paragraph(t("link.validity", PlayerLinkService.CODE_VALIDITY.toMinutes())));

        name.setWidthFull();
        name.setMaxLength(100);
        name.setValueChangeMode(ValueChangeMode.EAGER);
        name.addValueChangeListener(event -> {
            name.setInvalid(false);
            check.setEnabled(!event.getValue().isBlank());
        });
        check.setEnabled(false);
        check.setDisableOnClick(true);
        check.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        check.addClickListener(event -> confirm());
        Button cancel = new Button(t("wish.cancel"), event -> close());
        cancel.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        getFooter().add(cancel, check);
    }

    private void confirm() {
        try {
            PlayerLink link = links.confirmCode(userId, name.getValue());
            changed = true;
            removeAll();
            getFooter().removeAll();
            add(new Paragraph(t("link.done", link.getPlayerName())));
            addCloseButton();
        } catch (TextException e) {
            name.setErrorMessage(e.getMessage());
            name.setInvalid(true);
            check.setEnabled(true);
        }
    }

    private void showLink(PlayerLink link) {
        add(new Paragraph(t(link.getProof() == PlayerLink.Proof.ADMIN ? "link.linkedByAdmin" : "link.linked",
                link.getPlayerName())));
        Button unlink = new Button(t("link.unlink"), event -> {
            links.unlink(userId);
            changed = true;
            close();
        });
        unlink.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
        getFooter().add(unlink);
        addCloseButton();
    }

    private void addCloseButton() {
        Button close = new Button(t("link.close"), event -> close());
        close.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        getFooter().add(close);
    }
}

package de.witchcafe.account;

import static de.witchcafe.i18n.Texts.t;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;

import de.witchcafe.auth.domain.AppUser;
import de.witchcafe.auth.domain.UserManagementService;
import de.witchcafe.i18n.TextException;
import de.witchcafe.i18n.Texts;

/** For admins: which planets.nu account belongs to which login of another provider, and changing that. */
public class PlayerLinkPanel extends VerticalLayout {

    private final UserManagementService users;
    private final PlayerLinkService links;
    private final Grid<AppUser> grid = new Grid<>();
    private Map<String, PlayerLink> byUser = Map.of();

    public PlayerLinkPanel(UserManagementService users, PlayerLinkService links) {
        this.users = users;
        this.links = links;
        setPadding(false);

        grid.addColumn(AppUser::getName).setHeader(t("link.admin.user")).setAutoWidth(true);
        grid.addColumn(AppUser::getProvider).setHeader(t("link.admin.provider")).setAutoWidth(true);
        grid.addColumn(user -> describe(byUser.get(user.getUserId()))).setHeader(t("link.admin.player")).setAutoWidth(true);
        grid.addComponentColumn(this::createButtons).setHeader("").setAutoWidth(true);
        grid.setAllRowsVisible(true);
        grid.setEmptyStateText(t("link.admin.empty"));
        refresh();
        add(new H2(t("link.admin.title")), new Span(t("link.admin.intro")), grid);
    }

    /** reads users and entries again */
    public void refresh() {
        byUser = links.findAll().stream().collect(Collectors.toMap(PlayerLink::getUserId, Function.identity()));
        List<AppUser> linkable = users.findAllUsers().stream().filter(user -> PlayerLinkService.canLink(user.getUserId())).toList();
        grid.setItems(linkable);
    }

    private static String describe(PlayerLink link) {
        return link == null ? "–" : t(link.getProof() == PlayerLink.Proof.ADMIN ? "link.admin.byAdmin" : "link.admin.byCode",
                link.getPlayerName(), Texts.date().format(link.getLinkedAt()));
    }

    private HorizontalLayout createButtons(AppUser user) {
        PlayerLink link = byUser.get(user.getUserId());
        Button assign = new Button(t(link == null ? "link.admin.assign" : "link.admin.change"), event -> openAssign(user));
        assign.addThemeVariants(ButtonVariant.LUMO_SMALL);
        HorizontalLayout buttons = new HorizontalLayout(assign);
        if (link != null) {
            Button unlink = new Button(t("link.unlink"), event -> confirmUnlink(user, link));
            unlink.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_ERROR);
            buttons.add(unlink);
        }
        return buttons;
    }

    private void openAssign(AppUser user) {
        Dialog dialog = new Dialog(t("link.admin.assignTitle", user.getName()));
        dialog.setWidth("min(420px, 95vw)");
        TextField name = new TextField(t("link.name"));
        name.setWidthFull();
        name.setMaxLength(100);
        name.setAutofocus(true);
        name.setHelperText(t("link.admin.assignHint", user.getUserId()));
        Button save = new Button(t("link.admin.assign"));
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        save.setDisableOnClick(true);
        save.addClickListener(event -> {
            try {
                links.assign(user.getUserId(), name.getValue());
                dialog.close();
                refresh();
            } catch (TextException e) {
                name.setErrorMessage(e.getMessage());
                name.setInvalid(true);
                save.setEnabled(true);
            }
        });
        dialog.add(name);
        dialog.getFooter().add(new Button(t("wish.cancel"), event -> dialog.close()), save);
        dialog.open();
    }

    private void confirmUnlink(AppUser user, PlayerLink link) {
        ConfirmDialog dialog = new ConfirmDialog();
        dialog.setHeader(t("link.unlink"));
        dialog.setText(t("link.admin.unlinkText", user.getName(), link.getPlayerName()));
        dialog.setCancelable(true);
        dialog.setCancelText(t("wish.cancel"));
        dialog.setConfirmText(t("link.unlink"));
        dialog.addConfirmListener(event -> {
            links.unlink(user.getUserId());
            refresh();
        });
        dialog.open();
    }
}

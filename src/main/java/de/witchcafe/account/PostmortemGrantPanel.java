package de.witchcafe.account;

import static de.witchcafe.i18n.Texts.t;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;

import de.witchcafe.auth.AppRoles;
import de.witchcafe.auth.domain.AppUser;
import de.witchcafe.auth.domain.UserManagementService;
import de.witchcafe.i18n.Texts;

/** For admins: which users may have post mortems of their own games created, and changing that. */
public class PostmortemGrantPanel extends VerticalLayout {

    private final UserManagementService users;
    private final PostmortemGrantService grants;
    private final Grid<AppUser> grid = new Grid<>();
    private Map<String, PostmortemGrant> byUser = Map.of();

    public PostmortemGrantPanel(UserManagementService users, PostmortemGrantService grants, OwnPlayerService ownPlayer) {
        this.users = users;
        this.grants = grants;
        setPadding(false);

        grid.addColumn(AppUser::getName).setHeader(t("link.admin.user")).setAutoWidth(true);
        grid.addColumn(AppUser::getProvider).setHeader(t("link.admin.provider")).setAutoWidth(true);
        // without a player the grant has no effect yet
        grid.addColumn(user -> ownPlayer.nameOf(user.getUserId()).orElse(t("grant.noPlayer")))
                .setHeader(t("link.admin.player")).setAutoWidth(true);
        grid.addColumn(user -> describe(byUser.get(user.getUserId()))).setHeader(t("grant.state")).setAutoWidth(true);
        grid.addComponentColumn(this::createButton).setHeader("").setAutoWidth(true);
        grid.setAllRowsVisible(true);
        grid.setEmptyStateText(t("grant.empty"));
        refresh();
        add(new H2(t("grant.title")), new Span(t("grant.intro")), grid);
    }

    private void refresh() {
        byUser = grants.findAll().stream().collect(Collectors.toMap(PostmortemGrant::getUserId, Function.identity()));
        // admins may anyway, the others cannot log in
        grid.setItems(users.findAllUsers().stream()
                .filter(user -> !AppRoles.ADMIN.equals(user.getRole()) && !user.isPending() && !user.isBlocked()).toList());
    }

    private static String describe(PostmortemGrant grant) {
        return grant == null ? "–" : t("grant.since", Texts.date().format(grant.getGrantedAt()));
    }

    private Button createButton(AppUser user) {
        boolean granted = byUser.containsKey(user.getUserId());
        Button button = new Button(t(granted ? "grant.revoke" : "grant.grant"), event -> {
            if (granted) {
                grants.revoke(user.getUserId());
            } else {
                grants.grant(user.getUserId());
            }
            refresh();
        });
        button.addThemeVariants(ButtonVariant.LUMO_SMALL);
        if (granted) {
            button.addThemeVariants(ButtonVariant.LUMO_ERROR);
        }
        return button;
    }
}

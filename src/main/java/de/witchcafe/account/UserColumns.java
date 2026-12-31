package de.witchcafe.account;

import static de.witchcafe.i18n.Texts.t;

import java.util.List;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.orderedlayout.FlexLayout;
import com.vaadin.flow.function.SerializableFunction;

import de.witchcafe.auth.domain.AppUser;
import de.witchcafe.base.ui.component.NarrowScreen;

/** The columns of the user lists for admins: user, provider, a state and the buttons to change it. */
final class UserColumns {

    private UserColumns() {
    }

    static void add(Grid<AppUser> grid, String stateHeader, SerializableFunction<AppUser, String> state,
            SerializableFunction<AppUser, List<Button>> buttons) {
        Grid.Column<AppUser> name = grid.addColumn(AppUser::getName).setHeader(t("link.admin.user")).setAutoWidth(true);
        Grid.Column<AppUser> provider = grid.addColumn(AppUser::getProvider).setHeader(t("link.admin.provider")).setAutoWidth(true);
        Grid.Column<AppUser> stateColumn = grid.addColumn(state::apply).setHeader(stateHeader).setAutoWidth(true);
        Grid.Column<AppUser> wideButtons = grid.addComponentColumn(user -> arrange(buttons.apply(user), FlexLayout.FlexDirection.ROW))
                .setHeader("").setAutoWidth(true);
        // phones: everything in one column that wraps, so that the buttons are not cut off
        Grid.Column<AppUser> combined = grid.addComponentColumn(user -> describe(user, stateHeader, state.apply(user)))
                .setHeader(t("link.admin.user")).setWidth("8rem").setFlexGrow(1);
        Grid.Column<AppUser> narrowButtons = grid.addComponentColumn(user -> arrange(buttons.apply(user), FlexLayout.FlexDirection.COLUMN))
                .setHeader("").setAutoWidth(true).setFlexGrow(0);
        NarrowScreen.switchColumns(grid, List.of(name, provider, stateColumn, wideButtons), List.of(combined, narrowButtons));
    }

    private static Div describe(AppUser user, String stateHeader, String state) {
        Div details = new Div(new Div(user.getProvider()), new Div(stateHeader + ": " + state));
        details.getStyle().set("color", "var(--lumo-secondary-text-color)").set("font-size", "var(--lumo-font-size-s)");
        Div all = new Div(new Div(user.getName()), details);
        all.getStyle().set("white-space", "normal").set("overflow-wrap", "anywhere");
        return all;
    }

    private static FlexLayout arrange(List<Button> buttons, FlexLayout.FlexDirection direction) {
        FlexLayout layout = new FlexLayout();
        buttons.forEach(layout::add);
        layout.setFlexDirection(direction);
        layout.getStyle().set("gap", "var(--lumo-space-s)");
        return layout;
    }
}

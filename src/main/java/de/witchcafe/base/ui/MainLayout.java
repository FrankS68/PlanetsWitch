package de.witchcafe.base.ui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasElement;
import com.vaadin.flow.component.applayout.AppLayout;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.Scroller;
import com.vaadin.flow.component.sidenav.SideNav;
import com.vaadin.flow.component.splitlayout.SplitLayout;
import com.vaadin.flow.component.sidenav.SideNavItem;
import com.vaadin.flow.router.Layout;
import com.vaadin.flow.server.menu.MenuConfiguration;
import com.vaadin.flow.server.menu.MenuEntry;
import com.vaadin.flow.spring.security.AuthenticationContext;

import de.witchcafe.auth.AppUserInfo;
import de.witchcafe.auth.CurrentUser;
import de.witchcafe.planets.ui.AnalysisTabs;
import jakarta.annotation.security.PermitAll;

import static com.vaadin.flow.theme.lumo.LumoUtility.*;

@Layout
@PermitAll
public final class MainLayout extends AppLayout {

    /** the player and game analyses, to the right of the route's view while at least one is open */
    private final AnalysisTabs analysisTabs;
    private final SplitLayout split = new SplitLayout();
    private Component routeContent;

    MainLayout(AnalysisTabs analysisTabs, CurrentUser currentUser, AuthenticationContext authenticationContext) {
        this.analysisTabs = analysisTabs;
        setPrimarySection(Section.DRAWER);
        addToDrawer(createHeader(), new Scroller(createSideNav()));
        currentUser.get().ifPresent(user -> addToDrawer(createUserFooter(user, authenticationContext)));
        split.setSizeFull();
        split.setSplitterPosition(55);
        analysisTabs.setOnChange(this::arrangeContent);
    }

    @Override
    public void showRouterLayoutContent(HasElement content) {
        routeContent = content.getElement().getComponent().orElse(null);
        arrangeContent();
    }

    @Override
    public void removeRouterLayoutContent(HasElement oldContent) {
        if (oldContent != null && oldContent.getElement().getComponent().orElse(null) == routeContent) {
            oldContent.getElement().removeFromParent();
            routeContent = null;
        }
    }

    /** the view alone, or split with the analysis tabs */
    private void arrangeContent() {
        if (!analysisTabs.hasTabs()) {
            split.removeAll();
            setContent(routeContent);
            return;
        }
        // first: setContent removes the old content from its parent, which would be the split
        if (getContent() != split) {
            setContent(split);
        }
        if (routeContent != null) {
            split.addToPrimary(routeContent);
        }
        if (analysisTabs.getParent().orElse(null) != split) {
            split.addToSecondary(analysisTabs);
        }
    }

    private Div createHeader() {
        // TODO Replace with real application logo and name
        var appLogo = VaadinIcon.CUBES.create();
        appLogo.addClassNames(TextColor.PRIMARY, IconSize.LARGE);

        var appName = new Span("Planetswitch");
        appName.addClassNames(FontWeight.SEMIBOLD, FontSize.LARGE);

        var header = new Div(appLogo, appName);
        header.addClassNames(Display.FLEX, Padding.MEDIUM, Gap.MEDIUM, AlignItems.CENTER);
        return header;
    }

    private Div createUserFooter(AppUserInfo user, AuthenticationContext authenticationContext) {
        var name = new Span(user.getFullName());
        var logout = new Button("Abmelden", VaadinIcon.SIGN_OUT.create(), e -> authenticationContext.logout());
        logout.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);

        var footer = new Div(name, logout);
        // inline: the Lumo utility classes are not loaded in this app
        footer.getStyle().set("display", "flex").set("align-items", "center")
                .set("justify-content", "space-between").set("padding", "var(--lumo-space-s) var(--lumo-space-m)");
        return footer;
    }

    private SideNav createSideNav() {
        var nav = new SideNav();
        nav.addClassNames(Margin.Horizontal.MEDIUM);
        MenuConfiguration.getMenuEntries().forEach(entry -> nav.addItem(createSideNavItem(entry)));
        return nav;
    }

    private SideNavItem createSideNavItem(MenuEntry menuEntry) {
        if (menuEntry.icon() != null) {
            return new SideNavItem(menuEntry.title(), menuEntry.path(), new Icon(menuEntry.icon()));
        } else {
            return new SideNavItem(menuEntry.title(), menuEntry.path());
        }
    }
}

package de.witchcafe.base.ui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasElement;
import com.vaadin.flow.component.applayout.AppLayout;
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

import de.witchcafe.planets.ui.AnalysisTabs;

import static com.vaadin.flow.theme.lumo.LumoUtility.*;

@Layout
public final class MainLayout extends AppLayout {

    /** the player and game analyses, to the right of the route's view while at least one is open */
    private final AnalysisTabs analysisTabs;
    private final SplitLayout split = new SplitLayout();
    private Component routeContent;

    MainLayout(AnalysisTabs analysisTabs) {
        this.analysisTabs = analysisTabs;
        setPrimarySection(Section.DRAWER);
        addToDrawer(createHeader(), new Scroller(createSideNav()));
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

package de.witchcafe.base.ui;

import static de.witchcafe.i18n.Texts.t;

import de.witchcafe.i18n.Texts;
import de.witchcafe.i18n.TranslatedTitle;
import de.witchcafe.i18n.Language;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasElement;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.applayout.AppLayout;
import com.vaadin.flow.component.applayout.DrawerToggle;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.Scroller;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.sidenav.SideNav;
import com.vaadin.flow.component.splitlayout.SplitLayout;
import com.vaadin.flow.component.sidenav.SideNavItem;
import com.vaadin.flow.router.AfterNavigationEvent;
import com.vaadin.flow.router.AfterNavigationObserver;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Layout;
import com.vaadin.flow.server.menu.MenuConfiguration;
import com.vaadin.flow.server.menu.MenuEntry;
import com.vaadin.flow.spring.security.AuthenticationContext;

import de.witchcafe.account.PlayerLink;
import de.witchcafe.account.PlayerLinkDialog;
import de.witchcafe.account.PlayerLinkService;
import de.witchcafe.auth.AppUserInfo;
import de.witchcafe.auth.CurrentUser;
import de.witchcafe.feedback.WishDialog;
import de.witchcafe.feedback.WishService;
import de.witchcafe.help.Help;
import de.witchcafe.help.HelpDialog;
import de.witchcafe.planets.ui.AnalysisTabs;
import jakarta.annotation.security.PermitAll;

import java.util.Locale;

import org.springframework.util.StringUtils;

import static com.vaadin.flow.theme.lumo.LumoUtility.*;

@Layout
@PermitAll
public final class MainLayout extends AppLayout implements BeforeEnterObserver, AfterNavigationObserver {

    /** the player and game analyses, to the right of the route's view while at least one is open */
    private final AnalysisTabs analysisTabs;
    private final SplitLayout split = new SplitLayout();
    private Component routeContent;

    /** the bar is only visible in narrow windows, see responsive.css */
    private final H1 viewTitle = new H1();
    /** changes between the view and the analyses, which cover it in narrow windows */
    private final Button analysesButton = new Button();
    private boolean showAnalyses;

    MainLayout(AnalysisTabs analysisTabs, CurrentUser currentUser, AuthenticationContext authenticationContext,
            WishService wishService, PlayerLinkService playerLinkService) {
        this.analysisTabs = analysisTabs;
        setPrimarySection(Section.DRAWER);
        addToDrawer(createHeader(), new Scroller(createSideNav()));
        currentUser.get().ifPresent(user -> addToDrawer(createHelpButtons(user, wishService)));
        addToDrawer(createLanguageSelect());
        currentUser.get().map(user -> user.getUserId().toString()).filter(PlayerLinkService::canLink)
                .ifPresent(userId -> addToDrawer(createPlayerLink(userId, playerLinkService)));
        currentUser.get().ifPresent(user -> addToDrawer(createUserFooter(user, authenticationContext)));
        addToNavbar(new DrawerToggle(), createNavbarTitle(), analysesButton);
        split.addClassName("analysis-split");
        split.setSizeFull();
        split.setSplitterPosition(55);
        analysisTabs.setOnChange(this::arrangeContent);
        analysisTabs.setOnOpen(() -> showAnalyses(true));
        analysesButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        analysesButton.addClickListener(event -> showAnalyses(!showAnalyses));
        showAnalyses(false);
    }

    /** before the view, which may open an analysis itself */
    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        showAnalyses(false);
    }

    @Override
    public void afterNavigation(AfterNavigationEvent event) {
        viewTitle.setText(routeContent instanceof HasDynamicTitle view ? view.getPageTitle() : "");
    }

    private void showAnalyses(boolean show) {
        showAnalyses = show && analysisTabs.hasTabs();
        split.setClassName("show-analyses", showAnalyses);
        analysesButton.setVisible(analysisTabs.hasTabs());
        analysesButton.setText(showAnalyses ? t("layout.back") : t("layout.analyses"));
        analysesButton.setIcon((showAnalyses ? VaadinIcon.ARROW_LEFT : VaadinIcon.TABS).create());
    }

    private H1 createNavbarTitle() {
        // inline: the Lumo utility classes are not loaded in this app
        viewTitle.getStyle().set("font-size", "var(--lumo-font-size-l)").set("margin", "0").set("flex", "1")
                .set("min-width", "0").set("overflow", "hidden").set("text-overflow", "ellipsis").set("white-space", "nowrap");
        return viewTitle;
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
            showAnalyses(false);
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

    /** help for the current page and wishes; in the drawer because the bar is hidden in wide windows */
    private Div createHelpButtons(AppUserInfo user, WishService wishService) {
        var help = new Button(t("layout.help"), VaadinIcon.QUESTION_CIRCLE_O.create(), e -> {
            closeOverlay();
            new HelpDialog(Help.bundled(Texts.locale()), UI.getCurrent().getInternals().getActiveViewLocation().getPath()).open();
        });
        var wish = new Button(t("layout.wish"), VaadinIcon.THUMBS_DOWN_O.create(), e -> {
            closeOverlay();
            String page = "/" + UI.getCurrent().getInternals().getActiveViewLocation().getPathWithQueryParameters();
            new WishDialog(wishService,
                    new WishService.Context(page, user.getUserId().toString(), user.getFullName())).open();
        });
        help.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        wish.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);

        var buttons = new Div(help, wish);
        // inline: the Lumo utility classes are not loaded in this app; at the bottom, above the user
        buttons.getStyle().set("display", "flex").set("flex-wrap", "wrap").set("margin-top", "auto")
                .set("padding", "var(--lumo-space-s) var(--lumo-space-m) 0");
        return buttons;
    }

    /** on phones the drawer covers the page and would stay open behind the dialog */
    private void closeOverlay() {
        if (isOverlay()) {
            setDrawerOpened(false);
        }
    }

    /** each language in its own words, so everybody finds back */
    private Div createLanguageSelect() {
        var language = new Select<Locale>();
        language.setItems(Texts.LOCALES);
        language.setItemLabelGenerator(locale -> StringUtils.capitalize(locale.getDisplayLanguage(locale)));
        language.setValue(Texts.locale());
        language.setAriaLabel(t("layout.language"));
        language.setPrefixComponent(VaadinIcon.GLOBE.create());
        language.setWidthFull();
        language.addValueChangeListener(event -> {
            if (event.isFromClient() && event.getValue() != null) {
                Language.change(event.getValue());
            }
        });

        var row = new Div(language);
        // inline: the Lumo utility classes are not loaded in this app
        row.getStyle().set("padding", "var(--lumo-space-s) var(--lumo-space-m) 0");
        return row;
    }

    /** the planets.nu account of a login with another provider, or the offer to link one */
    private Div createPlayerLink(String userId, PlayerLinkService links) {
        String text = links.find(userId).map(PlayerLink::getPlayerName).map(name -> t("link.menuLinked", name))
                .orElseGet(() -> t("link.title"));
        var button = new Button(text, VaadinIcon.LINK.create(), e -> {
            closeOverlay();
            new PlayerLinkDialog(links, userId).open();
        });
        button.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);

        var row = new Div(button);
        // inline: the Lumo utility classes are not loaded in this app
        row.getStyle().set("padding", "var(--lumo-space-s) var(--lumo-space-m) 0");
        return row;
    }

    private Div createUserFooter(AppUserInfo user, AuthenticationContext authenticationContext) {
        var name = new Span(user.getFullName());
        var logout = new Button(t("layout.logout"), VaadinIcon.SIGN_OUT.create(), e -> authenticationContext.logout());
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
        // the title in @Menu is only the German one
        String title = TranslatedTitle.class.isAssignableFrom(menuEntry.menuClass())
                ? TranslatedTitle.of(menuEntry.menuClass()) : menuEntry.title();
        if (menuEntry.icon() != null) {
            return new SideNavItem(title, menuEntry.path(), new Icon(menuEntry.icon()));
        } else {
            return new SideNavItem(title, menuEntry.path());
        }
    }
}

package de.witchcafe.feedback;

import static de.witchcafe.i18n.Texts.t;

import de.witchcafe.i18n.Texts;
import de.witchcafe.i18n.TranslatedTitle;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.spring.security.AuthenticationContext;

import de.witchcafe.auth.AppRoles;
import de.witchcafe.auth.CurrentUser;
import de.witchcafe.base.ui.component.NarrowScreen;
import de.witchcafe.feedback.VikunjaClient.TaskState;
import de.witchcafe.feedback.VikunjaClient.VikunjaException;
import jakarta.annotation.security.PermitAll;

/**
 * What the user sent with "Das ist doof" and its state in Vikunja. Admins can see the wishes of all
 * and send those to Vikunja that are not there yet.
 */
@Route("wuensche")
@Menu(order = 80, icon = "vaadin:comment-ellipsis-o", title = "Meine Wünsche")
@PermitAll
public class WishListView extends VerticalLayout implements TranslatedTitle {

    private final DateTimeFormatter dateFormat = Texts.dateTime();

    private final WishService service;
    private final String userId;
    private final boolean admin;
    private final Grid<Wish> grid = new Grid<>();
    private final Checkbox all = new Checkbox(t("wishes.ofAll"));
    private final Button sendPending = new Button("", event -> sendPending());
    private final Span note = new Span();
    /** by task number, empty while they are loaded */
    private Map<Long, TaskState> states = Map.of();
    private boolean statesLoaded;

    public WishListView(WishService service, CurrentUser currentUser, AuthenticationContext authenticationContext) {
        this.service = service;
        this.userId = currentUser.require().getUserId().toString();
        this.admin = authenticationContext.hasRole(AppRoles.ADMIN);
        setSizeFull();

        Grid.Column<Wish> date = grid.addColumn(wish -> dateFormat.format(wish.getCreatedAt())).setHeader(t("common.date"))
                .setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(WishListView::createText).setHeader(t("wishes.wish")).setFlexGrow(1);
        Grid.Column<Wish> from = grid.addColumn(Wish::getUserName).setHeader(t("wishes.from")).setAutoWidth(true).setFlexGrow(0);
        // fixed width: the states arrive later
        grid.addColumn(this::describeState).setHeader(t("common.state")).setWidth("7.5rem").setFlexGrow(0);
        grid.setSizeFull();
        NarrowScreen.hideColumns(grid, List.of(date));

        all.setVisible(admin);
        all.setValue(admin);
        from.setVisible(admin);
        all.addValueChangeListener(event -> {
            from.setVisible(event.getValue());
            refresh();
        });
        note.setVisible(false);

        add(new Span(t("wishes.intro")),
                all, sendPending, note, grid);
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        refresh();
        loadStates(attachEvent.getUI());
    }

    private void refresh() {
        List<Wish> wishes = service.wishes(userId, admin && all.getValue());
        grid.setItems(wishes);
        grid.setEmptyStateText(t("wishes.empty"));
        long pending = admin && service.settings().isComplete() ? service.pending() : 0;
        sendPending.setVisible(pending > 0);
        sendPending.setText(t("wishes.sendPending", pending));
    }

    private void sendPending() {
        try {
            Notification.show(t("wishes.sent", service.sendPending()));
        } catch (VikunjaException e) {
            Notification.show(e.getMessage(), 8000, Notification.Position.MIDDLE);
        }
        refresh();
        getUI().ifPresent(this::loadStates);
    }

    /** asks Vikunja in the background, the list is already shown */
    private void loadStates(UI ui) {
        List<Wish> wishes = service.wishes(userId, admin);
        CompletableFuture.runAsync(() -> {
            Map<Long, TaskState> loaded = Map.of();
            VikunjaException problem = null;
            try {
                loaded = service.states(wishes);
            } catch (VikunjaException e) {
                problem = e;
            }
            showStates(ui, loaded, problem);
        });
    }

    private void showStates(UI ui, Map<Long, TaskState> loaded, VikunjaException problem) {
        try {
            ui.access(() -> {
                states = loaded;
                statesLoaded = true;
                // the details (address, rights of the token) are only for admins
                note.setText(problem == null ? "" : admin ? t("wishes.stateUnavailableBecause", problem.getMessage())
                        : t("wishes.stateUnavailable"));
                note.setVisible(problem != null);
                grid.getDataProvider().refreshAll();
            });
        } catch (UIDetachedException e) {
            // the page was closed
        }
    }

    /** the whole text with its line breaks */
    private static Span createText(Wish wish) {
        Span span = new Span(wish.getText());
        span.getStyle().set("white-space", "pre-wrap").set("overflow-wrap", "anywhere");
        return span;
    }

    private String describeState(Wish wish) {
        if (wish.getTaskId() == null) return t("wishes.noted");
        TaskState state = states.get(wish.getTaskId());
        if (state == null) return statesLoaded ? "–" : "…";
        return switch (state) {
            case OPEN -> t("wishes.open");
            case DONE -> t("wishes.done");
            case GONE -> t("wishes.gone");
        };
    }
}

package de.witchcafe.help;

import static de.witchcafe.i18n.Texts.t;

import java.util.List;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.markdown.Markdown;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;

import de.witchcafe.help.Help.Topic;

/**
 * "Wie geht das?": on the left the topics with a search (those for the current page first), on the
 * right the text of the selected topic; below each other on phones, see responsive.css.
 */
public class HelpDialog extends Dialog {

    private final Help help;
    private final String route;
    private final VerticalLayout list = new VerticalLayout();
    private final Div content = new Div();
    private final TextField search = new TextField();
    private Topic shown;

    public HelpDialog(Help help, String route) {
        this.help = help;
        this.route = route;
        setHeaderTitle(t("help.title"));
        setWidth("min(1000px, 95vw)");
        setHeight("min(720px, 90vh)");
        setResizable(true);
        setDraggable(true);

        search.setPlaceholder(t("help.search"));
        search.setPrefixComponent(VaadinIcon.SEARCH.create());
        search.setClearButtonVisible(true);
        search.setValueChangeMode(ValueChangeMode.LAZY);
        search.setWidthFull();
        search.addValueChangeListener(e -> showList());

        list.setPadding(false);
        list.setSpacing(false);
        VerticalLayout left = new VerticalLayout(search, list);
        left.setPadding(false);
        left.addClassName("help-topics");
        left.setWidth("280px");
        left.getStyle().set("flex-shrink", "0").set("overflow", "auto");

        content.getStyle().set("overflow", "auto").set("flex", "1").set("padding", "0 var(--lumo-space-m)");
        HorizontalLayout body = new HorizontalLayout(left, content);
        body.addClassName("help-body");
        body.setSizeFull();
        add(body);

        Button close = new Button(t("common.close"), e -> close());
        close.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        getFooter().add(close);

        help.start(route).ifPresentOrElse(this::show,
                () -> content.add(new Span(t("help.none"))));
        showList();
    }

    private void showList() {
        list.removeAll();
        String query = search.getValue();
        boolean searching = query != null && !query.isBlank();
        List<Topic> topics = searching ? help.search(query) : help.topics();
        if (!searching) {
            List<Topic> here = help.forPage(route);
            if (!here.isEmpty()) {
                list.add(caption(t("help.thisPage")));
                here.forEach(t -> list.add(entry(t)));
                list.add(caption(t("help.allTopics")));
            }
        }
        if (topics.isEmpty()) {
            list.add(new Span(t("help.notFound")));
            return;
        }
        topics.forEach(t -> list.add(entry(t)));
        if (searching && (shown == null || !topics.contains(shown))) show(topics.get(0));
    }

    private static Span caption(String text) {
        Span s = new Span(text);
        s.getStyle().set("font-size", "var(--lumo-font-size-xs)").set("color", "var(--lumo-secondary-text-color)")
                .set("text-transform", "uppercase").set("margin", "var(--lumo-space-s) 0 0");
        return s;
    }

    private Div entry(Topic topic) {
        // no button: its text does not wrap and would be cut off
        Div d = new Div(topic.title());
        d.addClickListener(e -> show(topic));
        d.getElement().setAttribute("role", "button");
        d.getElement().setAttribute("tabindex", "0");
        d.getElement().addEventListener("keydown", e -> show(topic)).setFilter("event.key === 'Enter'");
        boolean current = topic.equals(shown);
        d.getStyle().set("cursor", "pointer").set("padding", "var(--lumo-space-xs) var(--lumo-space-s)")
                .set("border-radius", "var(--lumo-border-radius-m)").set("font-size", "var(--lumo-font-size-s)")
                .set("color", current ? "var(--lumo-body-text-color)" : "var(--lumo-primary-text-color)")
                .set("background", current ? "var(--lumo-contrast-10pct)" : "transparent");
        return d;
    }

    private void show(Topic topic) {
        shown = topic;
        content.removeAll();
        content.add(new H3(topic.title()), new Markdown(topic.body()));
        showList();
    }

    /** the topic shown, for tests */
    Topic shown() {
        return shown;
    }
}

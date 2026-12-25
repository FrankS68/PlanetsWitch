package de.witchcafe.base.ui.component;

import java.util.List;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.page.Page;
import com.vaadin.flow.function.SerializableConsumer;
import com.vaadin.flow.shared.Registration;

/** What css cannot do for phones (see responsive.css): tables with fewer columns. */
public final class NarrowScreen {

    /** also in responsive.css; up to this width vaadin-app-layout shows the drawer as overlay */
    private static final int MAX_WIDTH = 800;

    private NarrowScreen() {
    }

    /** calls the action when the component is attached and when the window becomes narrow or wide */
    public static void observe(Component component, SerializableConsumer<Boolean> action) {
        component.addAttachListener(attach -> {
            Page page = attach.getUI().getPage();
            boolean[] last = { isNarrow(page.windowSizeSignal().peek().width()) };
            action.accept(last[0]);
            Registration registration = page.addBrowserWindowResizeListener(resize -> {
                boolean narrow = isNarrow(resize.getWidth());
                if (narrow != last[0]) {
                    last[0] = narrow;
                    action.accept(narrow);
                }
            });
            component.addDetachListener(detach -> {
                detach.unregisterListener();
                registration.remove();
            });
        });
    }

    /** shows these columns only in wide windows */
    public static <T> void hideColumns(Grid<T> grid, List<Grid.Column<T>> wideOnly) {
        switchColumns(grid, wideOnly, List.of());
    }

    /** shows some columns only in wide and others only in narrow windows */
    public static <T> void switchColumns(Grid<T> grid, List<Grid.Column<T>> wideOnly, List<Grid.Column<T>> narrowOnly) {
        observe(grid, narrow -> {
            wideOnly.forEach(column -> column.setVisible(!narrow));
            narrowOnly.forEach(column -> column.setVisible(narrow));
            grid.recalculateColumnWidths();
        });
    }

    /** 0 = not known yet */
    static boolean isNarrow(int width) {
        return width > 0 && width <= MAX_WIDTH;
    }
}

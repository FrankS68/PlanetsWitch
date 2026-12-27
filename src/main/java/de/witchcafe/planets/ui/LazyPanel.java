package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.t;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.server.Command;

/** Content of a tab that asks planets.nu only when the tab is selected for the first time, in the background. */
class LazyPanel<T> extends VerticalLayout {

	private final transient Supplier<T> loader;
	private final transient Function<T, List<Component>> content;

	/**
	 * @param loader  runs outside of the UI thread
	 * @param content creates the components from the loaded data
	 */
	LazyPanel(Supplier<T> loader, Function<T, List<Component>> content) {
		this.loader = loader;
		this.content = content;
		setPadding(false);
	}

	/** does nothing if the content is there or on its way */
	void loadOnce() {
		if (getComponentCount() == 0) {
			load();
		}
	}

	private void load() {
		removeAll();
		add(new Span(t("common.loading")));
		UI ui = UI.getCurrent();
		PlayerDeepAnalysisPanel.poll(ui, 1);
		new Thread(() -> {
			try {
				T data = loader.get();
				access(ui, () -> show(content.apply(data)));
			}
			catch (Exception exc) {
				System.err.println(exc);
				access(ui, () -> show(List.of(new Span(t("common.planetsLoadFailed", exc.getMessage())),
						new Button(t("common.retry"), event -> load()))));
			}
		}, "game-tab").start();
	}

	private void show(List<Component> components) {
		PlayerDeepAnalysisPanel.poll(UI.getCurrent(), -1);
		removeAll();
		add(components);
	}

	private static void access(UI ui, Command command) {
		try {
			ui.access(command);
		}
		catch (UIDetachedException exc) {
			// the page was closed in the meantime
		}
	}
}

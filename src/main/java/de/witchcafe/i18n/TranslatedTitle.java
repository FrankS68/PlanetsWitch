package de.witchcafe.i18n;

import org.springframework.util.ClassUtils;

import com.vaadin.flow.router.HasDynamicTitle;

/** A page whose title is the text "page.&lt;class name&gt;"; the menu shows the same text, see MainLayout. */
public interface TranslatedTitle extends HasDynamicTitle {

	@Override
	default String getPageTitle() {
		return of(ClassUtils.getUserClass(this));
	}

	static String of(Class<?> view) {
		return Texts.t("page." + view.getSimpleName());
	}
}

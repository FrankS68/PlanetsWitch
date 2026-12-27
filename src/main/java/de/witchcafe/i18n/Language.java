package de.witchcafe.i18n;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.i18n.I18NProvider;
import com.vaadin.flow.server.VaadinRequest;
import com.vaadin.flow.server.VaadinService;
import com.vaadin.flow.server.VaadinServiceInitListener;
import com.vaadin.flow.server.VaadinServletResponse;

import jakarta.servlet.http.Cookie;

/**
 * The language of the user interface: the one chosen in the menu, which a cookie keeps for this browser,
 * otherwise the first language of the browser that is supported, otherwise English.
 */
@Configuration
public class Language {

	static final String COOKIE = "planetswitch-language";
	private static final int ONE_YEAR = 365 * 24 * 60 * 60;

	/** before the first view is created */
	@Bean
	VaadinServiceInitListener languageInitializer() {
		return event -> event.getSource().addUIInitListener(init -> {
			UI ui = init.getUI();
			ui.setLocale(choose(VaadinRequest.getCurrent()));
			ui.getPage().executeJs("document.documentElement.lang = $0", ui.getLocale().getLanguage());
		});
	}

	@Bean
	I18NProvider i18nProvider() {
		return new I18NProvider() {
			@Override
			public List<Locale> getProvidedLocales() {
				return Texts.LOCALES;
			}

			@Override
			public String getTranslation(String key, Locale locale, Object... params) {
				return Texts.t(Texts.supported(locale).orElse(Texts.LOCALES.get(0)), key, params);
			}
		};
	}

	static Locale choose(VaadinRequest request) {
		if (request == null) {
			return Texts.LOCALES.get(0);
		}
		Cookie[] cookies = request.getCookies() == null ? new Cookie[0] : request.getCookies();
		return Arrays.stream(cookies).filter(cookie -> COOKIE.equals(cookie.getName()))
				.flatMap(cookie -> Texts.supported(cookie.getValue()).stream()).findFirst()
				.or(() -> Collections.list(request.getLocales()).stream().flatMap(locale -> Texts.supported(locale).stream()).findFirst())
				.orElse(Locale.UK);
	}

	/** remembers the language and loads the page again, because the views create their texts only once */
	public static void change(Locale locale) {
		Cookie cookie = new Cookie(COOKIE, locale.getLanguage());
		cookie.setPath("/");
		cookie.setMaxAge(ONE_YEAR);
		cookie.setHttpOnly(true);
		cookie.setSecure(VaadinRequest.getCurrent().isSecure());
		cookie.setAttribute("SameSite", "Lax");
		((VaadinServletResponse) VaadinService.getCurrentResponse()).addCookie(cookie);
		UI.getCurrent().getPage().reload();
	}
}

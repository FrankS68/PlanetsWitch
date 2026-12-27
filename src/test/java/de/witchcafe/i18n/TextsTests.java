package de.witchcafe.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.VaadinRequest;

import de.witchcafe.planets.ui.GraphFilter.Condition;
import jakarta.servlet.http.Cookie;

/** the three language files belong together: same keys, same placeholders, and every key in the code exists */
class TextsTests {

	private static final Locale GERMAN = Locale.GERMANY, ENGLISH = Locale.UK, FINNISH = Locale.of("fi", "FI");
	private static final Pattern PLACEHOLDER = Pattern.compile("%(?:\\d+\\$)?[-#+ 0,(]*\\d*(?:\\.\\d+)?[a-zA-Z%]");
	private static final Path SOURCES = Path.of("src/main/java");

	@AfterEach
	void removeUi() {
		UI.setCurrent(null);
	}

	private static List<String> placeholders(String text) {
		return PLACEHOLDER.matcher(text).results().map(match -> match.group()).toList();
	}

	@Test
	void sameKeysAndPlaceholders() {
		Set<String> keys = new TreeSet<>(Texts.texts(GERMAN).stringPropertyNames());
		for (Locale locale : Texts.LOCALES) {
			assertEquals(keys, new TreeSet<>(Texts.texts(locale).stringPropertyNames()), "keys of " + locale);
			for (String key : keys) {
				String text = Texts.texts(locale).getProperty(key);
				assertFalse(text.isBlank(), key + " in " + locale);
				assertEquals(placeholders(Texts.texts(GERMAN).getProperty(key)), placeholders(text), key + " in " + locale);
			}
		}
	}

	private static String sources() throws IOException {
		StringBuilder all = new StringBuilder();
		try (Stream<Path> files = Files.walk(SOURCES)) {
			for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
				all.append(Files.readString(file)).append('\n');
			}
		}
		return all.toString();
	}

	@Test
	void everyKeyInTheCodeExists() throws IOException {
		Set<String> prefixes = new TreeSet<>();
		Texts.texts(GERMAN).stringPropertyNames().forEach(key -> prefixes.add(key.substring(0, key.indexOf('.'))));
		Matcher literal = Pattern.compile("\"([a-zA-Z]+)\\.[a-zA-Z0-9.]*[a-zA-Z0-9]\"").matcher(sources());
		int found = 0;
		while (literal.find()) {
			String key = literal.group().replace("\"", "");
			if (prefixes.contains(literal.group(1))) {
				assertTrue(Texts.texts(GERMAN).containsKey(key), key);
				found++;
			}
		}
		assertTrue(found > 400, "keys found: " + found);
	}

	/** title of the page and entry in the menu */
	@Test
	void everyPageHasATitle() throws IOException {
		Matcher view = Pattern.compile("(?s)@Route\\(.*?class (\\w+)([^{]*)\\{").matcher(sources());
		int found = 0;
		while (view.find()) {
			assertTrue(Texts.texts(GERMAN).containsKey("page." + view.group(1)), view.group(1));
			assertTrue(view.group(2).contains("TranslatedTitle"), view.group(1));
			found++;
		}
		assertTrue(found >= 18, Route.class + " found: " + found);
	}

	@Test
	void languageOfTheUi() {
		assertEquals("Spieler", Texts.t("common.player"), "without UI");
		UI ui = new UI();
		UI.setCurrent(ui);
		ui.setLocale(Locale.US);
		assertEquals("Player", Texts.t("common.player"));
		assertEquals("Turn 7", Texts.t("common.turnN", 7));
		assertEquals("Node: all", Condition.all().describe());
		ui.setLocale(FINNISH);
		assertEquals("Pelaaja", Texts.t("common.player"));
		assertEquals("Peliä tunnuksella 5 ei löytynyt", new TextException("matrix.gameNotFound", "5").getMessage());
		assertEquals("no.such.key", Texts.t("no.such.key"));
	}

	@Test
	void valuesOfTheScripts() {
		assertEquals("defeated in turn 40", Texts.data(ENGLISH, "besiegt in Zug 40"));
		assertEquals("Victory (with anna, bert)", Texts.data(ENGLISH, "Sieg (mit anna, bert)"));
		assertEquals("Victory", Texts.data(ENGLISH, "Sieg"));
		assertEquals("dropped in turn 12 (missed three turns, planets left: 3, warships: 0)",
				Texts.data(ENGLISH, "entfernt in Zug 12 (drei Züge verpasst, noch 3 Planeten, 0 Kriegsschiffe)"));
		assertEquals("Answers written: 4, and the assessment.", Texts.data(ENGLISH, "4 Antworten und Einschätzung geschrieben."));
		assertEquals("selvisi, sijoitus 2", Texts.data(FINNISH, "überlebt, Platz 2"));
		assertEquals("besiegt in Zug 40", Texts.data(GERMAN, "besiegt in Zug 40"));
		assertEquals("Er schreibt viel.", Texts.data(ENGLISH, "Er schreibt viel."));
		assertEquals(null, Texts.data(ENGLISH, null));
	}

	private static Locale choose(String cookie, Locale... browser) {
		VaadinRequest request = mock(VaadinRequest.class);
		when(request.getCookies()).thenReturn(cookie == null ? null : new Cookie[] { new Cookie(Language.COOKIE, cookie) });
		when(request.getLocales()).thenReturn(Collections.enumeration(List.of(browser)));
		return Language.choose(request);
	}

	@Test
	void choiceBeforeBrowserBeforeEnglish() {
		assertEquals(FINNISH, choose("fi", Locale.GERMAN));
		assertEquals(GERMAN, choose(null, Locale.FRENCH, Locale.GERMAN, Locale.ENGLISH));
		assertEquals(GERMAN, choose("xx", Locale.GERMAN));
		assertEquals(ENGLISH, choose(null, Locale.FRENCH));
	}
}

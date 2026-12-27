package de.witchcafe.i18n;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.vaadin.flow.component.UI;

/**
 * The texts of the user interface from {@code i18n/texts_<language>.properties}, in the language of
 * the current UI. Outside of a UI (background threads, log, tests) they are German, so a text for the
 * user has to be created inside of {@code ui.access}.
 */
public final class Texts {

	/** the first one is the language of the original texts */
	public static final List<Locale> LOCALES = List.of(Locale.GERMANY, Locale.UK, Locale.of("fi", "FI"));

	private static final String DATA = "data.";
	private static final Map<String, Properties> TEXTS = new LinkedHashMap<>();
	static {
		LOCALES.forEach(locale -> TEXTS.put(locale.getLanguage(), read(locale.getLanguage())));
	}

	private record DataPattern(String key, Pattern pattern) {
	}

	/** the German texts "data.*" as patterns, those without placeholders first */
	private static final List<DataPattern> DATA_PATTERNS = createDataPatterns();

	private Texts() {
	}

	/** the text in the language of the current UI; the arguments are for {@link String#format} */
	public static String t(String key, Object... args) {
		return t(locale(), key, args);
	}

	/** an unknown key is returned as it is; without arguments the text is not a format, so "%" stays "%" */
	public static String t(Locale locale, String key, Object... args) {
		String text = texts(locale).getProperty(key);
		if (text == null) {
			return key;
		}
		return args.length == 0 ? text : String.format(locale, text, args);
	}

	/**
	 * Translates the German values that the scripts in tools/ write into their results and that are kept
	 * in data/, e.g. "besiegt in Zug 40". Everything unknown, like the texts of Aletheia, stays as it is.
	 */
	public static String data(String german) {
		return data(locale(), german);
	}

	static String data(Locale locale, String german) {
		if (german == null || texts(locale) == texts(LOCALES.get(0))) {
			return german;
		}
		for (DataPattern candidate : DATA_PATTERNS) {
			Matcher matcher = candidate.pattern().matcher(german);
			if (matcher.matches()) {
				Object[] args = new Object[matcher.groupCount()];
				for (int i = 0; i < args.length; i++) {
					args[i] = matcher.group(i + 1);
				}
				return t(locale, candidate.key(), args);
			}
		}
		return german;
	}

	/** the language of the current UI */
	public static Locale locale() {
		UI ui = UI.getCurrent();
		return ui == null ? LOCALES.get(0) : supported(ui.getLocale()).orElse(LOCALES.get(0));
	}

	/** the supported locale with the same language */
	public static Optional<Locale> supported(Locale locale) {
		return locale == null ? Optional.empty() : supported(locale.getLanguage());
	}

	static Optional<Locale> supported(String language) {
		return LOCALES.stream().filter(locale -> locale.getLanguage().equals(language)).findFirst();
	}

	public static DateTimeFormatter date() {
		return DateTimeFormatter.ofPattern(t("format.date"), locale()).withZone(ZoneId.systemDefault());
	}

	public static DateTimeFormatter dateTime() {
		return DateTimeFormatter.ofPattern(t("format.dateTime"), locale()).withZone(ZoneId.systemDefault());
	}

	static Properties texts(Locale locale) {
		return TEXTS.getOrDefault(locale.getLanguage(), TEXTS.get(LOCALES.get(0).getLanguage()));
	}

	private static Properties read(String language) {
		String file = "i18n/texts_" + language + ".properties";
		Properties properties = new Properties();
		try (InputStream in = Texts.class.getClassLoader().getResourceAsStream(file)) {
			if (in == null) {
				throw new IllegalStateException(file + " is missing");
			}
			properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return properties;
	}

	private static List<DataPattern> createDataPatterns() {
		Properties german = texts(LOCALES.get(0));
		List<String> keys = new ArrayList<>(german.stringPropertyNames().stream().filter(key -> key.startsWith(DATA)).toList());
		keys.sort(Comparator.comparingInt((String key) -> german.getProperty(key).split("%s", -1).length).thenComparing(key -> key));
		return keys.stream().map(key -> new DataPattern(key,
				Pattern.compile(Pattern.quote(german.getProperty(key)).replace("%s", "\\E(.+?)\\Q")))).toList();
	}
}

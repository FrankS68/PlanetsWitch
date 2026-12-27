package de.witchcafe.help;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The help behind "Wie geht das?" from {@code help/hilfe.md} in the jar (taken over from VFS): one
 * topic per {@code ## title}. The line {@code Seiten: "", graph} right below names the routes on
 * which the topic is shown first ({@code ""} are the top officers).
 */
public record Help(List<Topic> topics) {

    /** the German one; those of the other languages are named like hilfe_en.md and have the same topics */
    public static final String FILE = "help/hilfe.md";

    private static final String PAGES = "Seiten:";

    /** a topic: title, routes it belongs to, and the text in markdown */
    public record Topic(String title, Set<String> pages, String body) {

        /** Is every word of the query in the title or the text? */
        public boolean matches(String query) {
            String text = (title + "\n" + body).toLowerCase(Locale.GERMAN);
            return Arrays.stream(query.toLowerCase(Locale.GERMAN).trim().split("\\s+"))
                    .allMatch(text::contains);
        }
    }

    public static Help parse(String markdown) {
        List<Topic> topics = new ArrayList<>();
        String title = null;
        Set<String> pages = Set.of();
        StringBuilder body = new StringBuilder();
        boolean comment = false;
        for (String line : markdown.replace("\r\n", "\n").split("\n", -1)) {
            if (comment || line.startsWith("<!--")) {
                comment = !line.contains("-->");
                continue;
            }
            if (line.startsWith("## ")) {
                if (title != null) topics.add(new Topic(title, pages, body.toString().strip()));
                title = line.substring(3).strip();
                pages = Set.of();
                body.setLength(0);
            } else if (title != null && body.isEmpty() && pages.isEmpty() && line.startsWith(PAGES)) {
                pages = pages(line.substring(PAGES.length()));
            } else if (title != null) {
                body.append(line).append('\n');
            }
        }
        if (title != null) topics.add(new Topic(title, pages, body.toString().strip()));
        return new Help(List.copyOf(topics));
    }

    private static Set<String> pages(String list) {
        return Arrays.stream(list.split(","))
                .map(String::strip)
                .filter(s -> !s.isEmpty())
                .map(s -> s.replace("\"", ""))
                .collect(Collectors.toUnmodifiableSet());
    }

    /** the help in the jar */
    public static Help bundled(Locale locale) {
        String file = locale.getLanguage().equals("de") ? FILE : FILE.replace(".md", "_" + locale.getLanguage() + ".md");
        try (InputStream in = Help.class.getClassLoader().getResourceAsStream(file)) {
            if (in == null) return new Help(List.of());
            return parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** topics for this page (route without leading slash), in the order of the file */
    public List<Topic> forPage(String route) {
        String page = normalize(route);
        return topics.stream().filter(t -> t.pages().contains(page)).toList();
    }

    /** the first topic for the page, otherwise the first of all */
    public Optional<Topic> start(String route) {
        return forPage(route).stream().findFirst().or(() -> topics.stream().findFirst());
    }

    public List<Topic> search(String query) {
        if (query == null || query.isBlank()) return topics;
        return topics.stream().filter(t -> t.matches(query)).toList();
    }

    /** {@code /rawscores/x?y} → {@code rawscores}; only the first part counts */
    static String normalize(String route) {
        if (route == null) return "";
        String r = route.strip();
        int q = r.indexOf('?');
        if (q >= 0) r = r.substring(0, q);
        while (r.startsWith("/")) r = r.substring(1);
        int slash = r.indexOf('/');
        return slash >= 0 ? r.substring(0, slash) : r;
    }
}

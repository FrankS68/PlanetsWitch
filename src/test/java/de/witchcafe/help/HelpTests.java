package de.witchcafe.help;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.junit.jupiter.api.Test;

import de.witchcafe.help.Help.Topic;
import de.witchcafe.i18n.Texts;

/** "Wie geht das?": topics from help/hilfe.md for the current page */
class HelpTests {

    static final String MD = """
            # Hilfe
            <!--
            ## kein Thema
            -->

            ## Tree
            Seiten: "", gallery

            Text **fett**.

            ## Duplikate
            Seiten: duplicates
            Hashes berechnen.
            Seiten: nicht hier

            ## Ohne Seite
            Nur Text.
            """;

    @Test
    void themenUndSeiten() {
        Help help = Help.parse(MD);
        assertEquals(List.of("Tree", "Duplikate", "Ohne Seite"), help.topics().stream().map(Topic::title).toList());
        Topic tree = help.topics().get(0);
        assertEquals(Set.of("", "gallery"), tree.pages());
        assertEquals("Text **fett**.", tree.body());
        assertEquals("Hashes berechnen.\nSeiten: nicht hier", help.topics().get(1).body());
        assertEquals(Set.of(), help.topics().get(2).pages());
    }

    @Test
    void startJeSeite() {
        Help help = Help.parse(MD);
        assertEquals("Tree", help.start("").orElseThrow().title());
        assertEquals("Tree", help.start("/gallery?folder=x").orElseThrow().title());
        assertEquals("Duplikate", help.start("duplicates").orElseThrow().title());
        assertEquals("Tree", help.start("unbekannt").orElseThrow().title(), "sonst das erste Thema");
        assertTrue(help.forPage("unbekannt").isEmpty());
        assertEquals("gallery", Help.normalize("/gallery/123?x=1"));
    }

    @Test
    void suche() {
        Help help = Help.parse(MD);
        assertEquals(List.of("Duplikate"), help.search("hashes DUPLIKATE").stream().map(Topic::title).toList());
        assertTrue(help.search("gibtsnicht").isEmpty());
        assertEquals(3, help.search(" ").size());
    }

    /** every page has a topic, and topics only name pages that exist */
    @Test
    void mitgelieferteHilfe() {
        Texts.LOCALES.forEach(HelpTests::pruefeHilfe);
        List<Set<String>> german = Help.bundled(Locale.GERMANY).topics().stream().map(Topic::pages).toList();
        for (Locale locale : Texts.LOCALES) {
            assertEquals(german, Help.bundled(locale).topics().stream().map(Topic::pages).toList(), "Themen in " + locale);
        }
    }

    private static void pruefeHilfe(Locale locale) {
        Help help = Help.bundled(locale);
        assertTrue(help.topics().size() >= 10);
        Set<String> pages = Set.of("", "topofficers", "Games", "players", "graph", "playerpairs", "playeranalysis",
                "analysis", "playermatrix", "details", "events", "rawscores", "shipscores", "ScoreShipss",
                "vertiefung-fragen", "wuensche", "admin");
        for (String page : pages) {
            assertFalse(help.forPage(page).isEmpty(), "Thema für Seite „" + page + "“");
        }
        help.topics().forEach(t -> assertTrue(pages.containsAll(t.pages()), t.title() + ": " + t.pages()));
        help.topics().forEach(t -> assertFalse(t.body().isBlank(), t.title()));
    }

    @Test
    void dialogZeigtThemaZurSeite() {
        HelpDialog dialog = new HelpDialog(Help.parse(MD), "duplicates");
        assertEquals("Duplikate", dialog.shown().title());
    }
}

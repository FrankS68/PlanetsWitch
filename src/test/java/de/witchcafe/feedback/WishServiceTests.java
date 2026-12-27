package de.witchcafe.feedback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import de.witchcafe.feedback.VikunjaClient.Target;
import de.witchcafe.feedback.VikunjaClient.Task;
import de.witchcafe.feedback.VikunjaClient.TaskState;
import de.witchcafe.feedback.VikunjaClient.VikunjaException;
import de.witchcafe.feedback.WishService.Context;

class WishServiceTests {

    private static final Context MORGANA = new Context("/graph?player=1", "planets:morgana", "Morgana");

    /** remembers what would go to Vikunja */
    private static class FakeClient extends VikunjaClient {
        final List<String> titles = new ArrayList<>();
        final List<String> descriptions = new ArrayList<>();
        Target target;
        boolean down;

        @Override
        public Task createTask(Target target, String title, String description) {
            if (down) throw new VikunjaException("nicht erreichbar");
            this.target = target;
            titles.add(title);
            descriptions.add(description);
            return new Task(titles.size(), "#" + titles.size(), "");
        }

        @Override
        void checkToken(Target target) {
        }

        @Override
        public TaskState taskState(Target target, long taskId) {
            return taskId == 1 ? TaskState.DONE : TaskState.OPEN;
        }
    }

    private final List<Wish> stored = new ArrayList<>();
    private VikunjaSettings settings;
    private final FakeClient client = new FakeClient();
    private final VikunjaSettingsRepository settingsRepository = mock(VikunjaSettingsRepository.class);
    private final WishRepository wishRepository = mock(WishRepository.class);
    private final WishService service = new WishService(settingsRepository, wishRepository, client);

    @BeforeEach
    void storeInMemory() {
        when(settingsRepository.findById(any())).thenAnswer(call -> Optional.ofNullable(settings));
        when(settingsRepository.save(any())).thenAnswer(call -> settings = call.getArgument(0));
        when(wishRepository.save(any())).thenAnswer(call -> {
            Wish wish = call.getArgument(0);
            if (!stored.contains(wish)) stored.add(wish);
            return wish;
        });
        when(wishRepository.findByTaskIdIsNullOrderByCreatedAtAsc())
                .thenAnswer(call -> stored.stream().filter(wish -> wish.getTaskId() == null).toList());
    }

    private void setUpVikunja() {
        service.save(" https://v.fritz.box ", 15L, " tk_x ");
    }

    @Test
    void wishBecomesTask() {
        setUpVikunja();
        Wish wish = service.submit("Sortieren\n\nIn der <Liste> fehlt das.  ", MORGANA);
        assertEquals(1L, wish.getTaskId());
        assertEquals("Sortieren\n\nIn der <Liste> fehlt das.", wish.getText());
        assertEquals(new Target("https://v.fritz.box", 15, "tk_x"), client.target);
        assertEquals(List.of("Sortieren"), client.titles);
        String html = client.descriptions.get(0);
        assertTrue(html.startsWith("<p>Sortieren</p><p>In der &lt;Liste&gt; fehlt das.</p>"), html);
        assertTrue(html.contains("Seite: /graph?player=1"), html);
        assertTrue(html.contains("Von: Morgana"), html);
    }

    @Test
    void wishIsKeptWithoutVikunjaAndSentLater() {
        assertNull(service.submit("eins", MORGANA).getTaskId());
        assertEquals(1, stored.size());
        assertThrows(VikunjaException.class, service::sendPending);

        setUpVikunja();
        client.down = true;
        assertNull(service.submit("zwei", MORGANA).getTaskId());
        assertEquals(2, stored.size());
        assertThrows(VikunjaException.class, service::sendPending);

        client.down = false;
        assertEquals(2, service.sendPending());
        assertEquals(List.of("eins", "zwei"), client.titles);
        assertEquals(0, service.sendPending(), "nothing twice");
    }

    @Test
    void statesOnlyOfWishesWithTask() {
        assertEquals(Map.of(), service.states(List.of(service.submit("ohne", MORGANA))));
        setUpVikunja();
        service.submit("a", MORGANA);
        service.submit("b", MORGANA);
        assertEquals(Map.of(1L, TaskState.DONE, 2L, TaskState.OPEN), service.states(stored));
        service.forgetToken();
        assertThrows(VikunjaException.class, () -> service.states(stored));
    }

    @Test
    void tokenStaysUnlessReplacedAndIsNeverPrinted() {
        setUpVikunja();
        service.save("https://v.fritz.box", 16L, "");
        assertTrue(service.settings().isComplete());
        assertFalse(service.settings().toString().contains("tk_x"));
        service.forgetToken();
        assertFalse(service.settings().isComplete());
    }

    @Test
    void projectFromAddress() {
        assertEquals(15L, WishService.projectId("http://vikunja.test:3456/projects/15/61"));
        assertEquals(15L, WishService.projectId(" 15 "));
        assertEquals(15L, WishService.projectId("https://v.fritz.box/projects/15?x=1"));
        assertNull(WishService.projectId("abc"));
        assertNull(WishService.projectId("0"));
        assertEquals("http://vikunja.test:3456", WishService.baseUrl("http://vikunja.test:3456/projects/15/61"));
        assertNull(WishService.baseUrl("15"));

        VikunjaPanel panel = new VikunjaPanel(service);
        panel.project.setValue("http://vikunja.test:3456/projects/15/61");
        assertEquals("15", panel.project.getValue());
        assertEquals("http://vikunja.test:3456", panel.url.getValue());
    }

    @Test
    void titleIsTheShortenedFirstLine() {
        assertEquals("Kurz", WishService.title("  Kurz \nmehr"));
        String title = WishService.title("Wort ".repeat(30));
        assertTrue(title.length() <= WishService.TITLE_LENGTH, title);
        assertTrue(title.endsWith("Wort…"), title);
    }

    @Test
    void emptyWishCannotBeSent() {
        WishDialog dialog = new WishDialog(service, MORGANA);
        assertFalse(dialog.send.isEnabled());
        dialog.text.setValue("  ");
        assertFalse(dialog.send.isEnabled());
        dialog.text.setValue("doof");
        assertTrue(dialog.send.isEnabled());
    }
}

package de.witchcafe.feedback;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import de.witchcafe.feedback.VikunjaClient.Target;
import de.witchcafe.feedback.VikunjaClient.TaskState;
import de.witchcafe.feedback.VikunjaClient.VikunjaException;

/**
 * "Das ist doof": stores the wishes of the users and creates a task in Vikunja for each, like in VFS.
 * Unlike there a wish is stored first and also kept without Vikunja, because the public server
 * cannot reach the one at home; an admin can send the kept ones later.
 */
@Service
public class WishService {

    private static final Logger log = LoggerFactory.getLogger(WishService.class);

    /** Vikunja does not cut long titles, but its list becomes unreadable */
    static final int TITLE_LENGTH = 80;

    /** the page a wish comes from and its user (id and name) */
    public record Context(String page, String userId, String user) {}

    private final VikunjaSettingsRepository repository;
    private final WishRepository wishes;
    private final VikunjaClient client;
    private final Clock clock;

    @Autowired
    public WishService(VikunjaSettingsRepository repository, WishRepository wishes, VikunjaClient client) {
        this(repository, wishes, client, Clock.systemDefaultZone());
    }

    WishService(VikunjaSettingsRepository repository, WishRepository wishes, VikunjaClient client, Clock clock) {
        this.repository = repository;
        this.wishes = wishes;
        this.client = client;
        this.clock = clock;
    }

    public VikunjaSettings settings() {
        return repository.findById(VikunjaSettings.ID).orElseGet(VikunjaSettings::new);
    }

    /** stores address and project; the token only if a new one was entered */
    public VikunjaSettings save(String baseUrl, @Nullable Long projectId, @Nullable String newToken) {
        VikunjaSettings settings = settings();
        settings.setBaseUrl(baseUrl);
        settings.setProjectId(projectId);
        if (newToken != null && !newToken.isBlank()) settings.setApiToken(newToken.strip());
        return repository.save(settings);
    }

    public void forgetToken() {
        VikunjaSettings settings = settings();
        settings.setApiToken(null);
        repository.save(settings);
    }

    /**
     * Checks the connection with the entered values, without a new token with the stored one.
     * Returns the name of the project.
     */
    public String test(String baseUrl, @Nullable Long projectId, @Nullable String newToken) {
        if (projectId == null || projectId <= 0) throw new VikunjaException("Bitte die Nummer des Projekts eintragen.");
        String token = newToken != null && !newToken.isBlank() ? newToken.strip() : settings().target().token();
        return client.projectTitle(new Target(baseUrl, projectId, token));
    }

    /** Stores the wish and tries to create its task; the user need not care whether Vikunja answers. */
    public synchronized Wish submit(String text, Context context) {
        if (text == null || text.isBlank()) throw new IllegalArgumentException("empty wish");
        Wish wish = wishes.save(new Wish(text.strip(), context, clock.instant()));
        VikunjaSettings settings = settings();
        if (settings.isComplete()) {
            try {
                wish = createTask(settings, wish);
            } catch (VikunjaException e) {
                log.warn("wish {} is kept, Vikunja did not take it: {}", wish.getId(), e.getMessage());
            }
        }
        return wish;
    }

    /** number of wishes that have no task in Vikunja yet */
    public long pending() {
        return wishes.countByTaskIdIsNull();
    }

    /** Creates the missing tasks, oldest first; stops at the first error. Returns how many were created. */
    public synchronized int sendPending() {
        VikunjaSettings settings = settings();
        if (!settings.isComplete()) throw new VikunjaException("Vikunja ist noch nicht eingerichtet.");
        List<Wish> pending = wishes.findByTaskIdIsNullOrderByCreatedAtAsc();
        pending.forEach(wish -> createTask(settings, wish));
        return pending.size();
    }

    private Wish createTask(VikunjaSettings settings, Wish wish) {
        wish.setTaskId(client.createTask(settings.target(), title(wish.getText()), description(wish)).id());
        return wishes.save(wish);
    }

    /** the wishes of a user, newest first, or those of all users */
    public List<Wish> wishes(String userId, boolean all) {
        return all ? wishes.findAllByOrderByCreatedAtDesc() : wishes.findByUserIdOrderByCreatedAtDesc(userId);
    }

    /**
     * State of the tasks in Vikunja by task number, without the wishes that have no task. Throws
     * {@link VikunjaException} if Vikunja is not set up or reachable or the token lacks the right.
     */
    public Map<Long, TaskState> states(List<Wish> list) {
        Map<Long, TaskState> states = new LinkedHashMap<>();
        List<Long> taskIds = list.stream().map(Wish::getTaskId).filter(id -> id != null).distinct().toList();
        if (taskIds.isEmpty()) return states;
        VikunjaSettings settings = settings();
        if (!settings.isComplete()) throw new VikunjaException("Vikunja ist nicht eingerichtet.");
        client.checkToken(settings.target());
        taskIds.forEach(id -> states.put(id, client.taskState(settings.target(), id)));
        return states;
    }

    private static final Pattern PROJECT_LINK = Pattern.compile("^(.*?)/projects/(\\d+)(?:[/?#].*)?$");

    /**
     * Project number from the input: {@code 15} or the address in Vikunja
     * ({@code http://…/projects/15/61}: 15 is the project, 61 only the view). Otherwise null.
     */
    static @Nullable Long projectId(@Nullable String input) {
        if (input == null) return null;
        String in = input.strip();
        Matcher m = PROJECT_LINK.matcher(in);
        String digits = m.matches() ? m.group(2) : in;
        if (!digits.matches("\\d{1,18}")) return null;
        long id = Long.parseLong(digits);
        return id > 0 ? id : null;
    }

    /** address of Vikunja from the address of a project, otherwise null */
    static @Nullable String baseUrl(@Nullable String projectLink) {
        if (projectLink == null) return null;
        Matcher m = PROJECT_LINK.matcher(projectLink.strip());
        return m.matches() && m.group(1).matches("https?://.+") ? m.group(1) : null;
    }

    /** first line, at most {@value #TITLE_LENGTH} characters, shortened with "…" */
    static String title(String text) {
        String first = text.strip().lines().findFirst().orElse("").strip();
        if (first.length() <= TITLE_LENGTH) return first;
        int cut = first.lastIndexOf(' ', TITLE_LENGTH - 1);
        return first.substring(0, cut > TITLE_LENGTH / 2 ? cut : TITLE_LENGTH - 1).strip() + "…";
    }

    /** the whole text as HTML (Vikunja shows the description as HTML), below it where it comes from */
    static String description(Wish wish) {
        StringBuilder html = new StringBuilder();
        for (String paragraph : wish.getText().split("\\n\\s*\\n")) {
            html.append("<p>").append(HtmlUtils.htmlEscape(paragraph.strip()).replace("\n", "<br>")).append("</p>");
        }
        html.append("<hr><p><em>Aus Planetswitch – „Das ist doof“</em><br>")
                .append("Seite: ").append(HtmlUtils.htmlEscape(wish.getPage())).append("<br>")
                .append("Von: ").append(HtmlUtils.htmlEscape(wish.getUserName() == null ? wish.getUserId() : wish.getUserName()))
                .append("</p>");
        return html.toString();
    }
}

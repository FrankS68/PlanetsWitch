package de.witchcafe.feedback;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Talks to the REST API of Vikunja: checks the project and creates tasks (taken over from VFS).
 * The token only goes into the Authorization header, never into a message.
 */
@Component
public class VikunjaClient {

    /** where to: address (with or without {@code /api/v1}), project number and API token */
    public record Target(String baseUrl, long projectId, @Nullable String token) {
        @Override
        public String toString() {
            return "Target[" + baseUrl + ", Projekt " + projectId + "]";
        }
    }

    /** a created task: number, identifier like {@code #12} and link to the page in Vikunja */
    public record Task(long id, String identifier, String url) {}

    /** an error with a message for the user, without the token */
    public static class VikunjaException extends RuntimeException {
        public VikunjaException(String message) {
            super(message);
        }
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final HttpClient http;
    private final Duration timeout;

    public VikunjaClient() {
        this(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build(), Duration.ofSeconds(30));
    }

    VikunjaClient(HttpClient http, Duration timeout) {
        this.http = http;
        this.timeout = timeout;
    }

    /** right of the token for "Verbindung testen" (GET /projects/{id}) */
    static final String RIGHT_PROJECT = "Projects → read_one";
    /** right of the token for "Das ist doof" (PUT /projects/{id}/tasks) */
    static final String RIGHT_TASK = "Tasks → create";
    /** right of the token for the state on "Meine Wünsche" (GET /tasks/{id}) */
    static final String RIGHT_STATUS = "Tasks → read_one";

    /** state of a task in Vikunja */
    public enum TaskState { OPEN, DONE, GONE }

    /**
     * Checks address, token and project; returns the name of the project. First the token itself
     * ({@code /token/test} checks no rights), because Vikunja answers 401 for a valid token without
     * the needed right just like for a wrong one.
     */
    public String projectTitle(Target target) {
        checkToken(target);
        JsonNode project = send(target, request(target, "/projects/" + target.projectId()).GET(),
                "Der Token ist gültig, darf das Projekt aber nicht lesen: im Vikunja-Token das Recht „"
                        + RIGHT_PROJECT + "“ anhaken.");
        return project.path("title").asString("Projekt " + target.projectId());
    }

    /** Is the token valid at all? An older Vikunja without {@code /token/test} (404) counts as yes. */
    void checkToken(Target target) {
        try {
            send(target, request(target, "/token/test").GET(), null);
        } catch (NotFound e) {
            // exists since Vikunja 0.22; otherwise the request for the project decides
        }
    }

    /** creates a task in the project; the description is HTML */
    public Task createTask(Target target, String title, String description) {
        ObjectNode body = JSON.createObjectNode();
        body.put("title", title);
        body.put("description", description);
        JsonNode task = send(target, request(target, "/projects/" + target.projectId() + "/tasks")
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))),
                "Vikunja lehnt den Token ab: ungültig, abgelaufen oder ohne das Recht „" + RIGHT_TASK + "“.");
        long id = task.path("id").asLong();
        String identifier = task.path("identifier").asString("");
        if (identifier.isBlank()) identifier = "#" + task.path("index").asLong(id);
        return new Task(id, identifier, webBase(target.baseUrl()) + "/tasks/" + id);
    }

    /** Is the task done? Deleted tasks (404) are {@link TaskState#GONE}. */
    public TaskState taskState(Target target, long taskId) {
        try {
            JsonNode task = send(target, request(target, "/tasks/" + taskId).GET(),
                    "Für den Status braucht der Vikunja-Token das Recht „" + RIGHT_STATUS + "“.");
            return task.path("done").asBoolean(false) ? TaskState.DONE : TaskState.OPEN;
        } catch (NotFound e) {
            return TaskState.GONE;
        }
    }

    /** 404: no such project or task, or for the token test a Vikunja that is too old */
    static class NotFound extends VikunjaException {
        NotFound(String message) {
            super(message);
        }
    }

    private HttpRequest.Builder request(Target target, String path) {
        if (target.token() == null || target.token().isBlank()) {
            throw new VikunjaException("Kein API-Token eingetragen.");
        }
        return HttpRequest.newBuilder(uri(target.baseUrl(), path))
                .timeout(timeout)
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + target.token().strip());
    }

    /**
     * @param unauthorized message for a 401 if the token has been checked already; {@code null}: the
     *                     token itself is invalid
     */
    private JsonNode send(Target target, HttpRequest.Builder request, @Nullable String unauthorized) {
        HttpResponse<String> response;
        try {
            response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new VikunjaException(host(target.baseUrl()) + " nicht erreichbar: "
                    + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new VikunjaException("Abgebrochen");
        }
        int status = response.statusCode();
        JsonNode json = parse(response.body());
        if (status >= 200 && status < 300) {
            if (json == null) throw new VikunjaException("Vikunja hat keine gültige Antwort geschickt (HTTP " + status + ").");
            return json;
        }
        String message = json == null ? "" : json.path("message").asString("");
        if (status == 404) {
            throw new NotFound("Projekt " + target.projectId() + " gibt es nicht, oder die Adresse stimmt nicht.");
        }
        throw new VikunjaException(switch (status) {
            case 401 -> unauthorized != null ? unauthorized : invalidToken(target.token());
            case 403 -> "Der Token darf in Projekt " + target.projectId() + " nichts anlegen"
                    + " (Rechte „" + RIGHT_PROJECT + "“ und „" + RIGHT_TASK + "“ nötig, und Zugriff aufs Projekt).";
            default -> "Vikunja antwortet mit HTTP " + status + (message.isBlank() ? "" : ": " + message);
        });
    }

    /** Vikunja tokens start with {@code tk_}; otherwise the browser often filled in a password */
    static String invalidToken(@Nullable String token) {
        String text = "Vikunja lehnt den Token ab (ungültig oder abgelaufen).";
        if (token != null && !token.strip().startsWith("tk_")) {
            text += " Vikunja-Tokens beginnen mit „tk_“ – hat der Browser vielleicht ein gespeichertes Passwort"
                    + " eingesetzt?";
        }
        return text;
    }

    private static @Nullable JsonNode parse(@Nullable String body) {
        if (body == null || body.isBlank()) return null;
        try {
            return JSON.readTree(body);
        } catch (JacksonException e) {
            return null;
        }
    }

    /** {@code https://vikunja.fritz.box/} oder {@code …/api/v1} → {@code https://vikunja.fritz.box}. */
    static String webBase(String baseUrl) {
        String b = baseUrl == null ? "" : baseUrl.strip();
        while (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        if (b.endsWith("/api/v1")) b = b.substring(0, b.length() - "/api/v1".length());
        return b;
    }

    static URI uri(String baseUrl, String path) {
        try {
            URI uri = URI.create(webBase(baseUrl) + "/api/v1" + path);
            if (uri.getScheme() == null || uri.getHost() == null
                    || !(uri.getScheme().equals("http") || uri.getScheme().equals("https"))) {
                throw new IllegalArgumentException();
            }
            return uri;
        } catch (IllegalArgumentException e) {
            throw new VikunjaException("Ungültige Adresse: „" + baseUrl + "“ (z. B. https://vikunja.fritz.box)");
        }
    }

    private static String host(String baseUrl) {
        try {
            String h = URI.create(webBase(baseUrl)).getHost();
            return h == null ? baseUrl : h;
        } catch (IllegalArgumentException e) {
            return baseUrl;
        }
    }
}

package de.witchcafe.account;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.zip.GZIPInputStream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

/** Reads public profiles from planets.nu, without a login there. */
@Component
public class PlanetsProfileClient {

    private final String url;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public PlanetsProfileClient(
            @Value("${planetswitch.profile-url:https://api.planets.nu/account/loadprofile}") String url) {
        this.url = url;
    }

    /**
     * The profile by the name in any upper/lower case. Empty when planets.nu reports an error: it does
     * not tell an unknown name from other errors.
     *
     * @throws IOException if planets.nu does not answer, or not as expected
     */
    public Optional<PlanetsProfile> load(String name) throws IOException {
        // the name is typed by users, so it must not be able to add parameters
        HttpRequest request = HttpRequest.newBuilder(
                URI.create(url + "?username=" + URLEncoder.encode(name, StandardCharsets.UTF_8)))
                .timeout(Duration.ofSeconds(15)).build();
        try {
            HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                throw new IOException("planets.nu answers with HTTP " + response.statusCode());
            }
            return parse(unzip(response.body()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", e);
        }
    }

    static Optional<PlanetsProfile> parse(String json) throws IOException {
        try {
            JsonObject answer = JsonParser.parseString(json).getAsJsonObject();
            if (!(answer.get("account") instanceof JsonObject account)) {
                return Optional.empty();
            }
            JsonElement description = account.get("description");
            return Optional.of(new PlanetsProfile(account.get("id").getAsLong(), account.get("username").getAsString(),
                    description == null || description.isJsonNull() ? "" : description.getAsString()));
        } catch (JsonParseException | IllegalStateException | NullPointerException | UnsupportedOperationException
                | NumberFormatException e) {
            throw new IOException("unexpected answer of planets.nu", e);
        }
    }

    /** planets.nu also sends gzip when nobody asked for it */
    private static String unzip(byte[] body) throws IOException {
        if (body.length < 2 || body[0] != (byte) 0x1f || body[1] != (byte) 0x8b) {
            return new String(body, StandardCharsets.UTF_8);
        }
        try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(body))) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}

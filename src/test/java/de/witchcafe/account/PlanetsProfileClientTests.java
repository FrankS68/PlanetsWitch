package de.witchcafe.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

class PlanetsProfileClientTests {

    @Test
    void parsesProfile() throws IOException {
        assertEquals(Optional.of(new PlanetsProfile(42, "lomize", "witch-ABC")), PlanetsProfileClient.parse("""
                {"account": {"id":42,"username":"lomize","description":"witch-ABC"},"success": true}"""));
        assertEquals("", PlanetsProfileClient.parse("""
                {"account": {"id":42,"username":"lomize","description":null}}""").orElseThrow().description());
        assertEquals(Optional.empty(), PlanetsProfileClient.parse("""
                {"success":false,"error":"An API error has occurred. Reference: 172c3003"}"""));
        assertThrows(IOException.class, () -> PlanetsProfileClient.parse("<html>"));
        assertThrows(IOException.class, () -> PlanetsProfileClient.parse("{\"account\": {}}"));
    }

    @Test
    void sendsTheNameAsOneParameterAndUnzips() throws IOException {
        AtomicReference<String> query = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            query.set(exchange.getRequestURI().getRawQuery());
            ByteArrayOutputStream zipped = new ByteArrayOutputStream();
            try (GZIPOutputStream out = new GZIPOutputStream(zipped)) {
                out.write("{\"account\":{\"id\":1,\"username\":\"ä\",\"description\":\"\"}}".getBytes(StandardCharsets.UTF_8));
            }
            exchange.sendResponseHeaders(200, zipped.size());
            exchange.getResponseBody().write(zipped.toByteArray());
            exchange.close();
        });
        server.start();
        try {
            PlanetsProfileClient client = new PlanetsProfileClient(
                    "http://" + server.getAddress().getHostString() + ":" + server.getAddress().getPort() + "/");
            assertEquals("ä", client.load("a&username=b c").orElseThrow().name());
            assertEquals("username=a%26username%3Db+c", query.get());
        } finally {
            server.stop(0);
        }
    }
}

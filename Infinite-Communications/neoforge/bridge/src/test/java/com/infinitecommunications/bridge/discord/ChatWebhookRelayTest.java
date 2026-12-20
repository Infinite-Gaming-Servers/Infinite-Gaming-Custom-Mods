package com.infinitecommunications.bridge.discord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class ChatWebhookRelayTest {
    @Test
    void relaysTheDisplayNameWithoutAllowingMentions() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var body = new CompletableFuture<String>();
        server.createContext("/relay", exchange -> {
            try {
                body.complete(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                exchange.sendResponseHeaders(204, -1);
            } finally {
                exchange.close();
            }
        });
        server.start();
        try {
            URI endpoint = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/relay");
            String avatar = "https://example.invalid/avatar/RealAccount";
            var author = new DiscordAuthor("⚙ Developer | ", "⚙ Developer | Zoë", "");
            var request = ChatWebhook.request(endpoint, avatar, author.webhookName(), "Hello @everyone");
            var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.discarding());
            var payload = JsonParser.parseString(body.get(3, TimeUnit.SECONDS)).getAsJsonObject();
            assertEquals(204, response.statusCode());
            assertEquals("⚙ Developer | Zoë", payload.get("username").getAsString());
            assertEquals(avatar, payload.get("avatar_url").getAsString());
            assertEquals("Hello @everyone", payload.get("content").getAsString());
            assertTrue(payload.getAsJsonObject("allowed_mentions").getAsJsonArray("parse").isEmpty());
        } finally {
            server.stop(0);
        }
    }
}

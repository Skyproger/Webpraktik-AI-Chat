package ru.webpraktik.assistant;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import java.util.function.Supplier;
import ru.webpraktik.assistant.Answerer.ModelException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Access token of the GigaChat API. The authorization key is exchanged for a token that lives about
 * 30 minutes; the token is cached and requested again one minute before it expires.
 */
final class GigaChatToken implements Supplier<String> {

    static final String DEFAULT_OAUTH_URL = "https://ngw.devices.sberbank.ru:9443/api/v2/oauth";
    private static final Duration REFRESH_MARGIN = Duration.ofMinutes(1);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final URI url;
    private final String authKey;
    private final String scope;
    private final Duration timeout;
    private final HttpClient client;
    private final Clock clock;
    private String token;
    private long expiresAtMs;

    GigaChatToken(String oauthUrl, String authKey, String scope, Duration timeout, HttpClient client, Clock clock) {
        this.url = URI.create(oauthUrl);
        this.authKey = authKey;
        this.scope = scope;
        this.timeout = timeout;
        this.client = client;
        this.clock = clock;
    }

    @Override
    public synchronized String get() {
        if (token == null || clock.millis() >= expiresAtMs - REFRESH_MARGIN.toMillis()) {
            refresh();
        }
        return token;
    }

    private void refresh() {
        HttpRequest request = HttpRequest.newBuilder(url)
                .timeout(timeout)
                .header("Authorization", "Basic " + authKey)
                .header("RqUID", UUID.randomUUID().toString())
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("scope=" + URLEncoder.encode(scope, StandardCharsets.UTF_8)))
                .build();
        HttpResponse<String> response;
        try {
            response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new ModelException("GigaChat token request failed: " + e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ModelException("GigaChat token request was interrupted");
        }
        if (response.statusCode() / 100 != 2) {
            throw new ModelException("GigaChat token request failed: HTTP " + response.statusCode());
        }
        JsonNode data;
        try {
            data = JSON.readTree(response.body());
        } catch (JacksonException e) {
            throw new ModelException("GigaChat token response is not JSON");
        }
        if (!data.path("access_token").isString() || !data.path("expires_at").isNumber()) {
            throw new ModelException("GigaChat token response has no access_token or expires_at");
        }
        token = data.path("access_token").stringValue();
        expiresAtMs = data.path("expires_at").longValue();
    }
}

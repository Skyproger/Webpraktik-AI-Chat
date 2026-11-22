package ru.webpraktik.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** GigaChat token exchange against a fake OAuth endpoint and a fake model endpoint. */
class GigaChatTokenTest {

    private static final long NOW = 1_800_000_000_000L;

    private HttpServer server;
    private final AtomicLong now = new AtomicLong(NOW);
    private final AtomicInteger issued = new AtomicInteger();
    private final List<Map<String, String>> oauthRequests = new CopyOnWriteArrayList<>();
    private final List<String> modelAuthorization = new CopyOnWriteArrayList<>();
    private volatile int oauthStatus = 200;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/oauth", exchange -> {
            oauthRequests.add(Map.of(
                    "authorization", exchange.getRequestHeaders().getFirst("Authorization"),
                    "rquid", String.valueOf(exchange.getRequestHeaders().getFirst("RqUID")),
                    "body", new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            int n = issued.incrementAndGet();
            byte[] body = ("{\"access_token\":\"token-" + n + "\",\"expires_at\":" + (now.get() + 30 * 60_000) + "}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(oauthStatus, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.createContext("/v1/chat/completions", exchange -> {
            modelAuthorization.add(exchange.getRequestHeaders().getFirst("Authorization"));
            exchange.getRequestBody().readAllBytes();
            byte[] body = "{\"choices\":[{\"message\":{\"content\":\"ок\"}}]}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private String base() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private GigaChatToken token() {
        Clock clock = new Clock() {
            @Override
            public java.time.ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return Instant.ofEpochMilli(now.get());
            }
        };
        Duration timeout = Duration.ofSeconds(2);
        return new GigaChatToken(base() + "/oauth", "a2V5", "GIGACHAT_API_B2B", timeout,
                HttpClients.create(timeout, null), clock);
    }

    @Test
    void exchangesTheAuthorizationKeyForATokenAndCachesIt() {
        GigaChatToken token = token();
        assertThat(token.get()).isEqualTo("token-1");
        assertThat(token.get()).isEqualTo("token-1");
        assertThat(oauthRequests).hasSize(1);
        Map<String, String> request = oauthRequests.get(0);
        assertThat(request.get("authorization")).isEqualTo("Basic a2V5");
        assertThat(request.get("rquid")).matches("[0-9a-f-]{36}");
        assertThat(request.get("body")).isEqualTo("scope=GIGACHAT_API_B2B");
    }

    @Test
    void requestsANewTokenOneMinuteBeforeExpiry() {
        GigaChatToken token = token();
        token.get();
        now.addAndGet(28 * 60_000);
        assertThat(token.get()).isEqualTo("token-1");
        now.addAndGet(60_000);
        assertThat(token.get()).isEqualTo("token-2");
        assertThat(oauthRequests).hasSize(2);
    }

    @Test
    void anOauthErrorIsAModelFailure() {
        oauthStatus = 401;
        assertThatThrownBy(() -> token().get())
                .isInstanceOf(Answerer.ModelException.class)
                .hasMessageContaining("HTTP 401");
    }

    @Test
    void theModelRequestCarriesTheToken() {
        Duration timeout = Duration.ofSeconds(2);
        Answerer answerer = new OpenAiCompatibleAnswerer(base() + "/v1", "GigaChat", token(), timeout, false,
                HttpClients.create(timeout, null));
        answerer.warmUp();
        assertThat(modelAuthorization).containsExactly("Bearer token-1");
    }

    @Test
    void settingsRejectTwoKinds() {
        Map<String, String> env = Map.of("LLM_API_KEY", "x", "GIGACHAT_AUTH_KEY", "y");
        assertThatThrownBy(() -> new Settings(env::get))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("GIGACHAT_AUTH_KEY");
    }
}

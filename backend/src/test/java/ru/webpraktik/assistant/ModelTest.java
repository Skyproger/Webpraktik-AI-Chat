package ru.webpraktik.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The OpenAI-compatible mode against a fake endpoint. No real model is involved. */
class ModelTest {

    private static Store store;
    private HttpServer server;
    private final AtomicReference<String> lastRequest = new AtomicReference<>("");
    private volatile int status = 200;
    private volatile String reply = "";
    private volatile long delayMillis = 0;

    @BeforeAll
    static void index() {
        store = TestSupport.store("model");
    }

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            lastRequest.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] body = reply.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private Assistant assistant() {
        String base = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
        return new Assistant(store, new OpenAiCompatibleAnswerer(base, "test-model", "", Duration.ofMillis(700), true), 6);
    }

    /** A chat completion whose message content is the given JSON text. */
    private static String completion(String content) {
        return TestSupport.JSON.writeValueAsString(
                Map.of("choices", List.of(Map.of("message", Map.of("role", "assistant", "content", content)))));
    }

    @Test
    void answerWithVerbatimQuoteIsShownWithItsSource() {
        reply = completion("""
                {"answerable": true, "answer": "Шаблон лежит в базе знаний.", "citations": [{"fragment": 1, "quote": "Шаблон брифа находится в разделе «Маркетинг» базы знаний."}]}""");
        Assistant.AskResult result = assistant().ask(TestSupport.Q_BRIEF, "newcomer");
        assertThat(result.status()).isEqualTo(Assistant.STATUS_ANSWERED);
        assertThat(result.answer()).isEqualTo("Шаблон лежит в базе знаний.");
        assertThat(result.sources()).extracting(Assistant.Source::documentId).containsExactly("brief");
    }

    @Test
    void answerWithoutVerifiableQuoteIsRefused() {
        reply = completion("""
                {"answerable": true, "answer": "Шаблон выдаёт бухгалтерия.", "citations": [{"fragment": 1, "quote": "Шаблон выдаёт бухгалтерия."}]}""");
        assertThat(assistant().ask(TestSupport.Q_BRIEF, "newcomer")).isEqualTo(Assistant.AskResult.REFUSAL);
        reply = completion("{\"answerable\": true, \"answer\": \"Без цитат.\", \"citations\": []}");
        assertThat(assistant().ask(TestSupport.Q_BRIEF, "newcomer")).isEqualTo(Assistant.AskResult.REFUSAL);
    }

    @Test
    void modelMaySayThereIsNoAnswer() {
        reply = completion("{\"answerable\": false, \"answer\": \"\", \"citations\": []}");
        assertThat(assistant().ask(TestSupport.Q_BRIEF, "newcomer")).isEqualTo(Assistant.AskResult.REFUSAL);
    }

    @Test
    void failuresAreModelErrorsNotRefusals() {
        status = 500;
        reply = "{}";
        assertThatThrownBy(() -> assistant().ask(TestSupport.Q_BRIEF, "newcomer")).isInstanceOf(Answerer.ModelException.class);
        status = 200;
        for (String broken : List.of("not json", "{}", completion("просто текст"), completion("{\"answer\": \"нет поля answerable\"}"),
                completion("{\"answerable\": true, \"answer\": \"\"}"))) {
            reply = broken;
            assertThatThrownBy(() -> assistant().ask(TestSupport.Q_BRIEF, "newcomer"))
                    .as(broken).isInstanceOf(Answerer.ModelException.class);
        }
    }

    @Test
    void timeoutIsAModelError() {
        delayMillis = 2000;
        reply = completion("{\"answerable\": false}");
        assertThatThrownBy(() -> assistant().ask(TestSupport.Q_BRIEF, "newcomer")).isInstanceOf(Answerer.ModelException.class);
    }

    @Test
    void modelReceivesOnlyPassagesOfTheCallersRole() {
        reply = completion("{\"answerable\": false, \"answer\": \"\", \"citations\": []}");
        String question = "Какая внутренняя ставка часа разработчика и как согласовать скидку для клиента?";
        assistant().ask(question, "newcomer");
        assertThat(lastRequest.get()).contains("Вопрос: ").doesNotContain("2 400").doesNotContain("клиентских скидок");
        assistant().ask(question, "manager");
        assertThat(lastRequest.get()).contains("2 400").contains("клиентских скидок");
    }
}

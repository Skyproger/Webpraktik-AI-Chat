package ru.webpraktik.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static ru.webpraktik.assistant.TestSupport.json;
import static ru.webpraktik.assistant.TestSupport.questionBody;
import static ru.webpraktik.assistant.TestSupport.send;

import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;

/** The model endpoint refuses connections: the API reports a failure, not "no answer". */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "DEMO_PASSWORD=test-password", "DB_PATH=target/test-data/model-failure.db",
        "LLM_PROVIDER=openai_compatible", "LLM_BASE_URL=http://127.0.0.1:1/v1", "LLM_MODEL=test-model",
        "LLM_TIMEOUT_S=2", "FRONTEND_DIST=", "PUBLIC_BASE_URL=", "server.address=127.0.0.1"})
class ModelFailureApiTest {

    @Value("${local.server.port}")
    int port;

    @Test
    void modelFailureIsNotARefusal() throws Exception {
        String base = "http://127.0.0.1:" + port;
        HttpResponse<String> login = send("POST", base + "/api/login",
                "{\"login\":\"newcomer\",\"password\":\"test-password\"}", Map.of("Content-Type", "application/json"));
        String cookie = login.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
        Map<String, String> headers = Map.of("Content-Type", "application/json", "Cookie", cookie);

        assertThat(json(send("GET", base + "/health", null, Map.of())).path("answer_mode").stringValue())
                .isEqualTo("openai_compatible");

        HttpResponse<String> failed = send("POST", base + "/api/ask", questionBody(TestSupport.Q_BRIEF), headers);
        assertThat(failed.statusCode()).isEqualTo(503);
        JsonNode body = json(failed);
        assertThat(body.path("error").path("code").stringValue()).isEqualTo("model_unavailable");
        assertThat(body.has("status")).isFalse();
        assertThat(body.has("sources")).isFalse();

        // Nothing was found for the role, so the model is not called and the result is a normal refusal.
        HttpResponse<String> nothing = send("POST", base + "/api/ask", questionBody("ыыыы щщщщ"), headers);
        assertThat(nothing.statusCode()).isEqualTo(200);
        assertThat(json(nothing).path("status").stringValue()).isEqualTo("insufficient_evidence");
    }
}

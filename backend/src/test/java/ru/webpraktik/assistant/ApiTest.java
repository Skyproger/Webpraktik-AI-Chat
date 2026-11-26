package ru.webpraktik.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static ru.webpraktik.assistant.TestSupport.json;
import static ru.webpraktik.assistant.TestSupport.questionBody;
import static ru.webpraktik.assistant.TestSupport.send;

import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "DEMO_PASSWORD=test-password", "DB_PATH=target/test-data/api.db", "LLM_PROVIDER=extractive",
        "CORS_ORIGINS=http://localhost:5173", "FRONTEND_DIST=", "FRONTEND_URL=/", "PUBLIC_BASE_URL=",
        "COOKIE_SECURE=false", "server.address=127.0.0.1"})
class ApiTest {

    private static final String REFUSAL_JSON =
            "{\"status\":\"insufficient_evidence\",\"answer\":\"В доступных материалах нет подтверждённого ответа\",\"sources\":[]}";
    private static final Map<String, String> JSON_TYPE = Map.of("Content-Type", "application/json");

    @Value("${local.server.port}")
    int port;

    private String url(String path) {
        return "http://127.0.0.1:" + port + path;
    }

    /** Logs in through the JSON endpoint and returns the Cookie header value. */
    private String login(String login) throws Exception {
        return login(login, Map.of());
    }

    private String login(String login, Map<String, String> extraHeaders) throws Exception {
        Map<String, String> headers = new HashMap<>(JSON_TYPE);
        headers.putAll(extraHeaders);
        HttpResponse<String> response = send("POST", url("/api/login"),
                "{\"login\":\"" + login + "\",\"password\":\"test-password\"}", headers);
        assertThat(response.statusCode()).isEqualTo(200);
        String cookie = response.headers().firstValue("Set-Cookie").orElseThrow();
        assertThat(cookie).contains("HttpOnly").contains("SameSite=Lax").contains("Path=/");
        return cookie.substring(0, cookie.indexOf(';'));
    }

    private HttpResponse<String> ask(String cookie, String body) throws Exception {
        Map<String, String> headers = new HashMap<>(JSON_TYPE);
        if (cookie != null) {
            headers.put("Cookie", cookie);
        }
        return send("POST", url("/api/ask"), body, headers);
    }

    private static void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).isEqualTo(status);
        JsonNode body = json(response);
        assertThat(body.path("error").path("code").stringValue()).isEqualTo(code);
        assertThat(body.path("error").path("message").stringValue()).isNotBlank();
        assertThat(body.has("status")).isFalse();
    }

    @Test
    void chatHistoryAndPinsBelongToTheAuthenticatedAccount() throws Exception {
        String chatId = UUID.randomUUID().toString();
        String turnId = UUID.randomUUID().toString();
        String manager = login("manager");
        String newcomer = login("newcomer");
        String question = """
                {"question":"Как согласовать скидку для клиента?", "chat_id":"%s",
                 "turn_id":"%s", "account_login":"manager"}
                """.formatted(chatId, turnId);

        assertError(send("GET", url("/api/chats"), null, Map.of()), 401, "unauthenticated");
        HttpResponse<String> answered = ask(manager, question);
        assertThat(answered.statusCode()).isEqualTo(200);
        assertThat(json(answered).path("status").stringValue()).isEqualTo("answered");
        assertThat(ask(manager, question).body()).isEqualTo(answered.body());
        assertError(ask(newcomer, question), 401, "session_changed");

        String path = "/api/chats/" + chatId + "/pin";
        assertError(send("POST", url(path), "{\"account_login\":\"newcomer\",\"pinned\":true}",
                Map.of("Cookie", newcomer, "Content-Type", "application/json")), 404, "not_found");
        assertThat(send("POST", url(path), "{\"account_login\":\"manager\",\"pinned\":true}",
                Map.of("Cookie", manager, "Content-Type", "application/json")).statusCode()).isEqualTo(200);

        String anotherSession = login("manager");
        var restored = json(send("GET", url("/api/chats"), null, Map.of("Cookie", anotherSession)));
        assertThat(restored.path("user").path("login").stringValue()).isEqualTo("manager");
        var saved = restored.path("chats").get(0);
        assertThat(saved.path("id").stringValue()).isEqualTo(chatId);
        assertThat(saved.path("pinned").booleanValue()).isTrue();
        assertThat(saved.path("turns").size()).isEqualTo(1);
        assertThat(saved.path("turns").get(0).path("response")).isEqualTo(json(answered));

        String otherHistory = send("GET", url("/api/chats"), null, Map.of("Cookie", newcomer)).body();
        assertThat(otherHistory).doesNotContain(chatId).doesNotContain("Как согласовать скидку для клиента?");
    }

    @Test
    void healthNeedsNoSession() throws Exception {
        HttpResponse<String> response = send("GET", url("/health"), null, Map.of());
        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode body = json(response);
        assertThat(body.path("status").stringValue()).isEqualTo("ok");
        assertThat(body.path("index_ready").booleanValue()).isTrue();
        assertThat(body.path("documents").intValue()).isEqualTo(TestSupport.documents().size());
        assertThat(body.path("answer_mode").stringValue()).isEqualTo("extractive");
    }

    @Test
    void askWithoutSessionIsUnauthenticatedEvenWithBrokenBody() throws Exception {
        assertError(ask(null, questionBody(TestSupport.Q_BRIEF)), 401, "unauthenticated");
        assertError(ask(null, "not json"), 401, "unauthenticated");
        assertError(ask("session=made-up-token", questionBody(TestSupport.Q_BRIEF)), 401, "unauthenticated");
        assertError(send("GET", url("/api/me"), null, Map.of()), 401, "unauthenticated");
        assertError(send("GET", url("/api/documents"), null, Map.of()), 401, "unauthenticated");
    }

    @Test
    void emptyOrInvalidRequestIsRejected() throws Exception {
        String cookie = login("newcomer");
        for (String body : List.of("", "not json", "[]", "\"строка\"", "{}", "{\"question\": 5}", "{\"question\": null}",
                "{\"question\": \"   \"}", questionBody("я".repeat(ApiController.MAX_QUESTION_CHARS + 1)))) {
            assertError(ask(cookie, body), 400, "invalid_request");
        }
        assertThat(ask(cookie, questionBody("я".repeat(ApiController.MAX_QUESTION_CHARS))).statusCode()).isEqualTo(200);
    }

    @Test
    void wrongCredentialsAreRejected() throws Exception {
        assertError(send("POST", url("/api/login"), "{\"login\":\"newcomer\",\"password\":\"wrong\"}", JSON_TYPE),
                401, "invalid_credentials");
        assertError(send("POST", url("/api/login"), "{\"login\":\"director\",\"password\":\"test-password\"}", JSON_TYPE),
                401, "invalid_credentials");
        assertError(send("POST", url("/api/login"), "{\"login\":\"newcomer\"}", JSON_TYPE), 401, "invalid_credentials");
    }

    @Test
    void answerMatchesTheContractOfTheInterface() throws Exception {
        String cookie = login("newcomer");
        HttpResponse<String> response = ask(cookie, questionBody(TestSupport.Q_BRIEF));
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        JsonNode body = json(response);
        assertThat(body.path("status").stringValue()).isEqualTo("answered");
        assertThat(body.path("answer").stringValue()).contains("Шаблон брифа");
        assertThat(body.path("sources").size()).isEqualTo(1);
        JsonNode source = body.path("sources").get(0);
        assertThat(source.path("document_id").stringValue()).isEqualTo("brief");
        assertThat(source.path("title").stringValue()).isEqualTo("Регламент «Маркетинг. Работа с брифами»");
        assertThat(source.path("excerpt").stringValue()).isNotBlank();
        // The link is absolute, so it opens from an interface served on another origin.
        String link = source.path("url").stringValue();
        assertThat(link).startsWith(url("/documents/brief#sec-"));

        HttpResponse<String> page = send("GET", link.substring(0, link.indexOf('#')), null, Map.of("Cookie", cookie));
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.headers().firstValue("Content-Type").orElse("")).startsWith("text/html");
        assertThat(page.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(page.body()).contains("Работа с брифами").contains("id=\"" + link.substring(link.indexOf('#') + 1) + "\"");
    }

    @Test
    void closedTopicAndAbsentTopicGiveTheSameRefusal() throws Exception {
        String newcomer = login("newcomer");
        HttpResponse<String> closed = ask(newcomer, questionBody(TestSupport.Q_DISCOUNT));
        HttpResponse<String> absent = ask(newcomer, questionBody(TestSupport.Q_ABSENT));
        assertThat(closed.statusCode()).isEqualTo(200);
        assertThat(closed.body()).isEqualTo(REFUSAL_JSON).isEqualTo(absent.body());

        JsonNode manager = json(ask(login("manager"), questionBody(TestSupport.Q_DISCOUNT)));
        assertThat(manager.path("status").stringValue()).isEqualTo("answered");
        assertThat(manager.path("sources").get(0).path("document_id").stringValue()).isEqualTo("discount");
    }

    @Test
    void roleSentByTheClientGrantsNothing() throws Exception {
        String cookie = login("newcomer", Map.of("X-Role", "manager"));
        Map<String, String> headers = Map.of("Content-Type", "application/json", "Cookie", cookie,
                "X-Role", "manager", "X-User", "manager");
        HttpResponse<String> response = send("POST", url("/api/ask?role=manager&login=manager"),
                "{\"question\":\"" + TestSupport.Q_DISCOUNT + "\",\"role\":\"manager\",\"login\":\"manager\"}", headers);
        assertThat(response.body()).isEqualTo(REFUSAL_JSON);
        assertThat(json(send("GET", url("/api/me?role=manager"), null, headers)).path("user").path("role").stringValue())
                .isEqualTo("newcomer");
        assertError(send("GET", url("/api/documents/discount?role=manager"), null, headers), 404, "not_found");
    }

    @Test
    void closedDocumentLooksExactlyLikeAMissingOne() throws Exception {
        Map<String, String> newcomer = Map.of("Cookie", login("newcomer"));
        Map<String, String> manager = Map.of("Cookie", login("manager"));
        for (String id : TestSupport.closedTo("newcomer")) {
            HttpResponse<String> closedJson = send("GET", url("/api/documents/" + id), null, newcomer);
            HttpResponse<String> missingJson = send("GET", url("/api/documents/no-such-document"), null, newcomer);
            assertError(closedJson, 404, "not_found");
            assertThat(closedJson.body()).isEqualTo(missingJson.body());

            HttpResponse<String> closedPage = send("GET", url("/documents/" + id), null, newcomer);
            HttpResponse<String> missingPage = send("GET", url("/documents/no-such-document"), null, newcomer);
            assertThat(closedPage.statusCode()).isEqualTo(404);
            assertThat(closedPage.body()).isEqualTo(missingPage.body());

            assertThat(send("GET", url("/api/documents/" + id), null, manager).statusCode()).isEqualTo(200);
            assertThat(send("GET", url("/documents/" + id), null, manager).statusCode()).isEqualTo(200);
        }
        JsonNode list = json(send("GET", url("/api/documents"), null, newcomer)).path("documents");
        assertThat(list.size()).isEqualTo(TestSupport.documents().size() - TestSupport.closedTo("newcomer").size());
        for (JsonNode item : list) {
            assertThat(TestSupport.closedTo("newcomer")).doesNotContain(item.path("id").stringValue());
        }
        assertThat(json(send("GET", url("/api/documents"), null, manager)).path("documents").size())
                .isEqualTo(TestSupport.documents().size());
    }

    @Test
    void switchingUserDoesNotLeak() throws Exception {
        String manager = login("manager");
        assertThat(json(ask(manager, questionBody(TestSupport.Q_DISCOUNT))).path("status").stringValue()).isEqualTo("answered");

        // The same browser logs in as the newcomer: the old session is ended, the new one sees less.
        String newcomer = login("newcomer", Map.of("Cookie", manager));
        assertThat(newcomer).isNotEqualTo(manager);
        assertError(ask(manager, questionBody(TestSupport.Q_DISCOUNT)), 401, "unauthenticated");
        assertThat(ask(newcomer, questionBody(TestSupport.Q_DISCOUNT)).body()).isEqualTo(REFUSAL_JSON);
        assertThat(send("GET", url("/documents/discount"), null, Map.of("Cookie", newcomer)).statusCode()).isEqualTo(404);
    }

    @Test
    void logoutEndsTheSession() throws Exception {
        String cookie = login("newcomer");
        HttpResponse<String> logout = send("POST", url("/api/logout"), null, Map.of("Cookie", cookie));
        assertThat(logout.statusCode()).isEqualTo(200);
        assertThat(logout.headers().firstValue("Set-Cookie").orElse("")).contains("Max-Age=0");
        assertError(ask(cookie, questionBody(TestSupport.Q_BRIEF)), 401, "unauthenticated");
    }

    @Test
    void bearerTokenIsAcceptedInsteadOfTheCookie() throws Exception {
        String token = login("newcomer").substring("session=".length());
        HttpResponse<String> response = send("POST", url("/api/ask"), questionBody(TestSupport.Q_BRIEF),
                Map.of("Content-Type", "application/json", "Authorization", "Bearer " + token));
        assertThat(json(response).path("status").stringValue()).isEqualTo("answered");
    }

    @Test
    void corsAllowsOnlyTheConfiguredOriginWithCredentials() throws Exception {
        Map<String, String> preflight = Map.of("Origin", "http://localhost:5173",
                "Access-Control-Request-Method", "POST", "Access-Control-Request-Headers", "content-type");
        HttpResponse<String> allowed = send("OPTIONS", url("/api/ask"), null, preflight);
        assertThat(allowed.statusCode()).isEqualTo(200);
        assertThat(allowed.headers().firstValue("Access-Control-Allow-Origin")).contains("http://localhost:5173");
        assertThat(allowed.headers().firstValue("Access-Control-Allow-Credentials")).contains("true");

        Map<String, String> foreign = new HashMap<>(preflight);
        foreign.put("Origin", "http://evil.example");
        HttpResponse<String> denied = send("OPTIONS", url("/api/ask"), null, foreign);
        assertThat(denied.statusCode()).isEqualTo(403);
        assertThat(denied.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();

        String cookie = login("newcomer");
        HttpResponse<String> actual = send("POST", url("/api/ask"), questionBody(TestSupport.Q_BRIEF),
                Map.of("Content-Type", "application/json", "Cookie", cookie, "Origin", "http://localhost:5173"));
        assertThat(actual.statusCode()).isEqualTo(200);
        assertThat(actual.headers().firstValue("Access-Control-Allow-Origin")).contains("http://localhost:5173");
    }

    @Test
    void loginPageSetsTheCookieAndRedirectsToTheInterface() throws Exception {
        Map<String, String> form = Map.of("Content-Type", "application/x-www-form-urlencoded");
        assertThat(send("GET", url("/"), null, Map.of()).headers().firstValue("Location")).contains("/login");
        assertThat(send("GET", url("/documents/brief"), null, Map.of()).headers().firstValue("Location")).contains("/login");

        HttpResponse<String> page = send("GET", url("/login"), null, Map.of());
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("value=\"newcomer\"").contains("value=\"manager\"").doesNotContain("test-password");

        HttpResponse<String> wrong = send("POST", url("/login"), "login=manager&password=wrong", form);
        assertThat(wrong.statusCode()).isEqualTo(303);
        assertThat(wrong.headers().firstValue("Location")).contains("/login?error");
        assertThat(wrong.headers().firstValue("Set-Cookie")).isEmpty();

        HttpResponse<String> ok = send("POST", url("/login"), "login=manager&password=test-password", form);
        assertThat(ok.statusCode()).isEqualTo(303);
        assertThat(ok.headers().firstValue("Location")).contains("/");
        String cookie = ok.headers().firstValue("Set-Cookie").orElseThrow();
        assertThat(cookie).startsWith("session=").contains("HttpOnly").contains("SameSite=Lax");
        String session = cookie.substring(0, cookie.indexOf(';'));
        assertThat(json(send("GET", url("/api/me"), null, Map.of("Cookie", session))).path("user").path("login").stringValue())
                .isEqualTo("manager");
        HttpResponse<String> home = send("GET", url("/"), null, Map.of("Cookie", session));
        assertThat(home.statusCode()).isEqualTo(200);
        assertThat(home.body()).contains("Олег Руднев").contains("/documents/discount");

        HttpResponse<String> logout = send("POST", url("/logout"), "", Map.of("Cookie", session,
                "Content-Type", "application/x-www-form-urlencoded"));
        assertThat(logout.headers().firstValue("Location")).contains("/login");
        assertError(send("GET", url("/api/me"), null, Map.of("Cookie", session)), 401, "unauthenticated");
    }

    @Test
    void unknownRouteAndWrongMethodHaveTheErrorShape() throws Exception {
        assertError(send("GET", url("/api/no-such-route"), null, Map.of()), 404, "not_found");
        assertError(send("GET", url("/api/ask"), null, Map.of()), 405, "method_not_allowed");
    }
}

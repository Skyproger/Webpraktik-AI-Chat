package ru.webpraktik.assistant;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** JSON API. The contract of POST /api/ask is the one the interface expects (src/api.ts). */
@RestController
public class ApiController {

    public static final int MAX_QUESTION_CHARS = 1500; // maxLength of the input in the interface

    private static final Logger log = LoggerFactory.getLogger(ApiController.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    public record SourceDto(@JsonProperty("document_id") String documentId, String title, String url,
                            String version, String excerpt) {
    }

    public record AskResponse(String status, String answer, List<SourceDto> sources) {
    }

    private final Settings settings;
    private final Store store;
    private final Assistant assistant;
    private final Users users;
    private final SessionStore sessions;
    private final HistoryStore history;

    public ApiController(Settings settings, Store store, Assistant assistant, Users users, SessionStore sessions,
                         HistoryStore history) {
        this.settings = settings;
        this.store = store;
        this.assistant = assistant;
        this.users = users;
        this.sessions = sessions;
        this.history = history;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        boolean ready = store.ready();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", ready ? "ok" : "degraded");
        body.put("index_ready", ready);
        body.put("documents", ready ? store.countDocuments() : 0);
        body.put("answer_mode", assistant.answerMode());
        return body;
    }

    @PostMapping("/api/login")
    public ResponseEntity<Map<String, Object>> login(HttpServletRequest request,
                                                     @RequestBody(required = false) byte[] body) {
        JsonNode json = object(body);
        Users.User user = users.authenticate(string(json, "login"), string(json, "password"))
                .orElseThrow(() -> new ApiException(401, "invalid_credentials", "Неверный логин или пароль."));
        sessions.end(SessionStore.token(request));
        String token = sessions.create(user);
        log.info("login: user={} role={}", user.login(), user.role());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, sessionCookie(token, settings, sessions.ttl().toSeconds()).toString())
                .body(Map.of("user", user, "token", token));
    }

    @PostMapping("/api/logout")
    public ResponseEntity<Map<String, Object>> logout(HttpServletRequest request) {
        sessions.end(SessionStore.token(request));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, sessionCookie("", settings, 0).toString())
                .body(Map.of("status", "ok"));
    }

    @GetMapping("/api/me")
    public Map<String, Object> me(HttpServletRequest request) {
        return Map.of("user", require(request));
    }

    @GetMapping("/api/chats")
    public Map<String, Object> chats(HttpServletRequest request) {
        Users.User user = require(request);
        return Map.of("user", user, "chats", history.list(user.login()));
    }

    @PostMapping(path = "/api/chats/{id}/pin", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Boolean> pin(HttpServletRequest request, @PathVariable String id,
                                    @RequestBody(required = false) byte[] body) {
        Users.User user = require(request);
        JsonNode json = object(body);
        requireSameAccount(user, json);
        JsonNode pinned = json.path("pinned");
        if (!pinned.isBoolean()) {
            throw new ApiException(400, "invalid_request", "Поле 'pinned' должно быть логическим.");
        }
        history.setPinned(user.login(), uuid(id, "id"), pinned.booleanValue());
        return Map.of("pinned", pinned.booleanValue());
    }

    @PostMapping("/api/ask")
    public AskResponse ask(HttpServletRequest request, @RequestBody(required = false) byte[] body) {
        Users.User user = require(request); // 401 is decided before the body is looked at
        JsonNode json = object(body);
        String question = string(json, "question");
        if (question == null || question.isBlank()) {
            throw new ApiException(400, "invalid_request", "Вопрос не должен быть пустым.");
        }
        if (question.length() > MAX_QUESTION_CHARS) {
            throw new ApiException(400, "invalid_request",
                    "Вопрос не должен быть длиннее " + MAX_QUESTION_CHARS + " символов.");
        }
        question = question.strip();
        String chatId = string(json, "chat_id");
        String turnId = string(json, "turn_id");
        if (chatId != null || turnId != null) {
            requireSameAccount(user, json);
            chatId = uuid(chatId, "chat_id");
            turnId = uuid(turnId, "turn_id");
            AskResponse saved = history.begin(user.login(), chatId, turnId, question);
            if (saved != null) return saved;
        }
        long started = System.nanoTime();
        Assistant.AskResult result;
        try {
            result = assistant.ask(question, user.role());
        } catch (Answerer.ModelException e) {
            log.warn("model failure: role={} reason={}", user.role(), e.getMessage());
            throw new ApiException(503, "model_unavailable", "Модель не ответила. Повторите запрос.");
        }
        // The question text is not logged.
        log.info("ask: role={} status={} sources={} ms={}", user.role(), result.status(), result.sources().size(),
                (System.nanoTime() - started) / 1_000_000);
        String base = baseUrl(request);
        AskResponse response = new AskResponse(result.status(), result.answer(), result.sources().stream()
                .map(s -> new SourceDto(s.documentId(), s.title(), base + s.url(), s.version(), s.excerpt()))
                .toList());
        if (chatId == null) return response;
        return history.finish(user.login(), chatId, turnId, question, response);
    }

    @GetMapping("/api/documents")
    public Map<String, Object> documents(HttpServletRequest request) {
        Users.User user = require(request);
        String base = baseUrl(request);
        return Map.of("documents", store.listDocuments(user.role()).stream()
                .map(d -> Map.of("id", d.id(), "title", d.title(), "version", d.version(), "url", base + d.url()))
                .toList());
    }

    @GetMapping("/api/documents/{id}")
    public Map<String, Object> document(HttpServletRequest request, @PathVariable String id) {
        Users.User user = require(request);
        Store.StoredDocument document = store.getDocument(id, user.role());
        if (document == null) {
            throw ApiException.notFound(); // the same for a missing and for a closed document
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", document.id());
        body.put("title", document.title());
        body.put("version", document.version());
        body.put("url", baseUrl(request) + document.url());
        body.put("sections", document.sections().stream()
                .map(s -> Map.of("anchor", s.anchor(), "heading", s.heading(), "text", s.text())).toList());
        return body;
    }

    private static void requireSameAccount(Users.User user, JsonNode json) {
        if (!user.login().equals(string(json, "account_login"))) {
            throw new ApiException(401, "session_changed", "Учётная запись изменилась. Войдите снова.");
        }
    }

    private static String uuid(String value, String field) {
        try {
            if (value != null && value.length() == 36 && UUID.fromString(value).toString().equals(value)) {
                return value;
            }
        } catch (IllegalArgumentException e) {
            // Invalid UUID.
        }
        throw new ApiException(400, "invalid_request", "Поле '" + field + "' должно быть UUID.");
    }

    private Users.User require(HttpServletRequest request) {
        return sessions.user(request).orElseThrow(ApiException::unauthenticated);
    }

    private String baseUrl(HttpServletRequest request) {
        return settings.publicBaseUrl.isEmpty()
                ? ServletUriComponentsBuilder.fromContextPath(request).build().toUriString()
                : settings.publicBaseUrl;
    }

    static ResponseCookie sessionCookie(String token, Settings settings, long maxAgeSeconds) {
        return ResponseCookie.from(SessionStore.COOKIE, token).httpOnly(true).sameSite("Lax").path("/")
                .secure(settings.cookieSecure).maxAge(maxAgeSeconds).build();
    }

    private static JsonNode object(byte[] body) {
        if (body == null || body.length == 0) {
            throw new ApiException(400, "invalid_request", "Тело запроса должно быть JSON-объектом.");
        }
        try {
            JsonNode json = JSON.readTree(new String(body, StandardCharsets.UTF_8));
            if (json != null && json.isObject()) {
                return json;
            }
        } catch (JacksonException e) {
            // falls through to the error below
        }
        throw new ApiException(400, "invalid_request", "Тело запроса должно быть JSON-объектом.");
    }

    private static String string(JsonNode json, String field) {
        JsonNode value = json.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isString()) {
            throw new ApiException(400, "invalid_request", "Поле '" + field + "' должно быть строкой.");
        }
        return value.stringValue();
    }
}

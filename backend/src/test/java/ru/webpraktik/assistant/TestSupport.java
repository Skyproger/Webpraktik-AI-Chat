package ru.webpraktik.assistant;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Helpers shared by tests: the real corpus, an index in target/, a plain HTTP client. */
final class TestSupport {

    static final Path CORPUS_DIR = Path.of("corpus");
    static final JsonMapper JSON = JsonMapper.builder().build();
    static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

    static final String Q_BRIEF = "Где взять шаблон брифа и кто его согласует?";
    static final String Q_DISCOUNT = "Как согласовать скидку для клиента?";
    static final String Q_ABSENT = "Какой размер годовой премии?";

    private TestSupport() {
    }

    static List<Corpus.Document> documents() {
        return Corpus.load(CORPUS_DIR);
    }

    static Store store(String name) {
        Store store = new Store(Path.of("target", "test-data", name + ".db"));
        store.rebuild(documents());
        return store;
    }

    static List<String> closedTo(String role) {
        return documents().stream().filter(d -> !d.roles().contains(role)).map(Corpus.Document::id).toList();
    }

    static HttpResponse<String> send(String method, String url, String body, Map<String, String> headers)
            throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url)).method(method,
                body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        headers.forEach(request::header);
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    static JsonNode json(HttpResponse<String> response) {
        return JSON.readTree(response.body());
    }

    static String questionBody(String question) {
        return JSON.writeValueAsString(Map.of("question", question));
    }
}

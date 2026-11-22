package ru.webpraktik.assistant;

import java.net.http.HttpClient;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Question -> answer with sources, or a neutral refusal.
 *
 * Order of steps:
 *   1. The role is taken from the server session (the caller passes it in).
 *   2. Search runs only over documents allowed for the role (filter inside SQL).
 *   3. Only the found passages are passed to the answerer.
 *   4. Sources in the response are built from passages of step 2, never from model text.
 *
 * The refusal is the same for "the topic is not in the corpus" and "the topic is in a document
 * the role may not read".
 */
public final class Assistant {

    /** Same text as the constant in the interface (src/api.ts). */
    public static final String REFUSAL_TEXT = "В доступных материалах нет подтверждённого ответа";
    public static final String STATUS_ANSWERED = "answered";
    public static final String STATUS_INSUFFICIENT = "insufficient_evidence";

    /** url is a server path with a section anchor, for example /documents/brief#sec-1. */
    public record Source(String documentId, String title, String version, String url, String excerpt) {
    }

    public record AskResult(String status, String answer, List<Source> sources) {
        public static final AskResult REFUSAL = new AskResult(STATUS_INSUFFICIENT, REFUSAL_TEXT, List.of());
    }

    private final Store store;
    private final Answerer answerer;
    private final int topK;

    public Assistant(Store store, Answerer answerer, int topK) {
        this.store = store;
        this.answerer = answerer;
        this.topK = topK;
    }

    public static Answerer buildAnswerer(Settings settings) {
        if (settings.llmProvider.equals(Settings.PROVIDER_OPENAI)) {
            HttpClient client = HttpClients.create(settings.llmTimeout, settings.llmCaCert);
            Supplier<String> bearer = settings.gigachatAuthKey.isEmpty()
                    ? () -> settings.llmApiKey
                    : new GigaChatToken(settings.gigachatOauthUrl, settings.gigachatAuthKey, settings.gigachatScope,
                            settings.llmTimeout, client, Clock.systemUTC());
            return new OpenAiCompatibleAnswerer(settings.llmBaseUrl, settings.llmModel, bearer,
                    settings.llmTimeout, settings.llmJsonMode, client);
        }
        return new ExtractiveAnswerer(settings.minCoverage);
    }

    public String answerMode() {
        return answerer.name();
    }

    public AskResult ask(String question, String role) {
        List<String> queryTerms = new ArrayList<>(new LinkedHashSet<>(TextProcessor.terms(question)));
        if (queryTerms.isEmpty()) {
            return AskResult.REFUSAL;
        }
        List<Store.Passage> passages = store.search(queryTerms, role, topK);
        if (passages.isEmpty()) {
            return AskResult.REFUSAL;
        }
        Map<String, Double> weights = store.termWeights(queryTerms, role);
        Answerer.Draft draft = answerer.answer(question, passages, queryTerms, weights);
        if (!draft.answerable() || draft.citations().isEmpty()) {
            return AskResult.REFUSAL;
        }

        // One source per document, in the order of citations.
        Map<String, Store.Passage> first = new LinkedHashMap<>();
        Map<String, LinkedHashSet<String>> quotes = new LinkedHashMap<>();
        for (Answerer.Citation citation : draft.citations()) {
            Store.Passage passage = passages.get(citation.passageIndex());
            first.putIfAbsent(passage.documentId(), passage);
            quotes.computeIfAbsent(passage.documentId(), key -> new LinkedHashSet<>()).add(citation.quote());
        }
        List<Source> sources = new ArrayList<>();
        first.forEach((documentId, passage) -> sources.add(new Source(documentId, passage.title(), passage.version(),
                passage.sourceUrl(), String.join(" … ", quotes.get(documentId)))));
        return new AskResult(STATUS_ANSWERED, draft.answer(), sources);
    }
}

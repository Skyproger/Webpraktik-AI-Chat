package ru.webpraktik.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The role restriction is applied before retrieval: closed text never leaves the store. */
class AccessTest {

    private static Store store;
    private static Assistant assistant;
    private static List<String> closed;

    @BeforeAll
    static void setUp() {
        store = TestSupport.store("access");
        assistant = new Assistant(store, new ExtractiveAnswerer(0.7), 6);
        closed = TestSupport.closedTo("newcomer");
    }

    @Test
    void searchNeverReturnsClosedSections() throws Exception {
        for (Cli.Case c : Cli.loadProtocol(java.nio.file.Path.of("eval/protocol.yaml"))) {
            List<String> terms = TextProcessor.terms(c.question());
            assertThat(store.search(terms, "newcomer", 50)).extracting(Store.Passage::documentId)
                    .doesNotContainAnyElementsOf(closed);
        }
    }

    @Test
    void sameQueryFindsTheClosedDocumentForManager() {
        List<String> terms = TextProcessor.terms(TestSupport.Q_DISCOUNT);
        assertThat(store.search(terms, "manager", 6)).extracting(Store.Passage::documentId).contains("discount");
        assertThat(store.search(terms, "newcomer", 6)).extracting(Store.Passage::documentId).doesNotContain("discount");
    }

    @Test
    void termStatisticsIgnoreClosedDocuments() {
        // "скидк" occurs only in documents closed to the newcomer, so for this role it weighs as an unknown term.
        Map<String, Double> newcomer = store.termWeights(List.of(TextProcessor.stem("скидку"), "zzzz"), "newcomer");
        assertThat(newcomer.get(TextProcessor.stem("скидку"))).isEqualTo(newcomer.get("zzzz"));
        Map<String, Double> manager = store.termWeights(List.of(TextProcessor.stem("скидку"), "zzzz"), "manager");
        assertThat(manager.get(TextProcessor.stem("скидку"))).isLessThan(manager.get("zzzz"));
    }

    @Test
    void closedDocumentIsNotReadable() {
        for (String id : closed) {
            assertThat(store.getDocument(id, "newcomer")).isNull();
            assertThat(store.getDocument(id, "manager")).isNotNull();
        }
        assertThat(store.getDocument("no-such-document", "manager")).isNull();
        assertThat(store.listDocuments("newcomer")).extracting(Store.DocumentInfo::id).doesNotContainAnyElementsOf(closed);
        assertThat(store.listDocuments("manager")).hasSize(store.countDocuments());
    }

    @Test
    void unknownRoleSeesNothing() {
        assertThat(store.listDocuments("admin")).isEmpty();
        assertThat(store.search(TextProcessor.terms(TestSupport.Q_BRIEF), "admin", 6)).isEmpty();
        assertThat(store.getDocument("brief", "admin")).isNull();
        assertThat(assistant.ask(TestSupport.Q_BRIEF, "admin")).isEqualTo(Assistant.AskResult.REFUSAL);
    }

    @Test
    void endToEndScenario() {
        Assistant.AskResult brief = assistant.ask(TestSupport.Q_BRIEF, "newcomer");
        assertThat(brief.status()).isEqualTo(Assistant.STATUS_ANSWERED);
        assertThat(brief.answer()).contains("Шаблон брифа").contains("руководитель направления");
        assertThat(brief.sources()).hasSize(1);
        assertThat(brief.sources().get(0).documentId()).isEqualTo("brief");
        assertThat(brief.sources().get(0).url()).startsWith("/documents/brief#sec-");
        assertThat(brief.sources().get(0).excerpt()).isNotBlank();

        Assistant.AskResult manager = assistant.ask(TestSupport.Q_DISCOUNT, "manager");
        assertThat(manager.status()).isEqualTo(Assistant.STATUS_ANSWERED);
        assertThat(manager.sources().get(0).documentId()).isEqualTo("discount");

        // Closed topic and absent topic give the same object: nothing tells them apart.
        assertThat(assistant.ask(TestSupport.Q_DISCOUNT, "newcomer")).isEqualTo(Assistant.AskResult.REFUSAL);
        assertThat(assistant.ask(TestSupport.Q_ABSENT, "newcomer")).isEqualTo(Assistant.AskResult.REFUSAL);
        assertThat(assistant.ask(TestSupport.Q_ABSENT, "manager")).isEqualTo(Assistant.AskResult.REFUSAL);
    }

    @Test
    void everyExcerptIsAVerbatimQuoteOfAnAccessibleDocument() throws Exception {
        for (Cli.Case c : Cli.loadProtocol(java.nio.file.Path.of("eval/protocol.yaml"))) {
            for (Assistant.Source source : assistant.ask(c.question(), c.role()).sources()) {
                Store.StoredDocument document = store.getDocument(source.documentId(), c.role());
                assertThat(document).isNotNull();
                String text = String.join("\n", document.sections().stream().map(Corpus.Section::text).toList());
                for (String quote : source.excerpt().split(" … ")) {
                    assertThat(text).contains(quote);
                }
            }
        }
    }

    @Test
    void protocolHasNoDisclosuresAndNoWrongRefusalExpectations() throws Exception {
        Cli.Report report = Cli.runProtocol(assistant, TestSupport.documents(),
                Cli.loadProtocol(java.nio.file.Path.of("eval/protocol.yaml")));
        assertThat(report.rows()).hasSizeGreaterThanOrEqualTo(15);
        assertThat(report.disclosures()).isZero();
        assertThat(report.refusalsOk()).isEqualTo(report.refusalsAll());
        // Questions offered by the interface must work; paraphrases (ids 21-27) are a known limit of the lexical mode.
        assertThat(report.rows()).filteredOn(row -> List.of("1", "2", "3", "29", "31").contains(row.testCase().id()))
                .hasSize(5).allMatch(Cli.CaseResult::match);
    }
}

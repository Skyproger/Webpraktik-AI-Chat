package ru.webpraktik.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CorpusTest {

    @Test
    void demoCorpusHasCommonAndClosedDocuments() {
        List<Corpus.Document> documents = TestSupport.documents();
        assertThat(documents).hasSizeBetween(10, 15);
        assertThat(documents).extracting(Corpus.Document::id).doesNotHaveDuplicates();
        assertThat(documents).allSatisfy(d -> {
            assertThat(d.title()).isNotBlank();
            assertThat(d.version()).isNotBlank();
            assertThat(d.url()).isEqualTo("/documents/" + d.id());
            assertThat(d.sections()).isNotEmpty();
            assertThat(d.roles()).contains("manager");
        });
        assertThat(TestSupport.closedTo("newcomer")).contains("discount").hasSizeGreaterThanOrEqualTo(1);
        assertThat(TestSupport.closedTo("manager")).isEmpty();
    }

    @Test
    void everyAccountRoleIsUsedByTheCorpus() {
        Users users = Users.load(TestSupport.CORPUS_DIR.resolve("users.yaml"), "x");
        List<String> roles = TestSupport.documents().stream().flatMap(d -> d.roles().stream()).distinct().toList();
        assertThat(users.all()).extracting(Users.User::role).containsExactlyInAnyOrder("newcomer", "manager")
                .allSatisfy(role -> assertThat(roles).contains(role));
    }

    @Test
    void sectionsFollowHeadings(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("a.md");
        Files.writeString(file, "---\nid: a\ntitle: Док\nversion: 1.0\nroles: [newcomer]\n---\n# Док\nВступление.\n\n## Раздел\nТекст.\n");
        Corpus.Document document = Corpus.parse(file);
        assertThat(document.version()).isEqualTo("1.0");
        assertThat(document.sections()).extracting(Corpus.Section::heading).containsExactly("", "Раздел");
        assertThat(document.sections()).extracting(Corpus.Section::anchor).containsExactly("sec-1", "sec-2");
    }

    @Test
    void invalidDocumentsAreRejected(@TempDir Path dir) throws Exception {
        Path noFrontMatter = Files.writeString(dir.resolve("a.md"), "Текст без метаданных");
        Path noRoles = Files.writeString(dir.resolve("b.md"), "---\nid: b\ntitle: Б\nversion: 1\n---\nТекст");
        Path badId = Files.writeString(dir.resolve("c.md"), "---\nid: \"Плохой id\"\ntitle: В\nversion: 1\nroles: [manager]\n---\nТекст");
        for (Path path : List.of(noFrontMatter, noRoles, badId)) {
            assertThatThrownBy(() -> Corpus.parse(path)).isInstanceOf(Corpus.CorpusException.class);
        }
        Files.writeString(dir.resolve("b.md"), "---\nid: same\ntitle: Б\nversion: 1\nroles: [manager]\n---\nТекст");
        Files.writeString(dir.resolve("c.md"), "---\nid: same\ntitle: В\nversion: 1\nroles: [manager]\n---\nТекст");
        Files.delete(noFrontMatter);
        assertThatThrownBy(() -> Corpus.load(dir)).isInstanceOf(Corpus.CorpusException.class)
                .hasMessageContaining("already used");
    }
}

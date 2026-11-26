package ru.webpraktik.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HistoryStoreTest {
    @TempDir
    Path directory;

    @Test
    void reopensHistoryAndReusesTheSameTurnOnRetry() {
        Path path = directory.resolve("history.db");
        var first = new HistoryStore(path);
        assertThat(first.begin("manager", "older", "turn", "Вопрос")).isNull();
        first.setPinned("manager", "older", true);
        first.begin("manager", "newer", "turn", "Другой вопрос");
        first.begin("newcomer", "older", "turn", "Чужой чат с таким же идентификатором");

        var reopened = new HistoryStore(path);
        assertThat(reopened.list("manager")).extracting(HistoryStore.Conversation::id)
                .containsExactly("newer", "older");
        var older = reopened.list("manager").get(1);
        assertThat(older.pinned()).isTrue();
        assertThat(older.turns()).extracting(HistoryStore.Turn::state).containsExactly("error");

        assertThat(reopened.begin("manager", "older", "turn", "Вопрос")).isNull();
        var answer = new ApiController.AskResponse("answered", "Ответ", List.of());
        assertThat(reopened.finish("manager", "older", "turn", "Вопрос", answer)).isEqualTo(answer);

        var afterRetry = new HistoryStore(path);
        assertThat(afterRetry.begin("manager", "older", "turn", "Вопрос")).isEqualTo(answer);
        assertThat(afterRetry.list("manager").get(1).turns()).containsExactly(
                new HistoryStore.Turn("turn", "Вопрос", "complete", answer));
        assertThat(afterRetry.list("newcomer").getFirst().pinned()).isFalse();
        assertThat(afterRetry.list("newcomer").getFirst().turns().getFirst().response()).isNull();
    }
}

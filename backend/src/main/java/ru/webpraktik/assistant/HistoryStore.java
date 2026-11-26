package ru.webpraktik.assistant;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.sqlite.SQLiteConfig;
import tools.jackson.databind.json.JsonMapper;

/** User history lives outside the document index, which is rebuilt on startup. */
public final class HistoryStore {

    public record Turn(String id, String question, String state, ApiController.AskResponse response) {}
    public record Conversation(String id, boolean pinned, List<Turn> turns) {}

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final String url;
    private final SQLiteConfig config = new SQLiteConfig();

    public HistoryStore(Path path) {
        url = "jdbc:sqlite:" + path.toAbsolutePath();
        config.enforceForeignKeys(true);
        config.setBusyTimeout(5000);
        try {
            Files.createDirectories(path.toAbsolutePath().getParent());
            try (var db = connect(); var sql = db.createStatement()) {
                sql.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS chats (
                            owner TEXT NOT NULL, id TEXT NOT NULL, pinned INTEGER NOT NULL DEFAULT 0,
                            PRIMARY KEY (owner, id)
                        )
                        """);
                sql.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS chat_turns (
                            owner TEXT NOT NULL, chat_id TEXT NOT NULL, id TEXT NOT NULL,
                            question TEXT NOT NULL, response TEXT,
                            PRIMARY KEY (owner, chat_id, id),
                            FOREIGN KEY (owner, chat_id) REFERENCES chats(owner, id)
                        )
                        """);
            }
        } catch (IOException | SQLException e) {
            throw new IllegalStateException("Cannot initialize chat history", e);
        }
    }

    private Connection connect() throws SQLException {
        return config.createConnection(url);
    }

    public List<Conversation> list(String owner) {
        Map<String, Conversation> result = new LinkedHashMap<>();
        try (var db = connect(); var query = db.prepareStatement("""
                SELECT c.id, c.pinned, t.id AS turn_id, t.question, t.response
                FROM chats c JOIN chat_turns t ON c.owner = t.owner AND c.id = t.chat_id
                WHERE c.owner = ? ORDER BY c.rowid DESC, t.rowid
                """)) {
            query.setString(1, owner);
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    String id = rows.getString("id");
                    if (!result.containsKey(id)) {
                        result.put(id, new Conversation(id, rows.getBoolean("pinned"), new ArrayList<>()));
                    }
                    String response = rows.getString("response");
                    result.get(id).turns().add(new Turn(rows.getString("turn_id"), rows.getString("question"),
                            response == null ? "error" : "complete", decode(response)));
                }
            }
            return List.copyOf(result.values());
        } catch (SQLException e) {
            throw unavailable(e);
        }
    }

    public ApiController.AskResponse begin(String owner, String chatId, String turnId, String question) {
        try (var db = connect()) {
            db.setAutoCommit(false);
            try (var chat = db.prepareStatement("INSERT INTO chats(owner, id) VALUES (?, ?) ON CONFLICT DO NOTHING");
                 var turn = db.prepareStatement("""
                         INSERT INTO chat_turns(owner, chat_id, id, question) VALUES (?, ?, ?, ?)
                         ON CONFLICT DO NOTHING
                         """)) {
                chat.setString(1, owner);
                chat.setString(2, chatId);
                chat.executeUpdate();
                turn.setString(1, owner);
                turn.setString(2, chatId);
                turn.setString(3, turnId);
                turn.setString(4, question);
                turn.executeUpdate();
            }
            ApiController.AskResponse existing = findResponse(db, owner, chatId, turnId, question);
            db.commit();
            return existing;
        } catch (SQLException e) {
            throw unavailable(e);
        }
    }

    public ApiController.AskResponse finish(String owner, String chatId, String turnId, String question,
                                            ApiController.AskResponse response) {
        try (var db = connect(); var update = db.prepareStatement("""
                UPDATE chat_turns SET response = ? WHERE owner = ? AND chat_id = ? AND id = ? AND response IS NULL
                """)) {
            update.setString(1, JSON.writeValueAsString(response));
            update.setString(2, owner);
            update.setString(3, chatId);
            update.setString(4, turnId);
            return update.executeUpdate() == 1 ? response : findResponse(db, owner, chatId, turnId, question);
        } catch (SQLException e) {
            throw unavailable(e);
        }
    }

    public void setPinned(String owner, String chatId, boolean pinned) {
        try (var db = connect(); var update = db.prepareStatement("UPDATE chats SET pinned = ? WHERE owner = ? AND id = ?")) {
            update.setBoolean(1, pinned);
            update.setString(2, owner);
            update.setString(3, chatId);
            if (update.executeUpdate() == 0) throw ApiException.notFound();
        } catch (SQLException e) {
            throw unavailable(e);
        }
    }

    private static ApiController.AskResponse findResponse(Connection db, String owner, String chatId, String turnId,
                                                           String question) throws SQLException {
        try (var query = db.prepareStatement("""
                SELECT question, response FROM chat_turns WHERE owner = ? AND chat_id = ? AND id = ?
                """)) {
            query.setString(1, owner);
            query.setString(2, chatId);
            query.setString(3, turnId);
            try (var row = query.executeQuery()) {
                if (!row.next()) throw ApiException.notFound();
                if (!question.equals(row.getString("question"))) {
                    throw new ApiException(409, "turn_conflict", "Этот идентификатор уже использован для другого вопроса.");
                }
                return decode(row.getString("response"));
            }
        }
    }

    private static ApiController.AskResponse decode(String response) {
        return response == null ? null : JSON.readValue(response, ApiController.AskResponse.class);
    }

    private static IllegalStateException unavailable(SQLException cause) {
        return new IllegalStateException("Cannot access chat history", cause);
    }
}

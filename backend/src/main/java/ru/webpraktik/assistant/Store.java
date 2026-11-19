package ru.webpraktik.assistant;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.sqlite.SQLiteConfig;

/**
 * SQLite index: documents, their allowed roles, sections and an FTS5 index.
 *
 * Every read takes the caller's role and applies it inside the SQL query, so a section of a
 * document that the role may not read is never returned to Java code.
 */
public final class Store {

    private static final List<String> SCHEMA = List.of(
            "CREATE TABLE documents (id TEXT PRIMARY KEY, title TEXT NOT NULL, version TEXT NOT NULL, url TEXT NOT NULL)",
            "CREATE TABLE document_roles (document_id TEXT NOT NULL REFERENCES documents(id), role TEXT NOT NULL,"
                    + " PRIMARY KEY (document_id, role))",
            "CREATE INDEX document_roles_by_role ON document_roles(role, document_id)",
            "CREATE TABLE sections (id INTEGER PRIMARY KEY, document_id TEXT NOT NULL REFERENCES documents(id),"
                    + " ord INTEGER NOT NULL, heading TEXT NOT NULL, text TEXT NOT NULL, terms TEXT NOT NULL)",
            "CREATE VIRTUAL TABLE sections_fts USING fts5(terms, content='', tokenize='unicode61 remove_diacritics 0')");

    /** The only access rule. It is part of every read below. */
    private static final String ALLOWED = "SELECT document_id FROM document_roles WHERE role = ?";

    public record Passage(long sectionId, String documentId, String title, String version, String url, int ord,
                          String heading, String text) {
        public String sourceUrl() {
            return url + "#sec-" + ord;
        }
    }

    public record StoredDocument(String id, String title, String version, String url, List<Corpus.Section> sections) {
    }

    public record DocumentInfo(String id, String title, String version, String url) {
    }

    public static final class IndexUnavailableException extends RuntimeException {
        public IndexUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private final Path dbPath;

    public Store(Path dbPath) {
        this.dbPath = dbPath.toAbsolutePath();
    }

    /** Rebuild the index from scratch and replace the old file atomically. */
    public void rebuild(List<Corpus.Document> documents) {
        Path tmp = dbPath.resolveSibling(dbPath.getFileName() + ".tmp");
        try {
            Files.createDirectories(dbPath.getParent());
            Files.deleteIfExists(tmp);
            try (Connection db = DriverManager.getConnection("jdbc:sqlite:" + tmp)) {
                db.setAutoCommit(false);
                try (Statement statement = db.createStatement()) {
                    for (String sql : SCHEMA) {
                        statement.execute(sql);
                    }
                }
                try (PreparedStatement document = db.prepareStatement(
                             "INSERT INTO documents (id, title, version, url) VALUES (?, ?, ?, ?)");
                     PreparedStatement role = db.prepareStatement(
                             "INSERT INTO document_roles (document_id, role) VALUES (?, ?)");
                     PreparedStatement section = db.prepareStatement(
                             "INSERT INTO sections (id, document_id, ord, heading, text, terms) VALUES (?, ?, ?, ?, ?, ?)");
                     PreparedStatement fts = db.prepareStatement(
                             "INSERT INTO sections_fts (rowid, terms) VALUES (?, ?)")) {
                    long sectionId = 0;
                    for (Corpus.Document d : documents) {
                        bind(document, d.id(), d.title(), d.version(), d.url()).executeUpdate();
                        for (String name : d.roles()) {
                            bind(role, d.id(), name).executeUpdate();
                        }
                        for (Corpus.Section s : d.sections()) {
                            String terms = String.join(" ",
                                    TextProcessor.terms(d.title() + "\n" + s.heading() + "\n" + s.text()));
                            bind(section, ++sectionId, d.id(), s.ord(), s.heading(), s.text(), terms).executeUpdate();
                            bind(fts, sectionId, terms).executeUpdate();
                        }
                    }
                }
                db.commit();
            }
            Files.move(tmp, dbPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (SQLException | IOException e) {
            throw new IndexUnavailableException("cannot build the index at " + dbPath + ": " + e.getMessage(), e);
        }
    }

    /** Best sections for the terms among documents the role may read. */
    public List<Passage> search(List<String> queryTerms, String role, int limit) {
        if (queryTerms.isEmpty()) {
            return List.of();
        }
        String match = queryTerms.stream().map(term -> '"' + term + '"').collect(Collectors.joining(" OR "));
        String sql = """
                SELECT s.id, s.document_id, s.ord, s.heading, s.text, d.title, d.version, d.url
                FROM sections_fts
                JOIN sections s ON s.id = sections_fts.rowid
                JOIN documents d ON d.id = s.document_id
                WHERE sections_fts MATCH ?
                  AND s.document_id IN (%s)
                ORDER BY bm25(sections_fts), s.id
                LIMIT ?
                """.formatted(ALLOWED);
        return read(sql, List.of(match, role, limit), rows -> {
            List<Passage> passages = new ArrayList<>();
            while (rows.next()) {
                passages.add(new Passage(rows.getLong("id"), rows.getString("document_id"), rows.getString("title"),
                        rows.getString("version"), rows.getString("url"), rows.getInt("ord"),
                        rows.getString("heading"), rows.getString("text")));
            }
            return passages;
        });
    }

    /** IDF of each term, counted only over sections the role may read. */
    public Map<String, Double> termWeights(List<String> queryTerms, String role) {
        long total = read("SELECT count(*) FROM sections WHERE document_id IN (%s)".formatted(ALLOWED),
                List.of(role), rows -> rows.next() ? rows.getLong(1) : 0L);
        String sql = """
                SELECT count(*)
                FROM sections_fts
                JOIN sections s ON s.id = sections_fts.rowid
                WHERE sections_fts MATCH ?
                  AND s.document_id IN (%s)
                """.formatted(ALLOWED);
        Map<String, Double> weights = new LinkedHashMap<>();
        for (String term : new LinkedHashSet<>(queryTerms)) {
            long found = read(sql, List.of('"' + term + '"', role), rows -> rows.next() ? rows.getLong(1) : 0L);
            weights.put(term, Math.log(1 + (total - found + 0.5) / (found + 0.5)));
        }
        return weights;
    }

    /** The document, or null when it does not exist or the role may not read it. */
    public StoredDocument getDocument(String documentId, String role) {
        DocumentInfo info = read(
                "SELECT id, title, version, url FROM documents WHERE id = ? AND id IN (%s)".formatted(ALLOWED),
                List.of(documentId, role), rows -> rows.next() ? info(rows) : null);
        if (info == null) {
            return null;
        }
        List<Corpus.Section> sections = read(
                "SELECT ord, heading, text FROM sections WHERE document_id = ? AND document_id IN (%s) ORDER BY ord"
                        .formatted(ALLOWED),
                List.of(documentId, role), rows -> {
                    List<Corpus.Section> result = new ArrayList<>();
                    while (rows.next()) {
                        result.add(new Corpus.Section(rows.getInt("ord"), rows.getString("heading"), rows.getString("text")));
                    }
                    return result;
                });
        return new StoredDocument(info.id(), info.title(), info.version(), info.url(), sections);
    }

    public List<DocumentInfo> listDocuments(String role) {
        return read("SELECT id, title, version, url FROM documents WHERE id IN (%s) ORDER BY id".formatted(ALLOWED),
                List.of(role), rows -> {
                    List<DocumentInfo> result = new ArrayList<>();
                    while (rows.next()) {
                        result.add(info(rows));
                    }
                    return result;
                });
    }

    public int countDocuments() {
        return read("SELECT count(*) FROM documents", List.of(), rows -> rows.next() ? rows.getInt(1) : 0);
    }

    public boolean ready() {
        try {
            countDocuments();
            return true;
        } catch (IndexUnavailableException e) {
            return false;
        }
    }

    private static DocumentInfo info(ResultSet rows) throws SQLException {
        return new DocumentInfo(rows.getString("id"), rows.getString("title"), rows.getString("version"),
                rows.getString("url"));
    }

    private interface RowReader<T> {
        T read(ResultSet rows) throws SQLException;
    }

    private <T> T read(String sql, List<Object> parameters, RowReader<T> reader) {
        if (!Files.isRegularFile(dbPath)) {
            throw new IndexUnavailableException("index file " + dbPath + " does not exist", null);
        }
        SQLiteConfig config = new SQLiteConfig();
        config.setReadOnly(true);
        try (Connection db = config.createConnection("jdbc:sqlite:" + dbPath);
             PreparedStatement statement = db.prepareStatement(sql)) {
            bind(statement, parameters.toArray());
            try (ResultSet rows = statement.executeQuery()) {
                return reader.read(rows);
            }
        } catch (SQLException e) {
            throw new IndexUnavailableException("index query failed: " + e.getMessage(), e);
        }
    }

    private static PreparedStatement bind(PreparedStatement statement, Object... values) throws SQLException {
        for (int i = 0; i < values.length; i++) {
            statement.setObject(i + 1, values[i]);
        }
        return statement;
    }
}

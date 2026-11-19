package ru.webpraktik.assistant;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

/**
 * Corpus files: Markdown with YAML front matter (id, title, version, roles).
 * A document is split into sections by headings; a source link points at a section.
 */
public final class Corpus {

    public static final int MAX_SECTION_CHARS = 1500;
    private static final Pattern ID = Pattern.compile("^[a-z0-9][a-z0-9-]{0,63}$");
    private static final Pattern ROLE = Pattern.compile("^[a-z][a-z0-9_-]{0,31}$");
    private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s+(.*?)\\s*#*\\s*$");

    public record Section(int ord, String heading, String text) {
        public String anchor() {
            return "sec-" + ord;
        }
    }

    public record Document(String id, String title, String version, List<String> roles, String url,
                           List<Section> sections) {
    }

    public static final class CorpusException extends RuntimeException {
        public CorpusException(String message) {
            super(message);
        }
    }

    private Corpus() {
    }

    public static List<Document> load(Path directory) {
        List<Path> paths;
        try (Stream<Path> files = Files.list(directory)) {
            paths = files.filter(path -> path.getFileName().toString().endsWith(".md")).sorted().toList();
        } catch (IOException e) {
            throw new CorpusException(directory + ": cannot read the corpus directory: " + e.getMessage());
        }
        if (paths.isEmpty()) {
            throw new CorpusException(directory + ": no .md documents found");
        }
        List<Document> documents = new ArrayList<>();
        Map<String, Path> seen = new HashMap<>();
        for (Path path : paths) {
            Document document = parse(path);
            Path previous = seen.put(document.id(), path);
            if (previous != null) {
                throw new CorpusException(path + ": id '" + document.id() + "' is already used by " + previous);
            }
            documents.add(document);
        }
        return documents;
    }

    public static Document parse(Path path) {
        String raw;
        try {
            raw = Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new CorpusException(path + ": cannot read: " + e.getMessage());
        }
        if (!raw.startsWith("---")) {
            throw new CorpusException(path + ": front matter is missing");
        }
        String[] parts = raw.split("---", 3);
        if (parts.length < 3) {
            throw new CorpusException(path + ": front matter is not closed");
        }
        Object loaded;
        try {
            loaded = new Yaml(new SafeConstructor(new LoaderOptions())).load(parts[1]);
        } catch (YAMLException e) {
            throw new CorpusException(path + ": front matter is not valid YAML: " + e.getMessage());
        }
        if (!(loaded instanceof Map<?, ?> meta)) {
            throw new CorpusException(path + ": front matter must be a mapping");
        }
        if (!(meta.get("id") instanceof String id) || !ID.matcher(id).matches()) {
            throw new CorpusException(path + ": 'id' must match " + ID.pattern());
        }
        if (!(meta.get("title") instanceof String title) || title.isBlank()) {
            throw new CorpusException(path + ": 'title' is required");
        }
        Object version = meta.get("version");
        if (version == null || version.toString().isBlank()) {
            throw new CorpusException(path + ": 'version' is required");
        }
        if (!(meta.get("roles") instanceof List<?> rawRoles) || rawRoles.isEmpty()
                || !rawRoles.stream().allMatch(role -> role instanceof String s && ROLE.matcher(s).matches())) {
            throw new CorpusException(path + ": 'roles' must be a non-empty list of role names");
        }
        List<String> roles = new LinkedHashSet<>(rawRoles.stream().map(Object::toString).toList()).stream().toList();
        List<Section> sections = splitSections(parts[2].strip(), title.strip());
        if (sections.isEmpty()) {
            throw new CorpusException(path + ": document has no text");
        }
        return new Document(id, title.strip(), version.toString().strip(), roles, "/documents/" + id, sections);
    }

    /** Split by Markdown headings; long sections are split further by paragraphs. */
    static List<Section> splitSections(String body, String title) {
        List<String> headings = new ArrayList<>(List.of(""));
        List<StringBuilder> texts = new ArrayList<>(List.of(new StringBuilder()));
        for (String line : body.split("\\R", -1)) {
            Matcher match = HEADING.matcher(line);
            if (match.matches()) {
                String heading = match.group(2).strip();
                headings.add(match.group(1).length() == 1 && heading.equals(title) ? "" : heading);
                texts.add(new StringBuilder());
            } else {
                texts.get(texts.size() - 1).append(line).append('\n');
            }
        }
        List<Section> sections = new ArrayList<>();
        for (int i = 0; i < headings.size(); i++) {
            String text = texts.get(i).toString().strip();
            if (text.isEmpty()) {
                continue;
            }
            for (String piece : splitLong(text)) {
                sections.add(new Section(sections.size() + 1, headings.get(i), piece));
            }
        }
        return sections;
    }

    private static List<String> splitLong(String text) {
        if (text.length() <= MAX_SECTION_CHARS) {
            return List.of(text);
        }
        List<String> pieces = new ArrayList<>();
        String current = "";
        for (String paragraph : text.split("\\R\\s*\\R")) {
            if (!current.isEmpty() && current.length() + paragraph.length() + 2 > MAX_SECTION_CHARS) {
                pieces.add(current);
                current = paragraph;
            } else {
                current = current.isEmpty() ? paragraph : current + "\n\n" + paragraph;
            }
        }
        if (!current.isEmpty()) {
            pieces.add(current);
        }
        return pieces;
    }
}

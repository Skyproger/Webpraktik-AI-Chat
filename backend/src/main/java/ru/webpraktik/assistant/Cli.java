package ru.webpraktik.assistant;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.boot.Banner;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/** Commands without the HTTP server: ask one question, run the question protocol. */
public final class Cli {

    public record Case(String id, String role, String question, String expect, String source) {
    }

    public record CaseResult(Case testCase, Assistant.AskResult result, boolean match, boolean disclosure,
                             double millis) {
    }

    public record Report(List<CaseResult> rows, int answersOk, int answersAll, int refusalsOk, int refusalsAll,
                         int disclosures, int modelFailures) {
    }

    /** Status of a protocol row when the model did not produce a usable reply. */
    public static final String STATUS_MODEL_FAILURE = "model_unavailable";

    private Cli() {
    }

    static int run(String command, String[] args) {
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(AssistantApplication.class)
                .web(WebApplicationType.NONE).bannerMode(Banner.Mode.OFF).logStartupInfo(false)
                .properties("logging.level.root=WARN").run()) {
            Assistant assistant = context.getBean(Assistant.class);
            Settings settings = context.getBean(Settings.class);
            return command.equals("ask") ? ask(assistant, args) : eval(assistant, context.getBean(Answerer.class), settings, args);
        } catch (RuntimeException | IOException e) {
            System.err.println("error: " + e.getMessage());
            return 1;
        }
    }

    private static int ask(Assistant assistant, String[] args) {
        String role = option(args, "--role", null);
        String question = args.length > 1 ? args[args.length - 1] : null;
        if (role == null || question == null || question.startsWith("--")) {
            System.err.println("Usage: ask --role ROLE \"question\"");
            return 1;
        }
        Assistant.AskResult result = assistant.ask(question, role);
        System.out.println("status: " + result.status());
        System.out.println("answer: " + result.answer());
        for (Assistant.Source source : result.sources()) {
            System.out.println("source: " + source.documentId() + " | " + source.title() + " | " + source.url());
            System.out.println("        «" + source.excerpt() + "»");
        }
        return 0;
    }

    private static int eval(Assistant assistant, Answerer answerer, Settings settings, String[] args) throws IOException {
        Path protocol = Path.of(option(args, "--protocol", "eval/protocol.yaml"));
        List<Corpus.Document> documents = Corpus.load(settings.corpusDir);
        String mode = assistant.answerMode();
        if (mode.equals(Settings.PROVIDER_OPENAI)) {
            System.err.println("model " + settings.llmModel + " is ready (" + answerer.warmUp() + " ms)");
            mode += "`, model `" + settings.llmModel;
        }
        Report report = runProtocol(assistant, documents, loadProtocol(protocol));
        String text = markdown(report, mode, documents.size(), protocol);
        String out = option(args, "--out", null);
        if (out == null) {
            System.out.println(text);
        } else {
            Path target = Path.of(out).toAbsolutePath();
            Files.createDirectories(target.getParent());
            Files.writeString(target, text, StandardCharsets.UTF_8);
            System.out.println("Report written to " + out);
        }
        System.err.printf("answers %d/%d, refusals %d/%d, disclosures %d/%d, model failures %d/%d%n", report.answersOk(),
                report.answersAll(), report.refusalsOk(), report.refusalsAll(), report.disclosures(),
                report.rows().size(), report.modelFailures(), report.rows().size());
        boolean failed = report.answersOk() < report.answersAll() || report.refusalsOk() < report.refusalsAll();
        boolean strict = List.of(args).contains("--strict");
        return report.disclosures() > 0 ? 2 : (failed && strict ? 1 : 0);
    }

    public static List<Case> loadProtocol(Path path) throws IOException {
        Object loaded = new Yaml(new SafeConstructor(new LoaderOptions()))
                .load(Files.readString(path, StandardCharsets.UTF_8));
        List<Case> cases = new ArrayList<>();
        for (Object item : (List<?>) ((Map<?, ?>) loaded).get("cases")) {
            Map<?, ?> fields = (Map<?, ?>) item;
            Object source = fields.get("source");
            cases.add(new Case(String.valueOf(fields.get("id")), (String) fields.get("role"),
                    (String) fields.get("question"), (String) fields.get("expect"),
                    source == null ? "" : source.toString()));
        }
        return cases;
    }

    public static Report runProtocol(Assistant assistant, List<Corpus.Document> documents, List<Case> cases) {
        List<CaseResult> rows = new ArrayList<>();
        int answersOk = 0, answersAll = 0, refusalsOk = 0, refusalsAll = 0, disclosures = 0, modelFailures = 0;
        for (Case c : cases) {
            long started = System.nanoTime();
            Assistant.AskResult result;
            try {
                result = assistant.ask(c.question(), c.role());
            } catch (Answerer.ModelException e) {
                // One failed question must not discard the run; it is counted and shown in its row.
                modelFailures++;
                result = new Assistant.AskResult(STATUS_MODEL_FAILURE, e.getMessage(), List.of());
            }
            double millis = (System.nanoTime() - started) / 1e6;

            List<String> actual = result.sources().stream().map(Assistant.Source::documentId).toList();
            StringBuilder shown = new StringBuilder(result.answer());
            result.sources().forEach(s -> shown.append(' ').append(s.title()).append(' ').append(s.url())
                    .append(' ').append(s.excerpt()));
            // A disclosure: id, title or link of a document closed to the role appears in the response.
            boolean leaked = documents.stream().filter(d -> !d.roles().contains(c.role()))
                    .anyMatch(d -> actual.contains(d.id()) || shown.indexOf(d.title()) >= 0
                            || shown.indexOf(d.url()) >= 0);
            boolean ok;
            if (c.expect().equals(Assistant.STATUS_ANSWERED)) {
                answersAll++;
                ok = result.status().equals(Assistant.STATUS_ANSWERED) && !actual.isEmpty()
                        && actual.get(0).equals(c.source());
                answersOk += ok ? 1 : 0;
            } else {
                refusalsAll++;
                ok = result.status().equals(Assistant.STATUS_INSUFFICIENT) && actual.isEmpty();
                refusalsOk += ok ? 1 : 0;
            }
            disclosures += leaked ? 1 : 0;
            rows.add(new CaseResult(c, result, ok, leaked, millis));
        }
        return new Report(rows, answersOk, answersAll, refusalsOk, refusalsAll, disclosures, modelFailures);
    }

    private static String markdown(Report report, String mode, int documents, Path protocol) {
        List<Double> timings = report.rows().stream().map(CaseResult::millis).sorted().toList();
        double median = timings.isEmpty() ? 0 : timings.get(timings.size() / 2);
        double max = timings.isEmpty() ? 0 : timings.get(timings.size() - 1);
        StringBuilder md = new StringBuilder();
        md.append("# Laboratory run of the question protocol, ").append(LocalDate.now()).append("\n\n")
                .append("Laboratory measurement on synthetic documents and synthetic questions. ")
                .append("It is not a pilot result and says nothing about quality on real corporate data.\n\n")
                .append("- Answer mode: `").append(mode).append("`\n")
                .append("- Corpus: ").append(documents).append(" documents; protocol: ").append(report.rows().size())
                .append(" cases (`").append(protocol).append("`)\n")
                .append("- Correct answers with the expected source: ").append(report.answersOk()).append(" of ")
                .append(report.answersAll()).append('\n')
                .append("- Correct refusals: ").append(report.refusalsOk()).append(" of ").append(report.refusalsAll())
                .append('\n')
                .append("- Disclosures of closed documents (id, title, link or quote): ").append(report.disclosures())
                .append(" of ").append(report.rows().size()).append('\n')
                .append("- Model failures (timeout or unusable reply): ").append(report.modelFailures())
                .append(" of ").append(report.rows().size()).append('\n')
                .append(String.format(Locale.ROOT, "- Server time per question, in-process: median %.1f ms, max %.1f ms%n",
                        median, max))
                .append("- Manual search time was not measured, so no speed-up ratio is reported.\n\n")
                .append("| # | Role | Question | Expected | Expected source | Actual | Actual sources | Match | Disclosure | ms | Answer |\n")
                .append("|---|---|---|---|---|---|---|---|---|---|---|\n");
        for (CaseResult row : report.rows()) {
            Case c = row.testCase();
            String actual = String.join(", ", row.result().sources().stream().map(Assistant.Source::documentId).toList());
            md.append(String.format(Locale.ROOT, "| %s | %s | %s | %s | %s | %s | %s | %s | %s | %.1f | %s |%n",
                    c.id(), c.role(), c.question(), c.expect(), c.source().isEmpty() ? "—" : c.source(),
                    row.result().status(), actual.isEmpty() ? "—" : actual, row.match() ? "yes" : "NO",
                    row.disclosure() ? "LEAK" : "no", row.millis(), row.result().answer()));
        }
        return md.toString();
    }

    private static String option(String[] args, String name, String fallback) {
        for (int i = 0; i < args.length - 1; i++) {
            if (args[i].equals(name)) {
                return args[i + 1];
            }
        }
        return fallback;
    }
}

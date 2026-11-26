package ru.webpraktik.assistant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * Entry point. Commands: serve (default) | ask --role ROLE "question" | eval [--protocol FILE] [--out FILE] [--strict].
 */
@SpringBootApplication
public class AssistantApplication {

    public static void main(String[] args) {
        String command = args.length > 0 && !args[0].startsWith("-") ? args[0] : "serve";
        switch (command) {
            case "serve" -> {
                ConfigurableApplicationContext context = SpringApplication.run(AssistantApplication.class, args);
                Settings settings = context.getBean(Settings.class);
                if (settings.demoPasswordGenerated) {
                    System.out.println("DEMO_PASSWORD is not set. Generated password for this run: " + settings.demoPassword);
                }
                if (settings.llmProvider.equals(Settings.PROVIDER_OPENAI)) {
                    Answerer answerer = context.getBean(Answerer.class);
                    Thread warmUp = new Thread(() -> {
                        try {
                            System.out.println("Model " + settings.llmModel + " is ready (" + answerer.warmUp() + " ms).");
                        } catch (Answerer.ModelException e) {
                            System.out.println("Model " + settings.llmModel + " at " + settings.llmBaseUrl
                                    + " is not ready: " + e.getMessage() + ". Questions will get 503 model_unavailable.");
                        }
                    }, "model-warm-up");
                    warmUp.setDaemon(true);
                    warmUp.start();
                }
            }
            case "ask", "eval" -> System.exit(Cli.run(command, args));
            default -> {
                System.err.println("Unknown command '" + command + "'. Use: serve | ask | eval");
                System.exit(1);
            }
        }
    }

    @Bean
    Settings settings(Environment environment) {
        return new Settings(environment::getProperty);
    }

    @Bean
    Store store(Settings settings) {
        Store store = new Store(settings.dbPath);
        store.rebuild(Corpus.load(settings.corpusDir));
        return store;
    }

    @Bean
    HistoryStore historyStore(Settings settings) {
        return new HistoryStore(settings.historyDbPath);
    }

    @Bean
    Users users(Settings settings) {
        return Users.load(settings.corpusDir.resolve("users.yaml"), settings.demoPassword);
    }

    @Bean
    SessionStore sessionStore(Settings settings) {
        return new SessionStore(settings.sessionTtl);
    }

    @Bean
    Answerer answerer(Settings settings) {
        return Assistant.buildAnswerer(settings);
    }

    @Bean
    Assistant assistant(Store store, Answerer answerer, Settings settings) {
        return new Assistant(store, answerer, settings.topK);
    }
}

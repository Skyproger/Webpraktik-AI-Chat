package ru.webpraktik.assistant;

import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.function.Function;

/** Configuration read from environment variables (or backend/.env). */
public final class Settings {

    public static final String PROVIDER_EXTRACTIVE = "extractive";
    public static final String PROVIDER_OPENAI = "openai_compatible";

    public final String demoPassword;
    public final boolean demoPasswordGenerated;
    public final Path corpusDir;
    public final Path dbPath;
    public final Path historyDbPath;
    public final List<String> corsOrigins;
    /** Directory with the built interface (npm run build). Empty: the interface is served elsewhere. */
    public final String frontendDist;
    /** Where the login page sends the user after a successful login. */
    public final String frontendUrl;
    /** Prefix of document links in answers. Empty: derived from the request. */
    public final String publicBaseUrl;
    public final String llmProvider;
    public final String llmBaseUrl;
    public final String llmModel;
    public final String llmApiKey;
    /** PEM file with extra trusted certificate authorities for the model server. Null: JDK defaults only. */
    public final Path llmCaCert;
    /** GigaChat authorization key. Not empty: the Bearer token is obtained from GIGACHAT_OAUTH_URL. */
    public final String gigachatAuthKey;
    public final String gigachatScope;
    public final String gigachatOauthUrl;
    public final Duration llmTimeout;
    public final boolean llmJsonMode;
    public final double minCoverage;
    public final int topK;
    public final Duration sessionTtl;
    public final boolean cookieSecure;

    public Settings(Function<String, String> env) {
        String password = text(env, "DEMO_PASSWORD", "");
        demoPasswordGenerated = password.isEmpty();
        if (demoPasswordGenerated) {
            byte[] random = new byte[9];
            new SecureRandom().nextBytes(random);
            password = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        }
        demoPassword = password;
        corpusDir = Path.of(text(env, "CORPUS_DIR", "corpus"));
        dbPath = Path.of(text(env, "DB_PATH", "data/assistant.db"));
        historyDbPath = Path.of(text(env, "HISTORY_DB_PATH", dbPath + ".history"));
        if (historyDbPath.toAbsolutePath().normalize().equals(dbPath.toAbsolutePath().normalize())) {
            throw new IllegalArgumentException("HISTORY_DB_PATH must differ from DB_PATH");
        }
        corsOrigins = Arrays.stream(text(env, "CORS_ORIGINS", "http://localhost:5173").split(","))
                .map(String::trim).filter(origin -> !origin.isEmpty()).toList();
        frontendDist = text(env, "FRONTEND_DIST", "");
        frontendUrl = text(env, "FRONTEND_URL", "/");
        publicBaseUrl = text(env, "PUBLIC_BASE_URL", "").replaceAll("/+$", "");
        llmProvider = text(env, "LLM_PROVIDER", PROVIDER_EXTRACTIVE);
        if (!llmProvider.equals(PROVIDER_EXTRACTIVE) && !llmProvider.equals(PROVIDER_OPENAI)) {
            throw new IllegalArgumentException("LLM_PROVIDER must be 'extractive' or 'openai_compatible'");
        }
        llmBaseUrl = text(env, "LLM_BASE_URL", "").replaceAll("/+$", "");
        llmModel = text(env, "LLM_MODEL", "");
        llmApiKey = text(env, "LLM_API_KEY", "");
        String caCert = text(env, "LLM_CA_CERT", "");
        llmCaCert = caCert.isEmpty() ? null : Path.of(caCert);
        gigachatAuthKey = text(env, "GIGACHAT_AUTH_KEY", "");
        gigachatScope = text(env, "GIGACHAT_SCOPE", "GIGACHAT_API_PERS");
        gigachatOauthUrl = text(env, "GIGACHAT_OAUTH_URL", GigaChatToken.DEFAULT_OAUTH_URL);
        if (!gigachatAuthKey.isEmpty() && !llmApiKey.isEmpty()) {
            throw new IllegalArgumentException("Set either LLM_API_KEY or GIGACHAT_AUTH_KEY, not both");
        }
        if (llmProvider.equals(PROVIDER_OPENAI) && (llmBaseUrl.isEmpty() || llmModel.isEmpty())) {
            throw new IllegalArgumentException("LLM_PROVIDER=openai_compatible needs LLM_BASE_URL and LLM_MODEL");
        }
        // The interface aborts a request after 15 seconds, so the model must answer sooner.
        llmTimeout = Duration.ofMillis((long) (Double.parseDouble(text(env, "LLM_TIMEOUT_S", "12")) * 1000));
        llmJsonMode = Boolean.parseBoolean(text(env, "LLM_JSON_MODE", "true"));
        minCoverage = Double.parseDouble(text(env, "MIN_COVERAGE", "0.7"));
        topK = Integer.parseInt(text(env, "TOP_K", "6"));
        sessionTtl = Duration.ofSeconds(Long.parseLong(text(env, "SESSION_TTL_S", "28800")));
        cookieSecure = Boolean.parseBoolean(text(env, "COOKIE_SECURE", "false"));
    }

    private static String text(Function<String, String> env, String key, String fallback) {
        String value = env.apply(key);
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}

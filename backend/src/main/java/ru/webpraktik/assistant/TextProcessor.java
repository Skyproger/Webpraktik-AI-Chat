package ru.webpraktik.assistant;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.tartarus.snowball.ext.RussianStemmer;

/**
 * Russian text normalisation shared by indexing and querying. Both sides must use the same
 * functions: a term in the index and a term in the query are compared as plain strings.
 */
public final class TextProcessor {

    private static final Pattern TOKEN = Pattern.compile("[a-zа-я0-9]+");
    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[.!?…])\\s+(?=[«\"(A-ZА-ЯЁ0-9])");
    private static final Pattern LIST_MARKER = Pattern.compile("^\\s*(?:[-*•]|\\d+[.)])\\s+");
    private static final ThreadLocal<RussianStemmer> STEMMER = ThreadLocal.withInitial(RussianStemmer::new);
    private static final Map<String, String> STEMS = new ConcurrentHashMap<>();

    // Function words plus generic question verbs. A generic verb that is absent from the corpus
    // would otherwise count as a missing key term.
    private static final Set<String> STOPWORDS = Set.copyOf(java.util.Arrays.asList("""
            и в во не что он на я с со как а то все она так его но да ты к у же вы за бы по
            только ее мне было вот от меня еще нет о из ему теперь когда даже ну вдруг ли если
            уже или ни быть был него до вас нибудь опять уж вам ведь там потом себя ничего ей
            может они тут где есть надо ней для мы тебя их чем была сам чтоб без будто чего раз
            тоже себе под будет ж тогда кто этот того потому этого какой совсем ним здесь этом
            один почти мой тем чтобы нее сейчас были куда зачем всех никогда можно при наконец
            об другой хоть после над больше тот через эти нас про всего них какая много разве
            эту моя впрочем хорошо свою этой перед иногда лучше чуть том нельзя такой им более
            всегда конечно всю между это эта какие какое каким каких какую каком какого
            который которая которые которое также либо откуда почему сколько чей чья чье чьи
            нужно нужен нужна нужны должен должна должны наш наша наше наши мои свой своя свое
            свои кому кого кем ком чему
            взять брать берут найти искать ищу узнать посмотреть подсказать подскажите скажите
            расскажите хочу хотел могу можем делать сделать нахожусь находится лежит
            часто пожалуйста
            """.trim().split("\\s+")));

    private TextProcessor() {
    }

    public static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replace('ё', 'е');
    }

    public static String stem(String token) {
        return STEMS.computeIfAbsent(token, key -> {
            RussianStemmer stemmer = STEMMER.get();
            stemmer.setCurrent(key);
            stemmer.stem();
            return stemmer.getCurrent();
        });
    }

    /** Search terms of a text: lowercased, without stopwords, stemmed. Order and repeats are kept. */
    public static List<String> terms(String text) {
        List<String> result = new ArrayList<>();
        Matcher matcher = TOKEN.matcher(normalize(text));
        while (matcher.find()) {
            String token = matcher.group();
            if (STOPWORDS.contains(token)) {
                continue;
            }
            if (token.length() < 2 && !Character.isDigit(token.charAt(0))) {
                continue;
            }
            result.add(stem(token));
        }
        return result;
    }

    /** Split a Markdown fragment into sentences. A list item is one sentence. */
    public static List<String> sentences(String text) {
        List<String> result = new ArrayList<>();
        for (String raw : text.split("\\R")) {
            String line = raw.strip();
            if (line.isEmpty()) {
                continue;
            }
            Matcher marker = LIST_MARKER.matcher(line);
            if (marker.find()) {
                result.add(line.substring(marker.end()));
                continue;
            }
            for (String part : SENTENCE_END.split(line)) {
                if (!part.isBlank()) {
                    result.add(part.strip());
                }
            }
        }
        return result;
    }
}

package ru.webpraktik.assistant;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * No model. Picks up to maxSentences sentences of one document that cover the question terms.
 *
 * The answer is refused when the chosen sentences (with the title and heading of their sections)
 * cover less than minCoverage of the IDF-weighted question terms. A term that does not occur in
 * the documents available to the role has the highest weight, so a question about a missing or
 * closed topic falls below the threshold.
 */
public final class ExtractiveAnswerer implements Answerer {

    private record Candidate(int passageIndex, int sectionOrd, int position, String sentence, Set<String> own,
                             Set<String> covered) {
    }

    private record Choice(List<Candidate> chosen, Set<String> covered) {
    }

    private final double minCoverage;
    private final int maxSentences;

    public ExtractiveAnswerer(double minCoverage) {
        this(minCoverage, 3);
    }

    public ExtractiveAnswerer(double minCoverage, int maxSentences) {
        this.minCoverage = minCoverage;
        this.maxSentences = maxSentences;
    }

    @Override
    public String name() {
        return Settings.PROVIDER_EXTRACTIVE;
    }

    @Override
    public Draft answer(String question, List<Store.Passage> passages, List<String> queryTerms,
                        Map<String, Double> weights) {
        Set<String> wanted = Set.copyOf(queryTerms);
        double total = weight(wanted, weights);
        if (total <= 0) {
            return Draft.NOT_ANSWERABLE;
        }

        Map<String, List<Candidate>> byDocument = new LinkedHashMap<>(); // insertion order = search rank
        for (int index = 0; index < passages.size(); index++) {
            Store.Passage passage = passages.get(index);
            Set<String> context = intersect(wanted, TextProcessor.terms(passage.title() + "\n" + passage.heading()));
            List<String> sentences = TextProcessor.sentences(passage.text());
            for (int position = 0; position < sentences.size(); position++) {
                Set<String> own = intersect(wanted, TextProcessor.terms(sentences.get(position)));
                if (own.isEmpty()) {
                    continue;
                }
                Set<String> covered = new HashSet<>(own);
                covered.addAll(context);
                byDocument.computeIfAbsent(passage.documentId(), key -> new ArrayList<>())
                        .add(new Candidate(index, passage.ord(), position, sentences.get(position), own, covered));
            }
        }

        double bestCoverage = 0;
        List<Candidate> bestChosen = List.of();
        for (List<Candidate> candidates : byDocument.values()) {
            Choice choice = greedy(candidates, weights, total);
            double coverage = weight(choice.covered(), weights) / total;
            if (coverage > bestCoverage + 1e-9) {
                bestCoverage = coverage;
                bestChosen = choice.chosen();
            }
        }
        if (bestChosen.isEmpty() || bestCoverage < minCoverage) {
            return Draft.NOT_ANSWERABLE;
        }

        List<Candidate> ordered = new ArrayList<>(bestChosen);
        ordered.sort(Comparator.comparingInt(Candidate::sectionOrd).thenComparingInt(Candidate::position));
        StringBuilder answer = new StringBuilder();
        List<Citation> citations = new ArrayList<>();
        for (Candidate candidate : ordered) {
            answer.append(answer.isEmpty() ? "" : " ").append(finish(candidate.sentence()));
            citations.add(new Citation(candidate.passageIndex(), candidate.sentence()));
        }
        return new Draft(true, answer.toString(), citations);
    }

    private Choice greedy(List<Candidate> candidates, Map<String, Double> weights, double total) {
        List<Candidate> chosen = new ArrayList<>();
        Set<String> covered = new HashSet<>();
        while (chosen.size() < maxSentences) {
            Candidate best = null;
            double bestGain = 0;
            double bestOwn = 0;
            for (Candidate candidate : candidates) {
                if (chosen.contains(candidate)) {
                    continue;
                }
                Set<String> added = new HashSet<>(candidate.covered());
                added.removeAll(covered);
                double gain = weight(added, weights);
                double own = weight(candidate.own(), weights);
                if (gain > 1e-9 && (gain > bestGain || (gain == bestGain && own > bestOwn))) {
                    best = candidate;
                    bestGain = gain;
                    bestOwn = own;
                }
            }
            // A second or third sentence is added only when it covers a noticeable part of the question.
            if (best == null || (!chosen.isEmpty() && bestGain < 0.15 * total)) {
                break;
            }
            chosen.add(best);
            covered.addAll(best.covered());
        }
        return new Choice(chosen, covered);
    }

    private static double weight(Set<String> terms, Map<String, Double> weights) {
        double sum = 0;
        for (String term : terms) {
            sum += weights.getOrDefault(term, 0.0);
        }
        return sum;
    }

    private static Set<String> intersect(Set<String> wanted, List<String> terms) {
        Set<String> result = new HashSet<>(terms);
        result.retainAll(wanted);
        return result;
    }

    private static String finish(String sentence) {
        String text = sentence.strip().replaceAll("[;,:]+$", "");
        return text.matches(".*[.!?…]$") ? text : text + ".";
    }
}

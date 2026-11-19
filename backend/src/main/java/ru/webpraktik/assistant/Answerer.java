package ru.webpraktik.assistant;

import java.util.List;
import java.util.Map;

/**
 * Answer generation behind one interface. An answerer receives only the passages that were
 * already retrieved for the caller's role. Every citation of its draft points at one of those
 * passages and quotes it verbatim.
 */
public interface Answerer {

    record Citation(int passageIndex, String quote) {
    }

    record Draft(boolean answerable, String answer, List<Citation> citations) {
        public static final Draft NOT_ANSWERABLE = new Draft(false, "", List.of());
    }

    /** The model did not produce a usable response. Not the same as "no answer in the documents". */
    final class ModelException extends RuntimeException {
        public ModelException(String message) {
            super(message);
        }
    }

    String name();

    /**
     * Make the answerer ready for the first question, e.g. let a local model server load the model.
     * Returns the time it took in milliseconds; throws ModelException when the model is not reachable.
     */
    default long warmUp() {
        return 0;
    }

    Draft answer(String question, List<Store.Passage> passages, List<String> queryTerms, Map<String, Double> weights);
}

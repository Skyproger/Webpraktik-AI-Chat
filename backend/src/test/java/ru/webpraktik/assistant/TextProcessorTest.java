package ru.webpraktik.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextProcessorTest {

    @Test
    void termsAreLowercasedStemmedAndWithoutStopwords() {
        assertThat(TextProcessor.terms("Где взять шаблон брифа?"))
                .containsExactlyElementsOf(TextProcessor.terms("шаблоны БРИФОВ"));
        assertThat(TextProcessor.terms("Где взять и кто")).isEmpty();
    }

    @Test
    void yoIsTreatedAsYe() {
        assertThat(TextProcessor.terms("удалённо")).isEqualTo(TextProcessor.terms("удаленно"));
    }

    @Test
    void listItemIsOneSentence() {
        assertThat(TextProcessor.sentences("Первое. Второе предложение!\n- пункт один. ещё текст\n2) пункт два"))
                .containsExactly("Первое.", "Второе предложение!", "пункт один. ещё текст", "пункт два");
    }
}

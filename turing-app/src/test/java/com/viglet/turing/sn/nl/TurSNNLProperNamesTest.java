package com.viglet.turing.sn.nl;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * T1439 — the proper names a request spells, and the words inside them.
 */
class TurSNNLProperNamesTest {

    private static String spelled(String text, TurSNNLProperNames.Run run) {
        return text.substring(run.start(), run.end());
    }

    @Test
    void twoCapitalisedWordsAreAName() {
        String text = "O que é o Centro Cultural?";

        assertThat(TurSNNLProperNames.runs(text)).extracting(run -> spelled(text, run))
                .containsExactly("Centro Cultural");
    }

    @Test
    void aShortConnectorStaysInsideTheName() {
        String text = "horário do Museu de Arte Moderna hoje";

        assertThat(TurSNNLProperNames.runs(text)).extracting(run -> spelled(text, run))
                .containsExactly("Museu de Arte Moderna");
    }

    @Test
    void aSentenceStartingWithACapitalIsNoName() {
        assertThat(TurSNNLProperNames.runs("Palestras sobre democracia")).isEmpty();
        assertThat(TurSNNLProperNames.runs("exposições no centro cultural")).isEmpty();
    }

    @Test
    void aRequestInCapitalsOrTitleCaseCarriesNoSignal() {
        assertThat(TurSNNLProperNames.runs("EXPOSIÇÕES NO CENTRO CULTURAL")).isEmpty();
        assertThat(TurSNNLProperNames.runs("Exposições Do Centro Cultural")).isEmpty();
    }

    @Test
    void aWordInsideALongerNameIsPartOfItButTheWholeNameIsNot() {
        String text = "O que é o Centro Cultural?";

        assertThat(TurSNNLProperNames.insideName(text, "Cultural")).isTrue();
        assertThat(TurSNNLProperNames.insideName(text, "Centro Cultural")).isFalse();
        assertThat(TurSNNLProperNames.insideName(text, "que")).isFalse();
    }

    @Test
    void aWordSaidOnceOutsideTheNameIsTheWord() {
        String text = "eventos de Cultural no Centro Cultural";

        assertThat(TurSNNLProperNames.insideName(text, "Cultural")).isFalse();
    }
}

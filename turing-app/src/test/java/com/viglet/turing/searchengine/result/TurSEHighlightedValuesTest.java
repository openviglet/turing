package com.viglet.turing.searchengine.result;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * T1483 — the engine's highlight replaces a stored value: a field stored once takes the first
 * snippet, a field stored several times only its matched values, in either shape an engine
 * answers.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurSEHighlightedValuesTest {

    private static final List<String> PAGES = List.of("p. 1: a ata", "p. 2: o orçamento", "p. 3: os notificantes");

    @Test
    void noHighlightKeepsTheStoredValue() {
        assertThat(TurSEHighlightedValues.merge("plain", null)).isEqualTo("plain");
        assertThat(TurSEHighlightedValues.merge(PAGES, List.of())).isEqualTo(PAGES);
    }

    @Test
    void aFieldStoredOnceTakesTheFirstSnippet() {
        assertThat(TurSEHighlightedValues.merge("a b", List.of("<em>a</em> b", "other"))).isEqualTo("<em>a</em> b");
        assertThat(TurSEHighlightedValues.merge(List.of("a b"), List.of("<em>a</em> b"))).isEqualTo("<em>a</em> b");
    }

    @Test
    void oneSnippetPerValueReturnsTheMatchedValuesInStoredOrder() {
        Object merged = TurSEHighlightedValues.merge(PAGES,
                List.of("p. 3: os <mark>notificantes</mark>", "p. 1: a <mark>ata</mark>"));

        assertThat(merged).isEqualTo(List.of("p. 1: a <mark>ata</mark>", "p. 3: os <mark>notificantes</mark>"));
    }

    @Test
    void oneSnippetOverTheJoinedValuesIsCutBackPerValue() {
        Object merged = TurSEHighlightedValues.merge(PAGES,
                List.of("p. 1: a ata p. 2: o orçamento p. 3: os <mark>notificantes</mark>"));

        assertThat(merged).isEqualTo(List.of("p. 3: os <mark>notificantes</mark>"));
    }

    @Test
    void aMarkAtTheStartOfAValueStaysWithThatValue() {
        Object merged = TurSEHighlightedValues.merge(List.of("ata lida", "ata aprovada"),
                List.of("<em>ata</em> lida <em>ata</em> aprovada"));

        assertThat(merged).isEqualTo(List.of("<em>ata</em> lida", "<em>ata</em> aprovada"));
    }

    @Test
    void aTruncatedConcatenationKeepsTheMarkedPartOfItsLastValue() {
        Object merged = TurSEHighlightedValues.merge(PAGES, List.of("p. 1: a <mark>ata</mark> p. 2: o orç"));

        assertThat(merged).isEqualTo(List.of("p. 1: a <mark>ata</mark>"));
    }

    @Test
    void matchedValuesAreCapped() {
        List<String> stored = List.of("x 1", "x 2", "x 3", "x 4", "x 5");
        Object merged = TurSEHighlightedValues.merge(stored,
                List.of("<b>x</b> 1 <b>x</b> 2 <b>x</b> 3 <b>x</b> 4 <b>x</b> 5"));

        assertThat(merged).isEqualTo(List.of("<b>x</b> 1", "<b>x</b> 2", "<b>x</b> 3"));
    }

    @Test
    void passagesThatAreNoValueAreReturnedAsAList() {
        Object merged = TurSEHighlightedValues.merge(PAGES, List.of("…os <mark>notificantes</mark>"));

        assertThat(merged).isEqualTo(List.of("…os <mark>notificantes</mark>"));
    }

    @Test
    void aDeclaredMultivaluedFieldHoldingOneValueReturnsAOneValueList() {
        String page = "p. 1: os notificantes";
        String marked = "p. 1: os <mark>notificantes</mark>";

        assertThat(TurSEHighlightedValues.merge(List.of(page), List.of(marked), true)).isEqualTo(List.of(marked));
        assertThat(TurSEHighlightedValues.merge(page, List.of(marked), true)).isEqualTo(List.of(marked));
    }

    @Test
    void aFieldNotDeclaredMultivaluedHoldingOneValueStaysAString() {
        assertThat(TurSEHighlightedValues.merge(List.of("a b"), List.of("<em>a</em> b"), false))
                .isEqualTo("<em>a</em> b");
    }

    @Test
    void aDeclaredMultivaluedFieldWithoutHighlightKeepsItsStoredValue() {
        assertThat(TurSEHighlightedValues.merge(List.of("p. 1: a ata"), List.of(), true))
                .isEqualTo(List.of("p. 1: a ata"));
    }

    @Test
    void storedMarkupIsNotMistakenForAMatch() {
        List<String> stored = List.of("a <i>b</i>", "c d");
        Object merged = TurSEHighlightedValues.merge(stored, List.of("a <i>b</i> <em>c</em> d"));

        assertThat(merged).isEqualTo(List.of("<em>c</em> d"));
    }
}

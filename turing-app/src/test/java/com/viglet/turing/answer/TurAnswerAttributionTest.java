/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.answer;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

import com.viglet.turing.rag.citation.TurChatCitation;

/**
 * T1431 — the pure half of naming the sources of an answer whose text cites none.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurAnswerAttributionTest {

    private static Document chunk(String text, String url) {
        return new Document(text, Map.of("url", url, "source_id", url, "title", "Title of " + url));
    }

    @Test
    void aMarkerIsOneNumberOrAListInBrackets() {
        assertThat(TurAnswerAttribution.hasMarker("The library opens at 8 [2].")).isTrue();
        assertThat(TurAnswerAttribution.hasMarker("Both say so [1, 3].")).isTrue();
        assertThat(TurAnswerAttribution.hasMarker("The library opens at 8.")).isFalse();
        assertThat(TurAnswerAttribution.hasMarker("See [the guide].")).isFalse();
        assertThat(TurAnswerAttribution.hasMarker(null)).isFalse();
    }

    @Test
    void theReplysFirstLineNamesEachPassageOnceInRange() {
        assertThat(TurAnswerAttribution.parseNumbers("2, 5, 2\nbecause...", 5)).containsExactly(2, 5);
        assertThat(TurAnswerAttribution.parseNumbers("[3] and [1]", 3)).containsExactly(3, 1);
        assertThat(TurAnswerAttribution.parseNumbers("0, 4, 9", 4)).containsExactly(4);
        assertThat(TurAnswerAttribution.parseNumbers("NONE", 4)).isEmpty();
        assertThat(TurAnswerAttribution.parseNumbers("none of them, 2", 4)).isEmpty();
        assertThat(TurAnswerAttribution.parseNumbers("  ", 4)).isEmpty();
        assertThat(TurAnswerAttribution.parseNumbers(null, 4)).isEmpty();
        assertThat(TurAnswerAttribution.parseNumbers("1", 0)).isEmpty();
    }

    /** A document's chunks share the number its {@code sources} entry has. */
    @Test
    void thePromptNumbersPassagesAsTheSourcesEventListsThem() {
        List<Document> documents = List.of(
                chunk("The catalogue lists three titles.", "https://example.org/books"),
                chunk("Opening hours are 8 to 18.", "https://example.org/library"),
                chunk("A fourth title comes out in May.", "https://example.org/books"));

        String prompt = TurAnswerAttribution.prompt("Which books?", "Three titles, a fourth in May.", documents);

        assertThat(prompt).contains("[1] The catalogue lists three titles.",
                "[2] Opening hours are 8 to 18.", "[1] A fourth title comes out in May.",
                "ANSWER: Three titles, a fourth in May.", "QUESTION: Which books?");
        assertThat(TurAnswerAttribution.sources(documents))
                .extracting(s -> s.url())
                .containsExactly("https://example.org/books", "https://example.org/library");
    }

    @Test
    void thePromptReadsABoundedWindow() {
        List<Document> many = new java.util.ArrayList<>();
        for (int i = 0; i < TurAnswerAttribution.MAX_PASSAGES + 2; i++) {
            many.add(chunk("passage-" + i + " " + "x".repeat(i == 0 ? 2000 : 1), "https://example.org/" + i));
        }

        String prompt = TurAnswerAttribution.prompt("q", "a", many);

        assertThat(prompt).contains("passage-19").doesNotContain("passage-20");
        assertThat(prompt).doesNotContain("x".repeat(TurAnswerAttribution.PASSAGE_CHARS));
    }

    @Test
    void eachNumberBecomesACitationOfThatSource() {
        var sources = TurAnswerAttribution.sources(List.of(
                chunk("a", "https://example.org/a"), chunk("b", "https://example.org/b")));

        List<TurChatCitation> citations = TurAnswerAttribution.citations(List.of(2, 7), sources);

        assertThat(citations).singleElement().satisfies(c -> {
            assertThat(c.documentIndex()).isEqualTo(1);
            assertThat(c.url()).isEqualTo("https://example.org/b");
            assertThat(c.documentTitle()).isEqualTo("Title of https://example.org/b");
            assertThat(c.locationType()).isEqualTo(TurAnswerAttribution.LOCATION_TYPE);
            assertThat(c.answerStart()).isNull();
        });
    }
}

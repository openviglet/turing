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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import com.viglet.turing.commons.se.TurSEPartition;
import com.viglet.turing.rag.TurGenAiContext;
import com.viglet.turing.rag.TurSNFullContextService;
import com.viglet.turing.sn.spotlight.TurSNSpotlightProcess;

/**
 * T1445 — the site's chat honours its spotlights: the documents a question's
 * spotlights pin lead the grounding documents, inside the turn's filters, when
 * the site opted in.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurSNGenAiSpotlightTest {

    private static final Locale PT = Locale.of("pt", "BR");
    private static final String QUESTION = "Preciso do manual de formatação";

    private TurSNSpotlightProcess spotlightProcess;
    private VectorStore vectorStore;
    private TurSNGenAi genAi;

    @BeforeEach
    void setUp() {
        spotlightProcess = mock(TurSNSpotlightProcess.class);
        vectorStore = mock(VectorStore.class);
        genAi = new TurSNGenAi(null, null, null, null, null, null, null, null, null, null,
                new TurSNFullContextService(), null, null, null, null, spotlightProcess);
    }

    private TurGenAiContext context(boolean chatSpotlights) {
        return TurGenAiContext.builder().enabled(true).vectorStore(vectorStore).siteName("library")
                .chatSpotlights(chatSpotlights).build();
    }

    private static Document chunk(String text, String sourceId) {
        return new Document(text, Map.of(TurSNGenAi.SOURCE_ID, sourceId));
    }

    @Test
    void aSiteThatDidNotOptInAnswersAsBefore() {
        TurSNGenAi.Pinned found = new TurSNGenAi.Pinned(List.of(chunk("Database page.", "db-page")), 0);
        TurSNGenAi.RetrievalCounts counts = new TurSNGenAi.RetrievalCounts();

        assertThat(genAi.withSpotlights(context(false), QUESTION, PT, null, found, counts)).isSameAs(found);
        assertThat(counts.spotlit).isNull();
        verifyNoInteractions(spotlightProcess, vectorStore);
    }

    @Test
    void theSpotlitDocumentLeadsAndItsRetrievedChunksAreNotRepeated() {
        when(spotlightProcess.spotlitDocumentIds("library", PT, QUESTION, null)).thenReturn(List.of("manual"));
        Document manual = chunk("Formatting manual: margins, fonts, citations.", "manual");
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(manual));
        Document dbPage = chunk("The standards database page.", "db-page");
        Document manualAgain = chunk("Manual, chapter 2.", "manual");
        TurSNGenAi.RetrievalCounts counts = new TurSNGenAi.RetrievalCounts();

        TurSNGenAi.Pinned spotlit = genAi.withSpotlights(context(true), QUESTION, PT, null,
                new TurSNGenAi.Pinned(List.of(dbPage, manualAgain), 0), counts);

        assertThat(spotlit.documents()).containsExactly(manual, dbPage);
        assertThat(spotlit.spotlitCount()).isEqualTo(1);
        assertThat(spotlit.information()).startsWith("THE SITE'S OWN PICK FOR THIS QUESTION")
                .contains("OTHER DOCUMENTS:");
        assertThat(counts.spotlit).containsExactly("manual");
        assertThat(counts.toRetrieval().spotlit()).containsExactly("manual");
    }

    @Test
    void theVisitorsOwnPinStaysFirst() {
        when(spotlightProcess.spotlitDocumentIds(any(), any(), any(), any())).thenReturn(List.of("jacket", "manual"));
        Document manual = chunk("Manual.", "manual");
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(manual));
        Document jacket = chunk("Jacket.", "jacket");
        Document other = chunk("Other.", "other");

        TurSNGenAi.Pinned spotlit = genAi.withSpotlights(context(true), QUESTION, PT, null,
                new TurSNGenAi.Pinned(List.of(jacket, other), 1), null);

        assertThat(spotlit.documents()).containsExactly(jacket, manual);
        assertThat(spotlit.pinnedCount()).isEqualTo(1);
        assertThat(spotlit.spotlitCount()).isEqualTo(1);
        assertThat(spotlit.information()).startsWith("THE VISITOR IS ASKING ABOUT THIS DOCUMENT")
                .contains("THE SITE'S OWN PICK FOR THIS QUESTION");
    }

    @Test
    void aSpotlitDocumentOutsideTheQuestionsPeriodNeverJoins() {
        when(spotlightProcess.spotlitDocumentIds(any(), any(), any(), any())).thenReturn(List.of("manual"));
        TurSNGenAi.RetrievalCounts counts = new TurSNGenAi.RetrievalCounts();
        TurSNGenAi.Pinned found = new TurSNGenAi.Pinned(List.of(chunk("Event.", "event-1")), 0);

        TurSNGenAi.Pinned spotlit = genAi.withSpotlights(context(true), QUESTION, PT,
                Map.of(TurSNGenAi.SOURCE_ID, List.of("event-1")), found, counts);

        assertThat(spotlit).isSameAs(found);
        assertThat(counts.spotlit).isEmpty();
        verifyNoInteractions(vectorStore);
    }

    @Test
    void theSpotlitChunksAreReadInsideTheFiltersAndThePartition() {
        when(spotlightProcess.spotlitDocumentIds(any(), any(), any(), any())).thenReturn(List.of("manual"));
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(chunk("Manual.", "manual")));
        TurGenAiContext partitioned = context(true).withPartition(new TurSEPartition("site_key", "blog-a"));

        genAi.withSpotlights(partitioned, QUESTION, PT, Map.of("type", List.of("PDF")),
                new TurSNGenAi.Pinned(List.of(), 0), null);

        ArgumentCaptor<SearchRequest> request = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(request.capture());
        String filter = request.getValue().getFilterExpression().toString();
        assertThat(filter).contains("manual").contains("PDF").contains("blog-a");
        verify(spotlightProcess).spotlitDocumentIds("library", PT, QUESTION,
                new TurSEPartition("site_key", "blog-a"));
    }

    @Test
    void theTurnGroundsOnNoMoreChunksThanItRetrieved() {
        when(spotlightProcess.spotlitDocumentIds(any(), any(), any(), any())).thenReturn(List.of("manual"));
        Document manual = chunk("Manual.", "manual");
        Document manual2 = chunk("Manual, part 2.", "manual");
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(manual, manual2));
        Document a = chunk("A.", "a");
        Document b = chunk("B.", "b");
        Document c = chunk("C.", "c");

        TurSNGenAi.Pinned spotlit = genAi.withSpotlights(context(true), QUESTION, PT, null,
                new TurSNGenAi.Pinned(List.of(a, b, c), 0), null);

        assertThat(spotlit.documents()).containsExactly(manual, manual2, a);
    }

    @Test
    void anEmptyRetrievalIsGroundedOnTheSpotlitDocument() {
        when(spotlightProcess.spotlitDocumentIds(any(), any(), any(), any())).thenReturn(List.of("manual"));
        Document manual = chunk("Manual.", "manual");
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(manual));

        TurSNGenAi.Pinned spotlit = genAi.withSpotlights(context(true), QUESTION, PT, null,
                new TurSNGenAi.Pinned(List.of(), 0), null);

        assertThat(spotlit.documents()).containsExactly(manual);
        assertThat(spotlit.information()).startsWith("THE SITE'S OWN PICK FOR THIS QUESTION")
                .doesNotContain("OTHER DOCUMENTS");
    }

    @Test
    void aFailedReadAnswersWithoutTheSpotlights() {
        when(spotlightProcess.spotlitDocumentIds(any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("cache down"));
        TurSNGenAi.Pinned found = new TurSNGenAi.Pinned(List.of(chunk("A.", "a")), 0);

        assertThat(genAi.withSpotlights(context(true), QUESTION, PT, null, found, null)).isSameAs(found);
    }

    @Test
    void theFenceIsTheCallersFiltersWithWhatWasReadInsideThem() {
        assertThat(TurSNGenAi.retrievalFence(null, null)).isNull();
        assertThat(TurSNGenAi.retrievalFence(Map.of(), null)).isNull();
        assertThat(TurSNGenAi.retrievalFence(Map.of("type", List.of("PDF")), null))
                .isEqualTo(Map.of("type", List.of("PDF")));
        assertThat(TurSNGenAi.retrievalFence(null, Map.of(TurSNGenAi.SOURCE_ID, List.of("e1"))))
                .isEqualTo(Map.of(TurSNGenAi.SOURCE_ID, List.of("e1")));
        assertThat(TurSNGenAi.retrievalFence(Map.of("type", List.of("PDF")),
                Map.of(TurSNGenAi.SOURCE_ID, List.of("e1"))))
                .containsEntry("type", List.of("PDF"))
                .containsEntry(TurSNGenAi.SOURCE_ID, List.of("e1"));
    }

    private static Document linked(String text, String sourceId, String title, String url) {
        return new Document(text, Map.of(TurSNGenAi.SOURCE_ID, sourceId, "title", title, "url", url));
    }

    /** T1446 — a declined spotlit question links each pinned document once, by title. */
    @Test
    void aDeclineOnASpotlitQuestionLinksThePinnedDocuments() {
        Document manual = linked("Margins.", "manual", "Formatting manual", "https://example.org/manual.pdf");
        Document manual2 = linked("Citations.", "manual", "Formatting manual", "https://example.org/manual.pdf");
        Document guide = linked("Guide.", "guide", "Citation guide", "https://example.org/guide");
        Document other = linked("Other.", "other", "Other page", "https://example.org/other");

        String decline = TurSNGenAi.spotlitDecline(
                new TurSNGenAi.Pinned(List.of(manual, manual2, guide, other), 0, 3), PT).orElseThrow();

        assertThat(decline).startsWith("Não encontrei a resposta em si")
                .contains("- [Formatting manual](https://example.org/manual.pdf)")
                .contains("- [Citation guide](https://example.org/guide)")
                .doesNotContain("Other page");
        assertThat(decline.split("manual\\.pdf", -1)).hasSize(2);
    }

    /** T1446 — the visitor's own pin is not offered as a spotlight, and nothing spotlit keeps the decline. */
    @Test
    void aDeclineWithoutSpotlitDocumentsIsUnchanged() {
        Document jacket = linked("Jacket.", "jacket", "Jacket", "https://example.org/jacket");
        Document manual = linked("Manual.", "manual", "Manual", "https://example.org/manual");

        assertThat(TurSNGenAi.spotlitDecline(new TurSNGenAi.Pinned(List.of(jacket), 1), PT)).isEmpty();
        assertThat(TurSNGenAi.spotlitDecline(null, PT)).isEmpty();
        assertThat(TurSNGenAi.spotlitDecline(new TurSNGenAi.Pinned(List.of(jacket, manual), 1, 1), Locale.ENGLISH)
                .orElseThrow())
                .contains("[Manual](https://example.org/manual)").doesNotContain("Jacket");
    }

    /** T1446 — a spotlit chunk with no address offers nothing to follow, so the decline stays. */
    @Test
    void aSpotlitDocumentWithoutAUrlKeepsTheDecline() {
        assertThat(TurSNGenAi.spotlitDecline(new TurSNGenAi.Pinned(List.of(chunk("Manual.", "manual")), 0, 1), PT))
                .isEmpty();
    }

    @Test
    void aPinWithoutSpotlightsReadsExactlyAsBefore() {
        Document jacket = chunk("Jacket.", "jacket");
        Document fleece = chunk("Fleece.", "fleece");

        assertThat(new TurSNGenAi.Pinned(List.of(jacket, fleece), 1).information())
                .isEqualTo("THE VISITOR IS ASKING ABOUT THIS DOCUMENT; answer about it first:\n\n[1] Jacket."
                        + "\n\nOTHER DOCUMENTS; mention them only as alternatives, and say so:\n\n[2] Fleece.");
    }
}

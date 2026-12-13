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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

import com.viglet.turing.llm.provider.store.lucene.TurLuceneVectorIndex;
import com.viglet.turing.llm.provider.store.lucene.TurLuceneVectorStore;
import com.viglet.turing.rag.TurGenAiContext;
import com.viglet.turing.rag.TurRagUtils;
import com.viglet.turing.rag.TurSNFullContextService;
import com.viglet.turing.searchengine.dsl.TurDslSearchResponse;
import com.viglet.turing.sn.dsl.TurDslSearchService;

/**
 * T1370 — a question whose answer is one sentence of a long page reaches the
 * judge with that sentence, end to end through the real parts: the ingestion
 * chunker, the embedded Lucene vector store on disk, the lexical recall that
 * fetches the page's chunks, and what the STRICT_RAG judge reads. Only the
 * site's lexical search (which found the page) and the embedding model (a
 * deterministic bag of words, so no provider is called) stand in.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurSNGenAiLongPageIT {

    private static final Locale EN = Locale.of("en", "US");
    private static final String SITE = "school";
    private static final String PAGE = "library-page";
    private static final String HOURS = "The library is open Monday to Friday, from 9 a.m. to 7 p.m.";

    @TempDir
    Path dir;

    private TurLuceneVectorIndex index;
    private TurLuceneVectorStore store;
    private TurDslSearchService search;
    private TurSNGenAi genAi;

    @BeforeEach
    void setUp() throws IOException {
        index = new TurLuceneVectorIndex(dir.resolve("chunks"));
        store = new TurLuceneVectorStore(index, new BagOfWords(), "chunks");
        search = mock(TurDslSearchService.class);
        genAi = new TurSNGenAi(null, null, null, null, null, null, null, null, null, null,
                new TurSNFullContextService(), null, null, null, search);
    }

    @AfterEach
    void tearDown() {
        index.close();
    }

    @Test
    void aSentenceOfALongPageReachesTheJudgeAsItsSource() {
        String body = longPage();
        assertThat(body.length()).isGreaterThan(5_000);
        List<Document> chunks = TurRagUtils.createDocumentsWithHeader("# Library and archive", body,
                Map.of(TurSNGenAi.SOURCE_ID, PAGE), PAGE);
        assertThat(chunks).hasSizeGreaterThan(TurSNGenAi.PINNED_CHUNKS);
        store.add(chunks);
        store.add(TurRagUtils.createDocumentsWithHeader("# Open day", "The open day is on 12 May in the main hall.",
                Map.of(TurSNGenAi.SOURCE_ID, "event-page"), "event-page"));
        when(search.search(eq(SITE), eq("en_US"), any())).thenReturn(Optional.of(hits(PAGE)));
        TurSNGenAi.RetrievalCounts counts = new TurSNGenAi.RetrievalCounts();

        // The vector pass found nothing (sourceCount 0 in the report); the site's search found the page.
        List<Document> retrieved = genAi.withLexicalRecall(context(),
                "What hours is the library open from Monday to Friday?", EN, null, List.of(), counts);

        assertThat(counts.lexicalHits).isEqualTo(1);
        assertThat(counts.lexicalDocuments).isEqualTo(1);
        assertThat(TurSNGenAi.judgedDocuments(retrieved)).containsExactly(PAGE);
        assertThat(TurSNGenAi.judgeSnippets(retrieved)).contains(HOURS);
    }

    /** About 5,500 characters about a library, the opening hours one sentence in the middle. */
    private static String longPage() {
        List<String> paragraphs = new ArrayList<>();
        String[] topics = { "rare books", "periodicals", "maps", "photographs", "theses", "manuscripts",
                "newspapers", "audio recordings", "posters", "letters", "glass plates", "films", "drawings",
                "medals" };
        for (int i = 0; i < topics.length; i++) {
            paragraphs.add("The collection of " + topics[i] + " was gathered over decades by donors and staff. "
                    + "Each item of the " + topics[i] + " collection is catalogued, described and kept in "
                    + "climate-controlled rooms. Researchers request " + topics[i] + " through the catalogue, "
                    + "and the archivists prepare them for consultation in the reading room. Digitised "
                    + topics[i] + " can be read online, and copies are made on request for teaching.");
            if (i == 7) {
                paragraphs.add(HOURS + " On public holidays it stays closed.");
            }
        }
        return String.join("\n\n", paragraphs);
    }

    private TurGenAiContext context() {
        return TurGenAiContext.builder().enabled(true).vectorStore(store).siteName(SITE).build();
    }

    private static TurDslSearchResponse hits(String... ids) {
        List<TurDslSearchResponse.Hit> list = new ArrayList<>();
        for (String id : ids) {
            list.add(new TurDslSearchResponse.Hit(id, 1.0, Map.of("title", id), null));
        }
        return new TurDslSearchResponse(1L, false,
                new TurDslSearchResponse.Hits(new TurDslSearchResponse.Total(ids.length, "eq"), 1.0, list), null);
    }

    /** Hashes each lower-cased word into a bucket, so shared words make texts close under cosine. */
    private static final class BagOfWords implements EmbeddingModel {
        private static final int DIMS = 256;

        private float[] vectorFor(String text) {
            float[] v = new float[DIMS];
            for (String word : (text == null ? "" : text).toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
                if (word.length() > 2) {
                    v[Math.floorMod(word.hashCode(), DIMS)] += 1f;
                }
            }
            double norm = 0;
            for (float x : v) {
                norm += x * x;
            }
            if (norm == 0) {
                v[0] = 1f;
                return v;
            }
            float scale = (float) (1 / Math.sqrt(norm));
            for (int i = 0; i < DIMS; i++) {
                v[i] *= scale;
            }
            return v;
        }

        @Override
        public float[] embed(String text) {
            return vectorFor(text);
        }

        @Override
        public float[] embed(Document document) {
            return vectorFor(document.getText());
        }

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            throw new UnsupportedOperationException();
        }

        @Override
        public int dimensions() {
            return DIMS;
        }
    }
}

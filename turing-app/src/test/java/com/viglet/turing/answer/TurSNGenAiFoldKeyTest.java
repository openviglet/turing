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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

import com.viglet.turing.rag.TurRagSource;

/**
 * T1479 — a chat answer cites one work once where the site folds by key: the
 * chunks are stamped from their own metadata, and the {@code sources} event and
 * the {@code [n]} numbers key by the stamp alike.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurSNGenAiFoldKeyTest {

    private static final String HANDLE = "https://repo.example.org/handle/1/147";
    private static final List<String> KEYS = List.of("work_id", "url");

    private static Document chunk(String id, String source, String url, String workId, double score) {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("source_id", id);
        meta.put("source_apps", source);
        meta.put("url", url);
        if (workId != null) {
            meta.put("work_id", workId);
        }
        return Document.builder().id(id + "-0").text("text of " + id).metadata(meta).score(score).build();
    }

    @Test
    void aChunkIsStampedWithItsWorksKeyAndItsSourceRank() {
        Document page = chunk("page", "projects", "https://projects.example.org/report", HANDLE, 0.9);

        Document stamped = TurSNGenAi.foldKeyed(page, KEYS, List.of("repository", "projects"));

        assertThat(stamped.getMetadata()).containsEntry(TurRagSource.FOLD_KEY, HANDLE)
                .containsEntry(TurRagSource.FOLD_RANK, 1);
        assertThat(stamped.getText()).isEqualTo(page.getText());
        assertThat(stamped.getScore()).isEqualTo(0.9);
        assertThat(page.getMetadata()).doesNotContainKey(TurRagSource.FOLD_KEY);
    }

    @Test
    void aChunkWithoutAKeyIsLeftAsIs() {
        Document bare = Document.builder().id("x").text("t").metadata(new LinkedHashMap<>()).build();

        assertThat(TurSNGenAi.foldKeyed(bare, KEYS, List.of())).isSameAs(bare);
    }

    @Test
    void theSourcesEventAndTheAnswerNumbersNameOneWorkOnce() {
        List<Document> stamped = List.of(
                chunk("page", "projects", "https://projects.example.org/report", HANDLE, 0.9),
                chunk("other", "projects", "https://projects.example.org/other", null, 0.8),
                chunk("item", "repository", HANDLE, null, 0.4))
                .stream().map(d -> TurSNGenAi.foldKeyed(d, KEYS, List.of("repository"))).toList();

        List<TurRagSource> sources = TurAnswerAttribution.sources(stamped);
        List<String> labelled = TurSNGenAi.Pinned.labelled(stamped);

        // The work is source 1, cited from the repository; the other page is source 2.
        assertThat(sources).extracting(TurRagSource::sourceId).containsExactly("item", "other");
        assertThat(sources.get(0).url()).isEqualTo(HANDLE);
        assertThat(labelled).containsExactly("[1] text of page", "[2] text of other", "[1] text of item");
    }
}

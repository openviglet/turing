/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.searchengine.solr;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.apache.solr.common.SolrDocument;
import org.apache.solr.common.SolrDocumentList;
import org.junit.jupiter.api.Test;

import com.viglet.turing.commons.se.similar.TurSESimilarResult;
import com.viglet.turing.searchengine.spi.TurSESite;

/**
 * T1409 — a Solr similar document carries its image and summary, read from the site's
 * default image and description fields ({@code image} and {@code abstract} when it names none).
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurSolrSimilarCardTest {

    private static SolrDocumentList seedAnd(SolrDocument other) {
        SolrDocumentList docs = new SolrDocumentList();
        docs.add(new SolrDocument(new java.util.HashMap<>(Map.of("id", "seed"))));
        docs.add(other);
        return docs;
    }

    @Test
    void readsTheSitesOwnImageAndDescriptionFields() {
        SolrDocument other = new SolrDocument();
        other.setField("id", "other");
        other.setField("title", "A talk");
        other.addField("cover", "https://projetos.example/talk.jpg");
        other.addField("cover", "https://projetos.example/second.jpg");
        other.setField("lead", "What the talk is about.");

        List<TurSESimilarResult> results = TurSolrSearchEnginePlugin.toSimilarResults(seedAnd(other), "seed", 5,
                new TurSESite("s", "site", null, "cover", "lead"));

        assertThat(results).singleElement().satisfies(r -> {
            assertThat(r.getId()).isEqualTo("other");
            assertThat(r.getImage()).isEqualTo("https://projetos.example/talk.jpg");
            assertThat(r.getExcerpt()).isEqualTo("What the talk is about.");
        });
    }

    @Test
    void aSiteNamingNoFieldsReadsImageAndAbstract() {
        SolrDocument other = new SolrDocument();
        other.setField("id", "other");
        other.setField("image", "https://x.example/a.jpg");
        other.setField("abstract", "Summary.");

        List<TurSESimilarResult> results = TurSolrSearchEnginePlugin.toSimilarResults(seedAnd(other), "seed", 5,
                null);

        assertThat(results).singleElement().satisfies(r -> {
            assertThat(r.getImage()).isEqualTo("https://x.example/a.jpg");
            assertThat(r.getExcerpt()).isEqualTo("Summary.");
        });
    }
}

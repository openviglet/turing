/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.searchengine.elasticsearch;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.viglet.turing.commons.se.similar.TurSESimilarResult;
import com.viglet.turing.searchengine.spi.TurSESite;

/**
 * T1409 — an Elasticsearch similar document carries its image and summary from its
 * {@code _source}, as the site names the fields.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurElasticsearchSimilarCardTest {

    @Test
    void readsTheSitesOwnFieldsTakingTheFirstOfAList() {
        TurSESimilarResult result = TurElasticsearchSearchEnginePlugin.similarResult("other",
                Map.of("title", "A talk", "cover", List.of("https://x.example/a.jpg", "https://x.example/b.jpg"),
                        "lead", "Summary."),
                new TurSESite("s", "site", null, "cover", "lead"));

        assertThat(result.getImage()).isEqualTo("https://x.example/a.jpg");
        assertThat(result.getExcerpt()).isEqualTo("Summary.");
        assertThat(result.getTitle()).isEqualTo("A talk");
    }

    @Test
    void aDocumentWithoutThemLeavesBothEmpty() {
        TurSESimilarResult result = TurElasticsearchSearchEnginePlugin.similarResult("other",
                Map.of("title", "A talk"), new TurSESite("s", "site", null));

        assertThat(result.getImage()).isNull();
        assertThat(result.getExcerpt()).isNull();
    }
}

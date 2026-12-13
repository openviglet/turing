/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed to the Apache Software Foundation (ASF) under one or more contributor license
 * agreements. See the NOTICE file distributed with this work for additional information regarding
 * copyright ownership. The ASF licenses this file to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance with the License. You may obtain a
 * copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package com.viglet.turing.searchengine.elasticsearch;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import co.elastic.clients.elasticsearch._types.aggregations.Aggregate;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.elasticsearch.core.search.InnerHitsResult;
import co.elastic.clients.json.JsonData;

import com.viglet.turing.searchengine.result.TurSEResult;

/**
 * T1479 — collapses an Elasticsearch search on the search's collapse field, one
 * hit per value, each carrying its copies as inner hits.
 *
 * <p>Elasticsearch puts every document with no value in one group, so a
 * collapse is kept only when no matching document lacks the field: the request
 * counts the ones that do ({@code missing}), and the caller searches again
 * without the collapse when any does, as before the site's documents were
 * indexed again with the field. {@code hits.total} still counts every copy, so
 * the number of works is a {@code cardinality} of the field, exact up to
 * {@value #PRECISION_THRESHOLD} values. Aggregations ignore a collapse: facets
 * count each copy.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
final class TurElasticsearchCollapse {

    static final String INNER_HITS = "fold";
    static final int INNER_HITS_SIZE = 11;
    static final int PRECISION_THRESHOLD = 40_000;
    private static final String WORKS = "fold_works";
    private static final String MISSING = "fold_missing";

    private TurElasticsearchCollapse() {
    }

    /** The keyword field a {@code STRING} field is collapsed and aggregated on. */
    static String keywordField(String field) {
        return field + ".keyword";
    }

    /** Collapses the request on {@code field}, with the counts {@link #complete} and {@link #works} read. */
    static void apply(SearchRequest.Builder searchBuilder, String field) {
        String keyword = keywordField(field);
        searchBuilder.collapse(c -> c.field(keyword)
                .innerHits(i -> i.name(INNER_HITS).size(INNER_HITS_SIZE)));
        searchBuilder.aggregations(WORKS, a -> a.cardinality(c -> c.field(keyword)
                .precisionThreshold(PRECISION_THRESHOLD)));
        searchBuilder.aggregations(MISSING, a -> a.missing(m -> m.field(keyword)));
    }

    /** Whether every matching document has a value, so the collapse lost none of them. */
    static boolean complete(SearchResponse<?> response) {
        Aggregate missing = response.aggregations() == null ? null : response.aggregations().get(MISSING);
        return missing != null && missing.isMissing() && missing.missing().docCount() == 0;
    }

    /** The number of distinct values among the matching documents: the works found. */
    static long works(SearchResponse<?> response, long fallback) {
        Aggregate works = response.aggregations() == null ? null : response.aggregations().get(WORKS);
        return works != null && works.isCardinality() ? works.cardinality().value() : fallback;
    }

    /**
     * The copies collapsed into {@code hit}: its inner hits, itself left out,
     * best-ranked first.
     */
    @SuppressWarnings("unchecked")
    static List<TurSEResult> members(Hit<?> hit) {
        Map<String, InnerHitsResult> inner = hit.innerHits();
        InnerHitsResult fold = inner == null ? null : inner.get(INNER_HITS);
        if (fold == null || fold.hits() == null || fold.hits().hits() == null) {
            return List.of();
        }
        List<TurSEResult> members = new ArrayList<>();
        for (Hit<JsonData> copy : fold.hits().hits()) {
            if (copy.source() == null || (hit.id() != null && hit.id().equals(copy.id()))) {
                continue;
            }
            members.add(TurSEResult.builder().fields(copy.source().to(Map.class)).build());
        }
        return members;
    }
}

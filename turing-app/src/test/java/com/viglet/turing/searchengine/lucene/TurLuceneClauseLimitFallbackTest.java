/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.searchengine.lucene;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StringField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.MatchAllDocsQuery;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;
import org.junit.jupiter.api.Test;

import com.viglet.turing.commons.se.TurSEParameters;
import com.viglet.turing.commons.sn.TurSNConfig;
import com.viglet.turing.commons.sn.bean.TurSNSearchParams;
import com.viglet.turing.commons.sn.search.TurSNSiteSearchContext;
import com.viglet.turing.searchengine.result.TurSEResults;
import com.viglet.turing.searchengine.spi.TurSESiteSearchConfig;
import com.viglet.turing.searchengine.spi.TurSESiteSettings;

/**
 * T1457 — a sentence whose synonym expansion goes past Lucene's clause limit answers
 * without the synonyms on every path that builds the search's query: the main search
 * (T1304), its wildcard retry, which keeps the request's locale, and the facet
 * drill-down an OR facet the request filters on runs.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurLuceneClauseLimitFallbackTest {

    private static final Locale PT_BR = Locale.of("pt", "BR");

    private final TurLuceneQueryBuilder queryBuilder = mock(TurLuceneQueryBuilder.class);
    private final TurSESiteSearchConfig siteSearchConfig = mock(TurSESiteSearchConfig.class);

    /**
     * More nested clauses than {@link IndexSearcher#getMaxClauseCount()} allows, as a
     * synonym expansion builds them: each group within the limit, the whole past it, so
     * the search, not the builder, refuses it ({@code TooManyNestedClauses}).
     */
    private static Query pastTheClauseLimit() {
        int perGroup = 100;
        BooleanQuery.Builder outer = new BooleanQuery.Builder();
        for (int g = 0; g * perGroup <= IndexSearcher.getMaxClauseCount(); g++) {
            BooleanQuery.Builder group = new BooleanQuery.Builder();
            for (int i = 0; i < perGroup; i++) {
                group.add(new TermQuery(new Term("text", "word" + g + "_" + i)), BooleanClause.Occur.SHOULD);
            }
            outer.add(group.build(), BooleanClause.Occur.SHOULD);
        }
        return outer.build();
    }

    private TurLucene lucene(int wildcardNoResults) {
        when(siteSearchConfig.siteSettings("educacao")).thenReturn(Optional.of(TurSESiteSettings.builder()
                .id("site-id").name("educacao").wildcardNoResults(wildcardNoResults).build()));
        lenient().when(queryBuilder.getFacetFields(any(), any(TurSEParameters.class))).thenReturn(List.of());
        lenient().when(queryBuilder.getFacetFields(any(), anyString())).thenReturn(List.of());
        lenient().when(queryBuilder.getHLFields(any())).thenReturn(List.of());
        return new TurLucene(siteSearchConfig, queryBuilder, null, null);
    }

    private static TurSNSiteSearchContext context() {
        TurSNSearchParams params = new TurSNSearchParams();
        params.setQ("preciso do documento para criar normas da abnt");
        params.setP(1);
        params.setRows(10);
        return new TurSNSiteSearchContext("educacao", new TurSNConfig(), new TurSEParameters(params), PT_BR,
                URI.create("http://localhost/api/sn/educacao/search"));
    }

    private interface Search {
        Optional<TurSEResults> run(TurLuceneInstance instance) throws Exception;
    }

    private static Optional<TurSEResults> overOneDocument(Search search) throws Exception {
        try (Directory directory = new ByteBuffersDirectory()) {
            try (IndexWriter writer = new IndexWriter(directory, new IndexWriterConfig())) {
                Document doc = new Document();
                doc.add(new StringField("id", "manual-abnt", Field.Store.YES));
                writer.addDocument(doc);
            }
            try (DirectoryReader reader = DirectoryReader.open(directory)) {
                TurLuceneInstance instance = mock(TurLuceneInstance.class);
                when(instance.getSearcher()).thenReturn(new IndexSearcher(reader));
                return search.run(instance);
            }
        }
    }

    @Test
    void theFacetDrillDownSearchesAgainWithoutSynonyms() throws Exception {
        TurLucene lucene = lucene(0);
        when(queryBuilder.buildQuery(any(), any(), any(), eq(true))).thenReturn(pastTheClauseLimit());
        when(queryBuilder.buildQuery(any(), any(), any(), eq(false))).thenReturn(MatchAllDocsQuery.INSTANCE);

        Optional<TurSEResults> results = overOneDocument(
                instance -> lucene.retrieveFacetLuceneFromSN(instance, context(), "type"));

        assertThat(results).hasValueSatisfying(found -> assertThat(found.getNumFound()).isEqualTo(1));
        verify(queryBuilder).buildQuery(any(), any(), eq(PT_BR), eq(false));
    }

    @Test
    void theMainSearchSearchesAgainWithoutSynonyms() throws Exception {
        TurLucene lucene = lucene(0);
        when(queryBuilder.buildQuery(any(), any(), any(), eq(true))).thenReturn(pastTheClauseLimit());
        when(queryBuilder.buildQuery(any(), any(), any(), eq(false))).thenReturn(MatchAllDocsQuery.INSTANCE);

        Optional<TurSEResults> results = overOneDocument(instance -> lucene.retrieveLuceneFromSN(instance, context()));

        assertThat(results).hasValueSatisfying(found -> assertThat(found.getNumFound()).isEqualTo(1));
    }

    @Test
    void theWildcardRetryKeepsTheLocaleAndFallsBackToo() throws Exception {
        TurLucene lucene = lucene(1);
        when(queryBuilder.buildQuery(any(), any(), any(), anyBoolean()))
                .thenReturn(new TermQuery(new Term("id", "nothing")));
        when(queryBuilder.buildWildcardQuery(any(), any(), any(), eq(true))).thenReturn(pastTheClauseLimit());
        when(queryBuilder.buildWildcardQuery(any(), any(), any(), eq(false))).thenReturn(MatchAllDocsQuery.INSTANCE);

        Optional<TurSEResults> results = overOneDocument(instance -> lucene.retrieveLuceneFromSN(instance, context()));

        assertThat(results).hasValueSatisfying(found -> assertThat(found.getNumFound()).isEqualTo(1));
        verify(queryBuilder).buildWildcardQuery(any(), any(), eq(PT_BR), eq(true));
        verify(queryBuilder).buildWildcardQuery(any(), any(), eq(PT_BR), eq(false));
    }
}

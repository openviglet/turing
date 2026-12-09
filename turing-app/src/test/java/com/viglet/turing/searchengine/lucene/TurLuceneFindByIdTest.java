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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.facet.FacetsConfig;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.viglet.turing.commons.se.TurSEParameters;
import com.viglet.turing.commons.se.TurSEPartition;
import com.viglet.turing.commons.sn.TurSNConfig;
import com.viglet.turing.commons.sn.bean.TurSNSearchParams;
import com.viglet.turing.commons.sn.search.TurSNSiteSearchContext;
import com.viglet.turing.searchengine.result.TurSEResult;
import com.viglet.turing.searchengine.spi.TurSESite;
import com.viglet.turing.searchengine.spi.TurSESiteSearchConfig;
import com.viglet.turing.searchengine.spi.TurSESiteSettings;

/**
 * T1447 — the Lucene engine looks a document up by id, as Solr does, so a
 * spotlight pins the indexed document instead of its own stored copy.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurLuceneFindByIdTest {

    private static final String SITE = "educacao";

    private TurLuceneInstance instance;
    private TurLuceneSearchEnginePlugin plugin;

    @BeforeEach
    void setUp() throws Exception {
        ByteBuffersDirectory directory = new ByteBuffersDirectory();
        IndexWriter writer = new IndexWriter(directory, new IndexWriterConfig(new TurLucenePerFieldAnalyzer()));
        writer.addDocument(page("campus:post:32", "Cultural space", "campus"));
        writer.addDocument(page("library:post:7", "Library catalogue", "library"));
        writer.commit();
        instance = new TurLuceneInstance(writer, directory, Path.of("find-by-id"), new FacetsConfig());

        TurLuceneInstanceProcess instanceProcess = mock(TurLuceneInstanceProcess.class);
        when(instanceProcess.initLuceneInstance(anyString(), any(Locale.class))).thenReturn(Optional.of(instance));
        TurSESiteSearchConfig siteSearchConfig = mock(TurSESiteSearchConfig.class);
        when(siteSearchConfig.siteSettings(SITE)).thenReturn(Optional.of(
                TurSESiteSettings.builder().id("site-id").name(SITE).build()));
        when(siteSearchConfig.enabledFields("site-id")).thenReturn(List.of());
        TurLuceneQueryBuilder queryBuilder = new TurLuceneQueryBuilder(siteSearchConfig, null, null, null);
        plugin = new TurLuceneSearchEnginePlugin(null, instanceProcess, queryBuilder, siteSearchConfig, null, null);
    }

    @AfterEach
    void tearDown() throws Exception {
        instance.close();
    }

    private static Document page(String id, String title, String siteKey) {
        Document doc = new Document();
        doc.add(new StringField("id", id, Field.Store.YES));
        doc.add(new TextField("title", title, Field.Store.YES));
        doc.add(new StringField("type", "Page", Field.Store.YES));
        doc.add(new StringField("site_key", siteKey, Field.Store.YES));
        doc.add(new StringField("$facets", "internal", Field.Store.YES));
        return doc;
    }

    private static TurSNSiteSearchContext context(TurSEPartition partition) {
        TurSNSearchParams params = new TurSNSearchParams();
        params.setQ("cultural space");
        params.setP(1);
        params.setRows(10);
        TurSEParameters seParameters = new TurSEParameters(params);
        seParameters.setPartition(partition);
        return new TurSNSiteSearchContext(SITE, new TurSNConfig(), seParameters, Locale.US,
                URI.create("http://localhost/api/sn/educacao/search"));
    }

    private static TurSESite site() {
        return new TurSESite(null, SITE, null);
    }

    @Test
    void thePinnedIdComesBackAsTheIndexedDocument() {
        TurSEResult result = plugin.findById(context(null), site(), "campus:post:32").orElseThrow();

        assertThat(result.getFields())
                .containsEntry("id", "campus:post:32")
                .containsEntry("title", "Cultural space")
                .containsEntry("type", "Page")
                .doesNotContainKey("$facets");
    }

    @Test
    void anIdTheIndexLacksIsEmptySoTheStoredCopyStands() {
        assertThat(plugin.findById(context(null), site(), "campus:post:999")).isEmpty();
        assertThat(plugin.findById(context(null), site(), " ")).isEmpty();
    }

    @Test
    void aDocumentOfAnotherPartitionIsNotFound() {
        TurSEPartition campus = new TurSEPartition("site_key", "campus");

        assertThat(plugin.findById(context(campus), site(), "campus:post:32")).isPresent();
        assertThat(plugin.findById(context(campus), site(), "library:post:7")).isEmpty();
    }
}

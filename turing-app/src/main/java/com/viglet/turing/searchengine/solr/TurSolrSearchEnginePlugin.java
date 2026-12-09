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
package com.viglet.turing.searchengine.solr;

import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.commons.se.similar.TurSESimilarResult;
import com.viglet.turing.commons.sn.field.TurSNFieldName;
import com.viglet.turing.commons.sn.search.TurSNSiteSearchContext;
import com.viglet.turing.searchengine.persistence.model.TurSEInstance;
import com.viglet.turing.searchengine.spi.TurSESite;
import com.viglet.turing.searchengine.spi.TurSESiteLocale;
import com.viglet.turing.searchengine.TurSearchEnginePlugin;
import com.viglet.turing.searchengine.TurSESynonymApplyResult;
import com.viglet.turing.searchengine.TurSESynonymRule;
import com.viglet.turing.system.properties.TurConfigProperties;
import com.viglet.turing.searchengine.result.TurSEResults;
import com.viglet.turing.searchengine.TurSECoreInfo;
import com.viglet.turing.searchengine.solr.source.TurSolrInstanceSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.apache.solr.client.solrj.request.SolrQuery;

/**
 * Solr implementation of the search engine plugin interface.
 *
 * @author Alexandre Oliveira
 * @since 2025.4.4
 */
@Slf4j
@Component
public class TurSolrSearchEnginePlugin implements TurSearchEnginePlugin {

    // --- S1192: extracted duplicated literals ---
    private static final String CHUNK_INDEX = "chunkIndex";
    private static final String ASSET_ID = "assetId";
    private static final String SCORE = "score";
    private static final String SOURCE_FILE = "sourceFile";
    private static final String LABEL = "label";
    private static final String STATUS = "status";


    private static final String VERSION_KEY = "version";

    private final TurSolr turSolr;
    private final TurSolrInstanceProcess turSolrInstanceProcess;
    private final TurConfigProperties turConfigProperties;
    private final ResourceLoader resourceLoader;
    private final TurSolrInstanceSource solrInstanceSource;

    public TurSolrSearchEnginePlugin(TurSolr turSolr,
            TurSolrInstanceProcess turSolrInstanceProcess,
            TurConfigProperties turConfigProperties,
            ResourceLoader resourceLoader,
            TurSolrInstanceSource solrInstanceSource) {
        this.turSolr = turSolr;
        this.turSolrInstanceProcess = turSolrInstanceProcess;
        this.turConfigProperties = turConfigProperties;
        this.resourceLoader = resourceLoader;
        this.solrInstanceSource = solrInstanceSource;
    }

    private TurSEInstance effective(TurSEInstance original) {
        if (solrInstanceSource == null || !solrInstanceSource.isReadOnly()) {
            return original;
        }
        String endpoint = solrInstanceSource.getConfiguredEndpoint();
        if (endpoint == null || endpoint.isBlank()) {
            return original;
        }
        if (original != null && endpoint.equals(original.getEndpointUrl())) {
            return original;
        }
        TurSEInstance override = new TurSEInstance();
        if (original != null) {
            override.setId(original.getId());
            override.setTitle(original.getTitle());
            override.setDescription(original.getDescription());
            override.setIcon(original.getIcon());
            override.setEnabled(original.getEnabled());
            override.setTurSEVendor(original.getTurSEVendor());
        }
        override.setEndpointUrl(endpoint);
        return override;
    }

    @Override
    public Optional<TurSEResults> retrieveSearchResults(TurSNSiteSearchContext context) {
        return turSolrInstanceProcess
                .initSolrInstance(context.getSiteName(), context.getLocale())
                .flatMap(turSolrInstance -> turSolr.retrieveSolrFromSN(turSolrInstance, context));
    }

    @Override
    public Optional<TurSEResults> retrieveFacetResults(TurSNSiteSearchContext context, String facetName) {
        return turSolrInstanceProcess
                .initSolrInstance(context.getSiteName(), context.getLocale())
                .flatMap(turSolrInstance -> turSolr.retrieveFacetSolrFromSN(turSolrInstance, context, facetName));
    }

    @Override
    public String getPluginType() {
        return "solr";
    }

    /** T1103 — {@code TurSolrQueryBuilder} filters on {@code restrictIds}. */
    @Override
    public boolean supportsIdRestriction() {
        return true;
    }

    // ---- Index lifecycle -------------------------------------------------

    @Override
    public void createIndex(TurSEInstance seInstance, TurSESiteLocale siteLocale, String indexName,
            Map<String, TurSEFieldType> fieldTypes) {
        seInstance = effective(seInstance);
        String configSet = siteLocale.language().getLanguage();
        String[] locales = {"en", "es", "pt"};
        if (!Arrays.asList(locales).contains(configSet)) {
            configSet = "en";
        }
        String solrURL = getSolrUrl(seInstance);
        if (isCloud(seInstance)) {
            try {
                TurSolrUtils.createCollection(solrURL, indexName,
                        resourceLoader.getResource(
                                String.format("classpath:solr/configsets/%s.zip", configSet))
                                .getInputStream(),
                        1);
            } catch (IOException e) {
                log.error("Failed to create Solr collection '{}': {}", indexName, e.getMessage(), e);
            }
        } else {
            // T1247b — a split endpoint gets the core on its update side and its query side.
            for (String root : coreRoots(seInstance, solrURL)) {
                TurSolrUtils.createCore(root, indexName, configSet);
            }
        }
    }

    @Override
    public void deleteIndex(TurSEInstance seInstance, String indexName) {
        seInstance = effective(seInstance);
        String solrUrl = getSolrUrl(seInstance);
        if (isCloud(seInstance)) {
            TurSolrUtils.deleteCollection(solrUrl, indexName);
        } else {
            for (String root : coreRoots(seInstance, solrUrl)) {
                TurSolrUtils.deleteCore(root, indexName);
            }
        }
    }

    @Override
    public void clearIndex(TurSEInstance seInstance, String indexName) {
        TurSolrUtils.clearCore(effective(seInstance), indexName);
    }

    @Override
    public boolean indexExists(TurSEInstance seInstance, String indexName) {
        seInstance = effective(seInstance);
        if (isCloud(seInstance)) {
            return TurSolrUtils.collectionExists(seInstance, indexName);
        }
        return TurSolrUtils.coreExists(seInstance, indexName);
    }

    @Override
    public List<TurSECoreInfo> listIndexes(TurSEInstance seInstance) {
        seInstance = effective(seInstance);
        if (isCloud(seInstance)) {
            return TurSolrUtils.listCollections(seInstance);
        }
        return TurSolrUtils.listCores(seInstance);
    }

    // ---- Schema management -----------------------------------------------

    @Override
    public void addOrUpdateField(TurSEInstance seInstance, String indexName, String fieldName,
            TurSEFieldType fieldType, boolean stored, boolean multiValued, boolean isNew) {
        TurSolrFieldAction action = isNew ? TurSolrFieldAction.ADD : TurSolrFieldAction.REPLACE;
        TurSolrUtils.addOrUpdateField(action, effective(seInstance), indexName, fieldName, fieldType,
                stored, multiValued);
    }

    @Override
    public void deleteField(TurSEInstance seInstance, String indexName, String fieldName,
            TurSEFieldType fieldType) {
        TurSolrUtils.deleteField(effective(seInstance), indexName, fieldName, fieldType);
    }

    @Override
    public boolean fieldExists(TurSEInstance seInstance, String indexName, String fieldName) {
        return TurSolrUtils.existsField(effective(seInstance), indexName, fieldName);
    }

    /** T1243 — Solr keeps a schema the console checks and repairs. */
    @Override
    public boolean hasFieldSchema() {
        return true;
    }

    /** T1243 — the field from the core's schema, read from the effective instance. */
    @Override
    public java.util.Optional<com.viglet.turing.searchengine.TurSEFieldSchema> fieldSchema(
            TurSEInstance seInstance, String indexName, String fieldName) {
        TurSEInstance instance = effective(seInstance);
        if (!TurSolrUtils.existsField(instance, indexName, fieldName)) {
            return java.util.Optional.empty();
        }
        com.viglet.turing.searchengine.solr.bean.TurSolrFieldBean field = TurSolrUtils.getField(instance, indexName, fieldName);
        if (field == null) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(new com.viglet.turing.searchengine.TurSEFieldSchema(field.getType(),
                turingType(field.getType()), field.isMultiValued()));
    }

    /** The Turing type whose Solr type is {@code solrType}, or {@code null}. */
    static TurSEFieldType turingType(String solrType) {
        if (solrType == null || solrType.isBlank()) {
            return null;
        }
        for (TurSEFieldType type : TurSEFieldType.values()) {
            if (java.util.Objects.equals(TurSolrUtils.getSolrFieldType(type), solrType)) {
                return type;
            }
        }
        return null;
    }

    // ---- Synonyms (T663 / §XXXIX, Block AP) ------------------------------

    /**
     * Base name for the per-locale Solr Managed Synonyms resource. The query
     * analyzer in the configset must reference it via
     * {@code ManagedSynonymGraphFilterFactory managed="turing_<locale>"} for the
     * push to take effect at query time.
     */
    private static final String SYNONYM_RESOURCE_BASE = "turing";

    @Override
    public boolean supportsSynonyms() {
        return true;
    }

    @Override
    public TurSESynonymApplyResult applySynonyms(TurSEInstance seInstance, String indexName,
            Locale locale, List<TurSESynonymRule> rules) {
        TurSolrSynonymPayload payload = TurSolrManagedSynonymPayloadBuilder.build(rules);
        List<String> warnings = new ArrayList<>(payload.warnings());
        int applied = payload.appliedRules();

        if (!payload.mappings().isEmpty()) {
            String resource = TurSolrManagedSynonymPayloadBuilder.resourceForLocale(
                    SYNONYM_RESOURCE_BASE, locale);
            TurSEInstance effective = effective(seInstance);
            boolean pushed = TurSolrUtils.putManagedSynonyms(effective, indexName, resource,
                    payload.mappings());
            if (pushed) {
                // Managed-resource edits need a core reload to take effect.
                TurSolrUtils.reloadCore(effective, indexName);
            } else {
                warnings.add("Solr rejected the managed-synonyms update for core '" + indexName
                        + "' (resource '" + resource + "'); rules were not applied. Ensure the "
                        + "query analyzer uses ManagedSynonymGraphFilterFactory managed=\"" + resource
                        + "\".");
                applied = 0;
            }
        }
        return new TurSESynonymApplyResult(true, applied, payload.unsupportedTypes(), warnings);
    }

    // ---- Document operations ---------------------------------------------

    /** T1310 — the id {@link TurSolr} writes a site's documents under; {@code null} without a site. */
    private static String siteId(TurSESite turSNSite) {
        return turSNSite == null ? null : turSNSite.id();
    }

    @Override
    public boolean indexDocument(TurSESite turSNSite, Locale locale, Map<String, Object> attributes) {
        return turSolrInstanceProcess
                .initSolrInstance(turSNSite.name(), locale)
                .map(turSolrInstance -> {
                    turSolr.indexing(turSolrInstance, siteId(turSNSite), attributes);
                    return true;
                }).orElse(false);
    }

    @Override
    public int indexDocuments(TurSESite turSNSite, Locale locale,
            List<Map<String, Object>> documents) {
        if (documents == null || documents.isEmpty()) {
            return 0;
        }
        return turSolrInstanceProcess
                .initSolrInstance(turSNSite.name(), locale)
                .map(turSolrInstance -> turSolr.indexingBatch(turSolrInstance, siteId(turSNSite), documents))
                .orElse(0);
    }

    @Override
    public boolean deIndex(TurSESite turSNSite, Locale locale, String id) {
        return turSolrInstanceProcess
                .initSolrInstance(turSNSite.name(), locale)
                .map(turSolrInstance -> {
                    turSolr.deIndexing(turSolrInstance, id);
                    return true;
                }).orElse(false);
    }

    @Override
    public boolean deIndexByType(TurSESite turSNSite, Locale locale, String type) {
        return turSolrInstanceProcess
                .initSolrInstance(turSNSite.name(), locale)
                .map(turSolrInstance -> {
                    turSolr.deIndexingByType(turSolrInstance, type);
                    return true;
                }).orElse(false);
    }

    @Override
    public boolean deIndexByFields(TurSESite turSNSite, Locale locale, Map<String, String> fields) {
        return turSolrInstanceProcess
                .initSolrInstance(turSNSite.name(), locale)
                .map(turSolrInstance -> {
                    turSolr.deIndexingByFields(turSolrInstance, fields);
                    return true;
                }).orElse(false);
    }

    @Override
    public boolean commit(TurSESite turSNSite, Locale locale) {
        return turSolrInstanceProcess
                .initSolrInstance(turSNSite.name(), locale)
                .map(turSolr::commit).orElse(false);
    }

    // ---- T24b / §III.2 standalone (RAG BM25 cores) -----------------------

    /**
     * T24b — pushes a single {@link Map} body into the named Solr core
     * via {@link org.apache.solr.client.solrj.SolrClient#add}. Bypasses
     * the SN-site-driven {@link TurSolr#indexing} path because RAG cores
     * have a simple, fixed schema (id + content + locale + assetId +
     * chunkIndex + sourceFile) and don't need field-type / multi-value
     * normalization.
     */
    @Override
    public boolean indexStandaloneDocument(TurSEInstance seInstance, String indexName,
            Map<String, Object> attributes) {
        return turSolrInstanceProcess.initSolrInstance(effective(seInstance), indexName)
                .map(instance -> {
                    try {
                        org.apache.solr.common.SolrInputDocument doc =
                                new org.apache.solr.common.SolrInputDocument();
                        attributes.forEach(doc::addField);
                        // T1262 — into the core, visible within the configured commitWithin.
                        instance.getUpdateClient().add(instance.getCore(), doc, turSolr.getCommitWithin());
                        return true;
                    } catch (Exception e) {
                        log.warn("[Solr] standalone index '{}' failed: {}", indexName, e.getMessage());
                        return false;
                    }
                }).orElse(false);
    }

    @Override
    public int indexStandaloneDocuments(TurSEInstance seInstance, String indexName,
            List<Map<String, Object>> documents) {
        if (documents == null || documents.isEmpty()) {
            return 0;
        }
        // Solr accepts a Collection<SolrInputDocument> in a single add call
        // — one HTTP round-trip for the whole batch instead of N.
        return turSolrInstanceProcess.initSolrInstance(effective(seInstance), indexName)
                .map(instance -> {
                    java.util.List<org.apache.solr.common.SolrInputDocument> batch =
                            new java.util.ArrayList<>(documents.size());
                    for (Map<String, Object> attrs : documents) {
                        org.apache.solr.common.SolrInputDocument doc =
                                new org.apache.solr.common.SolrInputDocument();
                        attrs.forEach(doc::addField);
                        batch.add(doc);
                    }
                    try {
                        instance.getUpdateClient().add(instance.getCore(), batch, turSolr.getCommitWithin());
                        return batch.size();
                    } catch (Exception e) {
                        log.warn("[Solr] standalone batch index '{}' failed: {}",
                                indexName, e.getMessage());
                        return 0;
                    }
                }).orElse(0);
    }

    @Override
    public boolean deIndexStandalone(TurSEInstance seInstance, String indexName, String id) {
        return turSolrInstanceProcess.initSolrInstance(effective(seInstance), indexName)
                .map(instance -> {
                    try {
                        instance.getUpdateClient().deleteById(instance.getCore(), id, turSolr.getCommitWithin());
                        return true;
                    } catch (Exception e) {
                        log.warn("[Solr] standalone delete id='{}' from '{}' failed: {}",
                                id, indexName, e.getMessage());
                        return false;
                    }
                }).orElse(false);
    }

    @Override
    public boolean deIndexStandaloneByField(TurSEInstance seInstance, String indexName,
            String fieldName, String fieldValue) {
        return turSolrInstanceProcess.initSolrInstance(effective(seInstance), indexName)
                .map(instance -> {
                    try {
                        // Field value is quoted so multi-token values
                        // (e.g. file paths with spaces) get matched as
                        // a phrase, not OR'd across tokens.
                        instance.getUpdateClient().deleteByQuery(instance.getCore(),
                                fieldName + ":\"" + fieldValue + "\"", turSolr.getCommitWithin());
                        return true;
                    } catch (Exception e) {
                        log.warn("[Solr] standalone delete-by-field {}='{}' on '{}' failed: {}",
                                fieldName, fieldValue, indexName, e.getMessage());
                        return false;
                    }
                }).orElse(false);
    }

    @Override
    public boolean commitStandalone(TurSEInstance seInstance, String indexName) {
        return turSolrInstanceProcess.initSolrInstance(effective(seInstance), indexName)
                .map(turSolr::commit).orElse(false);
    }

    @Override
    public List<com.viglet.turing.searchengine.TurSEStandaloneHit> retrieveStandalone(
            TurSEInstance seInstance, String indexName, String query, int topK) {
        if (query == null || query.isBlank() || topK < 1) {
            return List.of();
        }
        return turSolrInstanceProcess.initSolrInstance(effective(seInstance), indexName)
                .map(instance -> {
                    try {
                        SolrQuery solrQuery = new SolrQuery();
                        // edismax on the canonical text field. Escaping
                        // the raw user input so a stray colon / paren
                        // doesn't blow up the parser — admins of the
                        // ingest side never get to inject syntax here.
                        solrQuery.setQuery("content:(" + escapeSolr(query) + ")");
                        solrQuery.setRows(topK);
                        // Asking for the chunk fields explicitly avoids
                        // shipping the embedding vector (if anyone ever
                        // adds one to the BM25 core by mistake) and keeps
                        // the response small.
                        solrQuery.setFields("id", "content", ASSET_ID, CHUNK_INDEX,
                                SOURCE_FILE, SCORE);

                        var response = instance.getSolrClient().query(solrQuery);
                        org.apache.solr.common.SolrDocumentList docs = response.getResults();
                        if (docs == null || docs.isEmpty()) {
                            return java.util.List.<com.viglet.turing.searchengine.TurSEStandaloneHit>of();
                        }
                        java.util.List<com.viglet.turing.searchengine.TurSEStandaloneHit> hits =
                                new java.util.ArrayList<>(docs.size());
                        for (org.apache.solr.common.SolrDocument doc : docs) {
                            String id = String.valueOf(doc.getFirstValue("id"));
                            Object contentVal = doc.getFirstValue("content");
                            String content = contentVal == null ? "" : contentVal.toString();
                            Object scoreVal = doc.getFirstValue(SCORE);
                            double score = scoreVal instanceof Number n ? n.doubleValue() : 0.0;
                            Map<String, Object> metadata = new java.util.LinkedHashMap<>();
                            putIfPresent(metadata, ASSET_ID, doc.getFirstValue(ASSET_ID));
                            putIfPresent(metadata, CHUNK_INDEX, doc.getFirstValue(CHUNK_INDEX));
                            putIfPresent(metadata, SOURCE_FILE, doc.getFirstValue(SOURCE_FILE));
                            hits.add(new com.viglet.turing.searchengine.TurSEStandaloneHit(
                                    id, content, metadata, score));
                        }
                        return hits;
                    } catch (Exception e) {
                        log.warn("[Solr] standalone retrieve '{}' query='{}' failed: {}",
                                indexName, query, e.getMessage());
                        return java.util.List.<com.viglet.turing.searchengine.TurSEStandaloneHit>of();
                    }
                }).orElse(List.of());
    }

    /**
     * Escapes Solr's classic-parser special characters in a free-text
     * query so admin input doesn't have to know Lucene syntax.
     */
    private static String escapeSolr(String query) {
        return query.replaceAll("([\\\\+\\-!\\(\\)\\{\\}\\[\\]\\^\"~\\*\\?:/])", "\\\\$1");
    }

    /**
     * T1039 / §CVI.4 — escapes a value that must reach Solr as <b>one term</b>: a
     * document id, or a range bound.
     *
     * <p>{@link #escapeSolr} deliberately leaves whitespace alone, because it also
     * escapes free text ({@code title:(two words)}) where a space is the operator
     * separating terms. A single term is the opposite case: an unescaped space
     * ends it. {@code id:{my doc TO *]} is not a range Solr can read, and the
     * rejection comes back through {@code executeSolrQuery} as an empty result —
     * which a cursor sweep reads as "fully enumerated", silently truncating an
     * export and making the T1029 audit blame the source for what it never read.
     *
     * <p>Escaping the space rather than quoting the value keeps this composable
     * with the specials above: inside quotes their backslashes would themselves
     * need different treatment.
     *
     * @since 2026.3.4
     */
    static String solrQuotedTerm(String term) {
        return "\"" + term.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    /**
     * T1039 / §CVI.4 — the keyset cursor's filter query: ids strictly greater than
     * {@code afterId}. Package-visible so the exact string is asserted directly;
     * a malformed bound here does not fail loudly, it ends the sweep.
     */
    static String idAfterFilterQuery(String afterId) {
        return TurSNFieldName.ID + ":{" + solrQuotedTerm(afterId) + " TO *]";
    }

    /**
     * T28 / §III.5 — Solr {@code MoreLikeThis} backend for
     * {@code TurSeMltIntentClassifier}. Targets the {@code /mlt} request
     * handler with {@code stream.body=<text>}; Solr 9 disables the
     * stream-body parameter by default for security, so admins enabling
     * the analytics intent path on Solr must opt in via
     * {@code solrconfig.xml}'s {@code <requestParsers enableStreamBody="true"/>}.
     *
     * <p>Falls back to a regular BM25 search against {@code field} when
     * the {@code /mlt} handler returns an empty result OR throws — keeps
     * the analytics classifier alive on installs that haven't enabled
     * stream-body yet (short transcripts still get a reasonable match
     * through plain BM25 over the samples field).
     */
    @Override
    public List<com.viglet.turing.searchengine.TurSEStandaloneHit> moreLikeThisStandalone(
            TurSEInstance seInstance, String indexName, String field, String text, int topK) {
        if (text == null || text.isBlank() || topK < 1) {
            return List.of();
        }
        return turSolrInstanceProcess.initSolrInstance(effective(seInstance), indexName)
                .map(instance -> {
                    List<com.viglet.turing.searchengine.TurSEStandaloneHit> mltHits =
                            tryMltHandler(instance, field, text, topK);
                    if (!mltHits.isEmpty()) {
                        return mltHits;
                    }
                    return tryBm25Fallback(instance, indexName, field, text, topK);
                }).orElse(List.of());
    }

    private List<com.viglet.turing.searchengine.TurSEStandaloneHit> tryMltHandler(
            com.viglet.turing.searchengine.solr.TurSolrInstance instance, String field, String text, int topK) {
        try {
            SolrQuery solrQuery = new SolrQuery();
            // `qt` routes to the named request handler. `setRequestHandler`
            // would do the same but was deprecated in SolrJ 9.
            solrQuery.set("qt", "/mlt");
            solrQuery.set("stream.body", text);
            solrQuery.set("mlt.fl", field);
            solrQuery.set("mlt.mintf", "1");
            solrQuery.set("mlt.mindf", "1");
            solrQuery.set("mlt.minwl", "3");
            solrQuery.set("mlt.maxqt", "40");
            solrQuery.setFields("id", LABEL, SCORE);
            solrQuery.setRows(topK);
            var response = instance.getSolrClient().query(solrQuery);
            return collectMltHits(response.getResults());
        } catch (Exception e) {
            log.debug("[Solr] /mlt handler unavailable ('{}') — falling back to BM25",
                    e.getMessage());
            return List.of();
        }
    }

    private List<com.viglet.turing.searchengine.TurSEStandaloneHit> tryBm25Fallback(
            com.viglet.turing.searchengine.solr.TurSolrInstance instance, String indexName, String field,
            String text, int topK) {
        try {
            SolrQuery query = new SolrQuery();
            query.setQuery(field + ":(" + escapeSolr(text) + ")");
            query.setFields("id", LABEL, SCORE);
            query.setRows(topK);
            var response = instance.getSolrClient().query(query);
            return collectMltHits(response.getResults());
        } catch (Exception e) {
            log.warn("[Solr] MLT BM25 fallback on '{}' failed: {}", indexName, e.getMessage());
            return List.of();
        }
    }

    private static List<com.viglet.turing.searchengine.TurSEStandaloneHit> collectMltHits(
            org.apache.solr.common.SolrDocumentList docs) {
        if (docs == null || docs.isEmpty()) {
            return List.of();
        }
        List<com.viglet.turing.searchengine.TurSEStandaloneHit> hits = new ArrayList<>(docs.size());
        for (org.apache.solr.common.SolrDocument doc : docs) {
            Object labelVal = doc.getFirstValue(LABEL);
            String label = labelVal == null ? String.valueOf(doc.getFirstValue("id")) : labelVal.toString();
            Object scoreVal = doc.getFirstValue(SCORE);
            double score = scoreVal instanceof Number n ? n.doubleValue() : 0.0;
            // The classifier rendering treats the hit "id" as the label.
            // Catalog rows are one per label so this round-trip is lossless.
            hits.add(new com.viglet.turing.searchengine.TurSEStandaloneHit(
                    label, "", java.util.Map.of(), score));
        }
        return hits;
    }

    private static void putIfPresent(Map<String, Object> map, String key, Object value) {
        if (value != null) {
            map.put(key, value);
        }
    }

    // ---- Similar documents (T384) ----------------------------------------

    /** Standard fields fetched for similar-document hydration / seed content. */
    private static final List<String> SIMILAR_FIELDS = List.of(
            TurSNFieldName.ID, TurSNFieldName.TITLE, TurSNFieldName.TYPE, TurSNFieldName.URL,
            TurSNFieldName.ABSTRACT, TurSNFieldName.TEXT);
    /** Fields MLT scores against when finding similar documents. */
    private static final String SIMILAR_MLT_FIELDS = String.join(",",
            TurSNFieldName.TITLE, TurSNFieldName.ABSTRACT, TurSNFieldName.TEXT);
    /** Cap the seed text fed to the BM25 fallback so a huge document can't blow up the query. */
    private static final int SIMILAR_MAX_SEED_CHARS = 1_000;

    @Override
    public List<TurSESimilarResult> getSimilarDocuments(TurSESiteLocale siteLocale, String id, int rows) {
        return getSimilarDocuments(siteLocale, id, rows, null);
    }

    /**
     * T1133 / T1132 — the constraints (filters and partition) are {@code fq}s on
     * both the MLT handler and the BM25 fallback.
     */
    @Override
    public List<TurSESimilarResult> getSimilarDocuments(TurSESiteLocale siteLocale, String id, int rows,
            com.viglet.turing.commons.se.TurSEParameters constraints) {
        if (id == null || id.isBlank() || rows < 1) {
            return List.of();
        }
        TurSESite site = siteLocale == null ? null : siteLocale.site();
        return turSolrInstanceProcess.initSolrInstance(siteLocale)
                .map(instance -> {
                    List<TurSESimilarResult> mltHits = trySimilarMltHandler(instance, id, rows, constraints, site);
                    if (!mltHits.isEmpty()) {
                        return mltHits;
                    }
                    return trySimilarBm25Fallback(instance, id, rows, constraints, site);
                })
                .orElse(List.of());
    }

    /** Solr {@code /mlt} handler keyed by {@code id:<id>} — the proper MoreLikeThis path. */
    private List<TurSESimilarResult> trySimilarMltHandler(
            com.viglet.turing.searchengine.solr.TurSolrInstance instance, String id, int rows,
            com.viglet.turing.commons.se.TurSEParameters constraints, TurSESite site) {
        try {
            SolrQuery query = new SolrQuery();
            turSolr.prepareConstraints(constraints, query, site == null ? null : site.name());
            query.set("qt", "/mlt");
            query.setQuery(TurSNFieldName.ID + ":" + solrQuotedTerm(id));
            query.set("mlt.fl", SIMILAR_MLT_FIELDS);
            query.set("mlt.mintf", "1");
            query.set("mlt.mindf", "1");
            query.set("mlt.minwl", "3");
            query.set("mlt.maxqt", "40");
            query.setFields(similarFields(site));
            query.setRows(rows + 1);
            return TurSolr.executeSolrQuery(instance, query)
                    .map(response -> toSimilarResults(response.getResults(), id, rows, site))
                    .orElse(List.of());
        } catch (Exception e) {
            log.debug("[Solr] /mlt similar handler unavailable ('{}') — falling back to BM25",
                    e.getMessage());
            return List.of();
        }
    }

    /** When the {@code /mlt} handler isn't reachable, emulate MLT with a BM25 disjunction over the seed text. */
    private List<TurSESimilarResult> trySimilarBm25Fallback(
            com.viglet.turing.searchengine.solr.TurSolrInstance instance, String id, int rows,
            com.viglet.turing.commons.se.TurSEParameters constraints, TurSESite site) {
        List<Map<String, Object>> seed = fetchByIds(instance, List.of(id));
        if (seed.isEmpty()) {
            return List.of();
        }
        String text = similarityText(seed.get(0));
        if (text.isBlank()) {
            return List.of();
        }
        try {
            String escaped = escapeSolr(text);
            String q = "%s:(%s) OR %s:(%s) OR %s:(%s)".formatted(
                    TurSNFieldName.TITLE, escaped, TurSNFieldName.ABSTRACT, escaped,
                    TurSNFieldName.TEXT, escaped);
            SolrQuery query = new SolrQuery().setQuery(q);
            turSolr.prepareConstraints(constraints, query, site == null ? null : site.name());
            query.setFields(similarFields(site));
            query.setRows(rows + 1);
            return TurSolr.executeSolrQuery(instance, query)
                    .map(response -> toSimilarResults(response.getResults(), id, rows, site))
                    .orElse(List.of());
        } catch (Exception e) {
            log.warn("[Solr] similar BM25 fallback for id '{}' failed: {}", id, e.getMessage());
            return List.of();
        }
    }

    @Override
    public List<Map<String, Object>> getDocumentsByIds(TurSESiteLocale siteLocale, List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return turSolrInstanceProcess.initSolrInstance(siteLocale)
                .map(instance -> fetchByIds(instance, ids))
                .orElse(List.of());
    }

    @Override
    public List<Map<String, Object>> getStoredDocumentsByIds(TurSESiteLocale siteLocale, List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return turSolrInstanceProcess.initSolrInstance(siteLocale)
                .map(instance -> fetchStoredByIds(instance, ids))
                .orElse(List.of());
    }

    /** T1077 — every stored field of {@code ids} ({@code fl=*}), preserving input order. */
    private List<Map<String, Object>> fetchStoredByIds(com.viglet.turing.searchengine.solr.TurSolrInstance instance,
            List<String> ids) {
        String q = ids.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(s -> TurSNFieldName.ID + ":" + solrQuotedTerm(s))
                .collect(java.util.stream.Collectors.joining(" OR "));
        if (q.isEmpty()) {
            return List.of();
        }
        SolrQuery query = new SolrQuery().setQuery(q).setRows(ids.size()).setFields("*");
        return TurSolr.executeSolrQuery(instance, query)
                .map(response -> {
                    Map<String, Map<String, Object>> byId = new HashMap<>();
                    for (org.apache.solr.common.SolrDocument doc : response.getResults()) {
                        Map<String, Object> fields = new java.util.LinkedHashMap<>();
                        doc.getFieldNames().stream()
                                .filter(name -> !name.startsWith("_"))
                                .forEach(name -> fields.put(name, doc.getFieldValue(name)));
                        Object docId = fields.get(TurSNFieldName.ID);
                        if (docId != null) {
                            byId.put(docId.toString(), fields);
                        }
                    }
                    return orderByIds(byId, ids);
                })
                .orElse(List.of());
    }

    /** Fetches the standard fields for {@code ids}, preserving input order. */
    private List<Map<String, Object>> fetchByIds(com.viglet.turing.searchengine.solr.TurSolrInstance instance,
            List<String> ids) {
        String q = ids.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(s -> TurSNFieldName.ID + ":" + solrQuotedTerm(s))
                .collect(java.util.stream.Collectors.joining(" OR "));
        if (q.isEmpty()) {
            return List.of();
        }
        SolrQuery query = new SolrQuery().setQuery(q).setRows(ids.size());
        query.setFields(SIMILAR_FIELDS.toArray(new String[0]));
        return TurSolr.executeSolrQuery(instance, query)
                .map(response -> orderByIds(indexSimilarDocs(response), ids))
                .orElse(List.of());
    }

    /** Indexes the response docs by id, projecting only the SIMILAR_FIELDS (first value of multis). */
    private Map<String, Map<String, Object>> indexSimilarDocs(
            org.apache.solr.client.solrj.response.QueryResponse response) {
        Map<String, Map<String, Object>> byId = new HashMap<>();
        for (org.apache.solr.common.SolrDocument doc : response.getResults()) {
            Map<String, Object> fields = extractSimilarFields(doc);
            Object docId = fields.get(TurSNFieldName.ID);
            if (docId != null) {
                byId.put(docId.toString(), fields);
            }
        }
        return byId;
    }

    private Map<String, Object> extractSimilarFields(org.apache.solr.common.SolrDocument doc) {
        Map<String, Object> fields = new java.util.LinkedHashMap<>();
        for (String field : SIMILAR_FIELDS) {
            Object value = doc.getFieldValue(field);
            if (value instanceof java.util.Collection<?> col) {
                value = col.isEmpty() ? null : col.iterator().next();
            }
            if (value != null) {
                fields.put(field, value);
            }
        }
        return fields;
    }

    /** Re-orders the indexed docs to match the requested id order, dropping misses. */
    private List<Map<String, Object>> orderByIds(Map<String, Map<String, Object>> byId,
            List<String> ids) {
        List<Map<String, Object>> ordered = new ArrayList<>();
        for (String wanted : ids) {
            Map<String, Object> fields = byId.get(wanted);
            if (fields != null) {
                ordered.add(fields);
            }
        }
        return ordered;
    }

    /** Builds the seed text (title + abstract + text) used by the BM25 fallback / vector path. */
    private static String similarityText(Map<String, Object> fields) {
        StringBuilder sb = new StringBuilder();
        for (String field : List.of(TurSNFieldName.TITLE, TurSNFieldName.ABSTRACT,
                TurSNFieldName.TEXT)) {
            Object value = fields.get(field);
            if (value != null) {
                String text = value.toString().trim();
                if (!text.isEmpty()) {
                    if (!sb.isEmpty()) {
                        sb.append(' ');
                    }
                    sb.append(text);
                }
            }
        }
        String text = sb.toString().trim();
        return text.length() > SIMILAR_MAX_SEED_CHARS
                ? text.substring(0, SIMILAR_MAX_SEED_CHARS)
                : text;
    }

    /** T1409 — what a similar document is read with: its card's fields, image and summary included. */
    private static String[] similarFields(TurSESite site) {
        TurSESite fields = site == null ? new TurSESite(null, null, null) : site;
        return new String[] { TurSNFieldName.ID, TurSNFieldName.TITLE, TurSNFieldName.TYPE,
                TurSNFieldName.URL, fields.imageFieldOrDefault(), fields.descriptionFieldOrDefault() };
    }

    static List<TurSESimilarResult> toSimilarResults(
            org.apache.solr.common.SolrDocumentList docs, String excludeId, int rows, TurSESite site) {
        if (docs == null || docs.isEmpty()) {
            return List.of();
        }
        List<TurSESimilarResult> results = new ArrayList<>();
        for (org.apache.solr.common.SolrDocument doc : docs) {
            String docId = firstString(doc, TurSNFieldName.ID);
            if (docId != null && !docId.equals(excludeId)) {
                results.add(TurSESite.withCard(site, TurSESimilarResult.builder()
                        .id(docId)
                        .title(firstString(doc, TurSNFieldName.TITLE))
                        .type(firstString(doc, TurSNFieldName.TYPE))
                        .url(firstString(doc, TurSNFieldName.URL)), field -> firstString(doc, field))
                        .build());
                if (results.size() >= rows) {
                    break;
                }
            }
        }
        return results;
    }

    private static String firstString(org.apache.solr.common.SolrDocument doc, String field) {
        Object value = doc.getFirstValue(field);
        return value == null ? null : value.toString();
    }

    // ---- Content retrieval ------------------------------------------------

    private static final java.util.Set<String> ALWAYS_EXPORT_FIELDS = java.util.Set.of("id", "type");

    @Override
    public List<Map<String, Object>> retrieveDocumentPage(TurSESiteLocale turSNSiteLocale,
            Map<String, ?> siteFieldMap, int start, int rows) {
        return turSolrInstanceProcess.initSolrInstance(turSNSiteLocale)
                .map(instance -> {
                    SolrQuery query = new SolrQuery()
                            .setQuery("*:*")
                            .setStart(start)
                            .setRows(rows)
                            .addSort("id", SolrQuery.ORDER.asc);
                    return TurSolr.executeSolrQuery(instance, query)
                            .map(response -> {
                                List<Map<String, Object>> docs = new ArrayList<>();
                                for (var doc : response.getResults()) {
                                    docs.add(extractExportFields(doc, siteFieldMap));
                                }
                                return docs;
                            })
                            .orElse(List.of());
                })
                .orElse(List.of());
    }

    @Override
    public boolean supportsCursorPaging() {
        return true;
    }

    @Override
    public List<Map<String, Object>> retrieveDocumentPageAfter(TurSESiteLocale turSNSiteLocale,
            Map<String, ?> siteFieldMap, String afterId, int rows) {
        return turSolrInstanceProcess.initSolrInstance(turSNSiteLocale)
                .map(instance -> {
                    SolrQuery query = new SolrQuery()
                            .setQuery("*:*")
                            .setRows(rows)
                            .addSort(TurSNFieldName.ID, SolrQuery.ORDER.asc);
                    if (afterId != null && !afterId.isBlank()) {
                        query.addFilterQuery(
                                idAfterFilterQuery(afterId));
                    }
                    return TurSolr.executeSolrQuery(instance, query)
                            .map(response -> {
                                List<Map<String, Object>> docs = new ArrayList<>();
                                for (var doc : response.getResults()) {
                                    docs.add(extractExportFields(doc, siteFieldMap));
                                }
                                return docs;
                            })
                            .orElse(List.<Map<String, Object>>of());
                })
                .orElse(List.of());
    }

    /** Projects one Solr doc into the requested export fields (id/type always), collapsing single-value multis. */
    private Map<String, Object> extractExportFields(org.apache.solr.common.SolrDocument doc,
            Map<String, ?> siteFieldMap) {
        Map<String, Object> fields = new HashMap<>();
        for (String fieldName : doc.getFieldNames()) {
            if (!ALWAYS_EXPORT_FIELDS.contains(fieldName)
                    && !siteFieldMap.containsKey(fieldName)) {
                continue;
            }
            Object value = doc.getFieldValue(fieldName);
            boolean isMultiValued = isFieldMultiValued(siteFieldMap, fieldName);
            if (!isMultiValued && value instanceof java.util.Collection<?> col) {
                value = col.isEmpty() ? null : col.iterator().next();
            }
            if (value != null) {
                fields.put(fieldName, value);
            }
        }
        return fields;
    }

    private static boolean isFieldMultiValued(Map<String, ?> siteFieldMap, String fieldName) {
        Object field = siteFieldMap.get(fieldName);
        if (field instanceof com.viglet.turing.searchengine.spi.TurSEIndexField f) {
            return f.multiValued();
        }
        return false;
    }

    // ---- Index inventory (T1029 / §XX.16) ---------------------------------

    @Override
    public com.viglet.turing.searchengine.TurSEInventoryPage retrieveInventoryPage(
            TurSESiteLocale turSNSiteLocale, String sourceApp, String after, int rows) {
        return turSolrInstanceProcess.initSolrInstance(turSNSiteLocale)
                .map(instance -> {
                    SolrQuery query = new SolrQuery()
                            .setQuery("*:*")
                            .setRows(rows)
                            .addSort(TurSNFieldName.ID, SolrQuery.ORDER.asc);
                    query.setFields(inventoryFields());
                    if (sourceApp != null && !sourceApp.isBlank()) {
                        query.addFilterQuery(
                                TurSNFieldName.SOURCE_APPS + ":" + solrQuotedTerm(sourceApp));
                    }
                    if (after != null && !after.isBlank()) {
                        // Exclusive lower bound: the keyset cursor, so the engine
                        // never pays for the pages already read.
                        query.addFilterQuery(
                                idAfterFilterQuery(after));
                    }
                    return TurSolr.executeSolrQuery(instance, query)
                            .map(TurSolrSearchEnginePlugin::toInventoryPage)
                            .orElseGet(com.viglet.turing.searchengine.TurSEInventoryPage::empty);
                })
                .orElseGet(com.viglet.turing.searchengine.TurSEInventoryPage::unsupported);
    }

    private static String[] inventoryFields() {
        List<String> fields = new ArrayList<>(
                List.of(TurSNFieldName.ID, TurSNFieldName.TYPE, TurSNFieldName.CHECKSUM));
        fields.addAll(com.viglet.turing.searchengine.TurSEInventoryEntry.VERSION_FIELDS);
        return fields.toArray(new String[0]);
    }

    private static com.viglet.turing.searchengine.TurSEInventoryPage toInventoryPage(
            org.apache.solr.client.solrj.response.QueryResponse response) {
        var docs = response.getResults();
        if (docs == null) {
            return com.viglet.turing.searchengine.TurSEInventoryPage.empty();
        }
        List<com.viglet.turing.searchengine.TurSEInventoryEntry> entries = new ArrayList<>();
        for (org.apache.solr.common.SolrDocument doc : docs) {
            String id = firstString(doc, TurSNFieldName.ID);
            if (id == null || id.isBlank()) {
                continue;
            }
            Map<String, Object> fields = new HashMap<>();
            for (String name : doc.getFieldNames()) {
                fields.put(name, doc.getFieldValue(name));
            }
            entries.add(com.viglet.turing.searchengine.TurSEInventoryEntry.from(id, fields));
        }
        return com.viglet.turing.searchengine.TurSEInventoryPage.of(entries, docs.getNumFound());
    }

    // ---- Monitoring ------------------------------------------------------

    @Override
    public long getDocumentTotal(TurSESiteLocale turSNSiteLocale) {
        return turSolrInstanceProcess.initSolrInstance(turSNSiteLocale)
                .map(turSolr::getDocumentTotal).orElse(0L);
    }

    @Override
    public long getDocumentCountWithField(TurSESiteLocale turSNSiteLocale, String fieldName) {
        return turSolrInstanceProcess.initSolrInstance(turSNSiteLocale)
                .map(instance -> turSolr.getDocumentTotalWithField(instance, fieldName))
                .orElse(-1L);
    }

    @Override
    public long getDocumentCountWithFieldBelow(TurSESiteLocale turSNSiteLocale, String fieldName,
            int threshold) {
        return turSolrInstanceProcess.initSolrInstance(turSNSiteLocale)
                .map(instance -> turSolr.getDocumentTotalWithFieldBelow(instance, fieldName, threshold))
                .orElse(-1L);
    }

    // ---- Copy field ------------------------------------------------------

    @Override
    public void createCopyField(TurSEInstance seInstance, String indexName, String fieldName,
            TurSEFieldType fieldType, boolean multiValued) {
        seInstance = effective(seInstance);
        if (TurSolrUtils.isCreateCopyFieldByCore(seInstance, indexName, fieldName, fieldType)) {
            TurSolrUtils.createCopyFieldByCore(seInstance, indexName, fieldName, multiValued);
        }
    }

    // ---- System info -----------------------------------------------------

    @Override
    public Map<String, String> getSystemInfo(TurSEInstance seInstance) {
        seInstance = effective(seInstance);
        var info = new java.util.LinkedHashMap<String, String>();
        info.put("engine", "Apache Solr");
        try {
            String solrUrl = getSolrUrl(seInstance);
            var request = java.net.http.HttpRequest.newBuilder()
                    .uri(URI.create(solrUrl + "/solr/admin/info/system"))
                    .GET().build();
            var response = java.net.http.HttpClient.newHttpClient()
                    .send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
            String json = response.body();
            if (json != null) {
                var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
                var root = mapper.readTree(json);
                var lucene = root.path("lucene");
                if (!lucene.isMissingNode()) {
                    info.put(VERSION_KEY, lucene.path("solr-spec-version").asText(""));
                    info.put("luceneVersion", lucene.path("lucene-spec-version").asText(""));
                }
                var system = root.path("system");
                if (!system.isMissingNode()) {
                    info.put("os", system.path("name").asText("") + " "
                            + system.path(VERSION_KEY).asText(""));
                }
                var jvm = root.path("jvm");
                if (!jvm.isMissingNode()) {
                    info.put("javaVersion", jvm.path(VERSION_KEY).asText(""));
                    info.put("jvmMemory", jvm.path("memory").path("raw").path("used").asText(""));
                }
            }
            info.put(STATUS, "UP");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Failed to retrieve Solr system info: {}", e.getMessage());
            info.put(STATUS, "DOWN");
            info.put("error", e.getMessage());
        } catch (Exception e) {
            log.warn("Failed to retrieve Solr system info: {}", e.getMessage());
            info.put(STATUS, "DOWN");
            info.put("error", e.getMessage());
        }
        return info;
    }

    // ---- Autocomplete -----------------------------------------------------

    @Override
    public List<String> autoComplete(String siteName, String term, Locale locale, long rows) {
        return turSolrInstanceProcess.initSolrInstance(siteName, locale)
                .map(instance -> {
                    try {
                        var response = turSolr.autoComplete(instance, term);
                        if (response != null && response.getSuggestions() != null
                                && !response.getSuggestions().isEmpty()) {
                            return response.getSuggestions().getFirst().getAlternatives();
                        }
                    } catch (Exception e) {
                        log.error("Solr autocomplete error: {}", e.getMessage(), e);
                    }
                    return List.<String>of();
                }).orElse(List.of());
    }

    // ---- Spell check (T686 / §XLI.2, Block AR) ---------------------------

    @Override
    public com.viglet.turing.commons.se.result.spellcheck.TurSESpellCheckResult spellCheck(
            String siteName, String term, Locale locale) {
        return turSolrInstanceProcess.initSolrInstance(siteName, locale)
                .map(instance -> turSolr.spellCheckTerm(instance, term))
                .orElseGet(com.viglet.turing.commons.se.result.spellcheck.TurSESpellCheckResult::new);
    }

    // ---- Stop words and document lookup (T1310) ---------------------------

    @Override
    public List<String> stopWords(TurSESite turSNSite, Locale locale) {
        return turSolrInstanceProcess.initSolrInstance(turSNSite.name(), locale)
                .map(new TurSEStopWord(resourceLoader)::getStopWords)
                .orElse(List.of());
    }

    @Override
    public Optional<com.viglet.turing.searchengine.result.TurSEResult> findById(
            TurSNSiteSearchContext context, TurSESite turSNSite, String id) {
        return turSolrInstanceProcess.initSolrInstance(context.getSiteName(), context.getLocale())
                .map(instance -> turSolr.findById(instance, turSNSite == null ? null : turSNSite.name(), id, context));
    }

    @Override
    public List<Map<String, Object>> findByFieldValues(TurSESite turSNSite, Locale locale,
            Map<String, Object> fieldValues) {
        return turSolrInstanceProcess.initSolrInstance(turSNSite.name(), locale)
                .map(instance -> turSolr.solrResultAnd(instance, fieldValues).stream()
                        .map(document -> TurSolrUtils.createTurSEResultFromDocument(document)
                                .getFields())
                        .toList())
                .orElse(List.of());
    }

    @Override
    public boolean supportsFindByFieldValues() {
        return true;
    }

    @Override
    public Optional<String> nativeJsonQuery(TurSESite turSNSite, Locale locale, String json) {
        return turSolrInstanceProcess.initSolrInstance(turSNSite.name(), locale)
                .map(instance -> turSolr.dslQuery(instance, json));
    }

    // ---- Helpers ---------------------------------------------------------

    /**
     * Whether the instance's indexes are SolrCloud collections: the global
     * {@code turing.solr.cloud}, or (T1247) an endpoint on a ZooKeeper ensemble.
     */
    private boolean isCloud(TurSEInstance seInstance) {
        return turConfigProperties.getSolr().isCloud()
                || (seInstance != null && TurSolrEndpoints.isZooKeeper(seInstance.getEndpointUrl()));
    }

    /** T1247b — every node a core lives on: both sides of a split endpoint, else {@code solrUrl}. */
    private static List<String> coreRoots(TurSEInstance seInstance, String solrUrl) {
        List<String> roots = TurSolrEndpoints.adminRoots(seInstance.getEndpointUrl());
        return roots.size() > 1 ? roots : java.util.Collections.singletonList(solrUrl);
    }

    private static String getSolrUrl(TurSEInstance seInstance) {
        // T1247 — a node list sends its admin calls to the first node.
        return TurSolrEndpoints.adminRoot(seInstance.getEndpointUrl());
    }
}

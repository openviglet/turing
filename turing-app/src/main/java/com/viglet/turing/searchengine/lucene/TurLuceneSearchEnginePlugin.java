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
package com.viglet.turing.searchengine.lucene;

import com.viglet.turing.searchengine.TurSEFlags;
import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.commons.se.result.spellcheck.TurSESpellCheckResult;
import com.viglet.turing.commons.se.similar.TurSESimilarResult;
import com.viglet.turing.commons.sn.field.TurSNFieldName;
import com.viglet.turing.commons.sn.search.TurSNSiteSearchContext;
import com.viglet.turing.searchengine.persistence.model.TurSEInstance;
import com.viglet.turing.searchengine.spi.TurSESite;
import com.viglet.turing.searchengine.spi.TurSESiteLocale;
import com.viglet.turing.searchengine.spi.TurSESiteSearchConfig;
import com.viglet.turing.searchengine.TurSearchEnginePlugin;
import com.viglet.turing.searchengine.TurSESynonymApplyResult;
import com.viglet.turing.searchengine.TurSESynonymRule;
import com.viglet.turing.searchengine.TurSpellCheckGuard;
import com.viglet.turing.searchengine.result.TurSEResult;
import com.viglet.turing.searchengine.result.TurSEResults;
import com.viglet.turing.searchengine.TurSECoreInfo;
import lombok.extern.slf4j.Slf4j;
import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.document.Document;
import org.apache.lucene.index.IndexReader;
import org.apache.lucene.index.Term;
import org.apache.lucene.queries.mlt.MoreLikeThis;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.search.spell.DirectSpellChecker;
import org.apache.lucene.search.spell.SuggestMode;
import org.apache.lucene.search.spell.SuggestWord;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Lucene implementation of {@link TurSearchEnginePlugin}.
 *
 * @author Alexandre Oliveira
 * @since 2026.1
 */
@Slf4j
@Component
public class TurLuceneSearchEnginePlugin implements TurSearchEnginePlugin {

    private final TurLucene turLucene;
    private final TurLuceneInstanceProcess turLuceneInstanceProcess;
    private final TurLuceneQueryBuilder turLuceneQueryBuilder;
    private final TurSESiteSearchConfig siteSearchConfig;
    private final com.viglet.turing.searchengine.lucene.TurLuceneStorageSync storageSync;
    private final TurLuceneSynonymRegistry synonymRegistry;

    public TurLuceneSearchEnginePlugin(TurLucene turLucene,
            TurLuceneInstanceProcess turLuceneInstanceProcess,
            TurLuceneQueryBuilder turLuceneQueryBuilder,
            TurSESiteSearchConfig siteSearchConfig,
            com.viglet.turing.searchengine.lucene.TurLuceneStorageSync storageSync,
            TurLuceneSynonymRegistry synonymRegistry) {
        this.turLucene = turLucene;
        this.turLuceneInstanceProcess = turLuceneInstanceProcess;
        this.turLuceneQueryBuilder = turLuceneQueryBuilder;
        this.siteSearchConfig = siteSearchConfig;
        this.storageSync = storageSync;
        this.synonymRegistry = synonymRegistry;
    }

    @Override
    public Optional<TurSEResults> retrieveSearchResults(TurSNSiteSearchContext context) {
        return turLuceneInstanceProcess
                .initLuceneInstance(context.getSiteName(), context.getLocale())
                .flatMap(instance -> turLucene.retrieveLuceneFromSN(instance, context)
                        .map(results -> withSpellCheck(results, instance, context))
                        .map(results -> withMoreLikeThis(results, instance, context)));
    }

    /**
     * Populates the query-level "Related" (MoreLikeThis) block on the search
     * results, mirroring the Solr main-search path
     * ({@code TurSolrResultProcessor#setMLT}). Without this the Lucene engine
     * always returned an empty {@code similarResults}, so the search-widget
     * "Related" panel never rendered for Lucene-backed sites (e.g. WKND on
     * turing-demo) while it worked on Solr-backed sites.
     *
     * <p>Gated exactly like Solr: the site must have MoreLikeThis enabled
     * ({@code site.getMlt()}) and at least one enabled MLT field configured.
     * For each result document (capped) it seeds a Lucene {@link MoreLikeThis}
     * query and merges the hits, de-duplicated and excluding documents already
     * present in the result set. Reuses the {@link TurLuceneInstance} already
     * open for the search. Fail-open: any error leaves the results untouched.
     */
    private TurSEResults withMoreLikeThis(TurSEResults results, TurLuceneInstance instance,
            TurSNSiteSearchContext context) {
        if (results.getSimilarResults() != null && !results.getSimilarResults().isEmpty()) {
            return results;
        }
        List<TurSEResult> docs = results.getResults();
        if (docs == null || docs.isEmpty()) {
            return results;
        }
        try {
            var site = siteSearchConfig.siteSettings(context.getSiteName()).orElse(null);
            if (site == null || !TurSEFlags.isTrue(site.mlt())) {
                return results;
            }
            List<String> configured = siteSearchConfig.mltFields(site.id());
            if (configured.isEmpty()) {
                return results;
            }
            results.setSimilarResults(collectMoreLikeThis(instance, docs, configured.toArray(new String[0])));
        } catch (Exception e) {
            log.warn("[Lucene] MoreLikeThis enrichment for site '{}' failed: {}",
                    context.getSiteName(), e.getMessage());
        }
        return results;
    }

    /**
     * Runs {@link MoreLikeThis} seeded from each result document (up to
     * {@link #MLT_MAX_SEED_DOCS}) and merges the hits into a single ordered,
     * de-duplicated list, dropping any document already in the result set.
     */
    private List<TurSESimilarResult> collectMoreLikeThis(TurLuceneInstance instance,
            List<TurSEResult> docs, String[] mltFields) {
        List<String> seedIds = docs.stream()
                .map(doc -> asString(doc.getFields().get(TurSNFieldName.ID)))
                .filter(id -> id != null && !id.isBlank())
                .limit(MLT_MAX_SEED_DOCS)
                .toList();
        if (seedIds.isEmpty()) {
            return List.of();
        }
        Set<String> resultIds = docs.stream()
                .map(doc -> asString(doc.getFields().get(TurSNFieldName.ID)))
                .filter(id -> id != null && !id.isBlank())
                .collect(java.util.stream.Collectors.toSet());
        Map<String, TurSESimilarResult> merged = new LinkedHashMap<>();
        for (String seedId : seedIds) {
            Map<String, Collection<Object>> like = seedFields(instance, seedId, mltFields);
            if (like.isEmpty()) {
                continue;
            }
            for (TurSESimilarResult hit : searchSimilarDocuments(instance, like, seedId,
                    MLT_ROWS_PER_SEED, mltFields, null, null)) {
                if (hit.getId() != null && !resultIds.contains(hit.getId())) {
                    merged.putIfAbsent(hit.getId(), hit);
                }
            }
        }
        return new ArrayList<>(merged.values());
    }

    private static String asString(Object value) {
        return value == null ? null : value.toString();
    }

    /**
     * T686 — populates the "did you mean" suggestion on the Lucene search
     * results when the engine didn't already set one, mirroring the Solr main
     * search path (which spell-checks every query in {@code retrieveSolrFromSN}).
     * Reuses the same {@link TurLuceneInstance} already opened for the search so
     * no second core lookup is needed. Fail-open: any error leaves the results
     * untouched.
     */
    private TurSEResults withSpellCheck(TurSEResults results, TurLuceneInstance instance,
            TurSNSiteSearchContext context) {
        if (results.getSpellCheck() != null || context.getTurSEParameters() == null) {
            return results;
        }
        String query = context.getTurSEParameters().getQuery();
        if (query != null && !query.isBlank()) {
            results.setSpellCheck(computeSpellCheck(instance, query));
        }
        return results;
    }

    @Override
    public Optional<TurSEResults> retrieveFacetResults(TurSNSiteSearchContext context, String facetName) {
        return turLuceneInstanceProcess
                .initLuceneInstance(context.getSiteName(), context.getLocale())
                .flatMap(instance -> turLucene.retrieveFacetLuceneFromSN(instance, context, facetName));
    }

    @Override
    public String getPluginType() {
        return "lucene";
    }

    /** T1103 — {@code TurLuceneQueryBuilder} filters on {@code restrictIds}. */
    @Override
    public boolean supportsIdRestriction() {
        return true;
    }

    // ---- Index lifecycle -------------------------------------------------

    @Override
    public void createIndex(TurSEInstance seInstance, TurSESiteLocale siteLocale, String indexName,
            Map<String, TurSEFieldType> fieldTypes) {
        TurLuceneUtils.createCore(seInstance.getEndpointUrl(), indexName);
    }

    @Override
    public void deleteIndex(TurSEInstance seInstance, String indexName) {
        // Close and drop any cached IndexWriter first — otherwise the directory is
        // deleted underneath an open writer, leaving a stale instance whose write.lock
        // is gone (NoSuchFileException -> AlreadyClosedException on the next index call).
        turLuceneInstanceProcess.evict(seInstance.getEndpointUrl(), indexName);
        TurLuceneUtils.deleteCore(seInstance.getEndpointUrl(), indexName);
        if (storageSync != null && storageSync.isEnabled()) {
            storageSync.deleteFromStorage(indexName);
        }
    }

    @Override
    public void clearIndex(TurSEInstance seInstance, String indexName) {
        // Lucene: clear by deleting and recreating the index. Evict the cached writer
        // first so the recreated core is reopened fresh instead of reusing the orphaned
        // writer (see deleteIndex above).
        turLuceneInstanceProcess.evict(seInstance.getEndpointUrl(), indexName);
        TurLuceneUtils.deleteCore(seInstance.getEndpointUrl(), indexName);
        TurLuceneUtils.createCore(seInstance.getEndpointUrl(), indexName);
        if (storageSync != null && storageSync.isEnabled()) {
            storageSync.deleteFromStorage(indexName);
        }
    }

    @Override
    public boolean indexExists(TurSEInstance seInstance, String indexName) {
        return TurLuceneUtils.coreExists(seInstance.getEndpointUrl(), indexName);
    }

    @Override
    public List<TurSECoreInfo> listIndexes(TurSEInstance seInstance) {
        return TurLuceneUtils.listCores(seInstance.getEndpointUrl());
    }

    // ---- Schema management (schema-less -> no-op) ------------------------

    @Override
    public void addOrUpdateField(TurSEInstance seInstance, String indexName, String fieldName,
            TurSEFieldType fieldType, boolean stored, boolean multiValued, boolean isNew) {
        // Lucene is schema-less — field types are tracked in the JPA model only
    }

    @Override
    public void deleteField(TurSEInstance seInstance, String indexName, String fieldName,
            TurSEFieldType fieldType) {
        // Lucene is schema-less — no schema operation needed
    }

    @Override
    public boolean fieldExists(TurSEInstance seInstance, String indexName, String fieldName) {
        return false; // Lucene is schema-less
    }

    // ---- Synonyms (T665 / §XXXIX, Block AP) ------------------------------

    @Override
    public boolean supportsSynonyms() {
        return true;
    }

    /** T1168 — the registry is in-memory, so a restart empties it. */
    @Override
    public boolean synonymsSurviveRestart() {
        return false;
    }

    @Override
    public TurSESynonymApplyResult applySynonyms(TurSEInstance seInstance, String indexName,
            Locale locale, List<TurSESynonymRule> rules) {
        // Embedded, single-JVM: "apply" = swap the query-time SynonymMap the query
        // analyzer consults for this core. No reindex — the next query expands.
        // T1304 — built for the core's language, so a phrase key fires without its stop words.
        TurLuceneSynonymMap built = TurLuceneSynonymMapBuilder.build(rules, locale);
        synonymRegistry.put(indexName, built.map());
        return new TurSESynonymApplyResult(true, built.appliedRules(),
                built.unsupportedTypes(), built.warnings());
    }

    // ---- Document operations ---------------------------------------------

    @Override
    public boolean indexDocument(TurSESite turSNSite, Locale locale, Map<String, Object> attributes) {
        return turLuceneInstanceProcess.initLuceneInstance(turSNSite.name(), locale)
                .map(luceneInstance -> {
                    try {
                        turLucene.indexing(luceneInstance, siteId(turSNSite), attributes);
                        return true;
                    } catch (IllegalArgumentException e) {
                        if (e.getMessage() != null && isSchemaConflict(e.getMessage())) {
                            log.warn("[Lucene] Schema conflict detected ({}). Recreating index and retrying.",
                                    e.getMessage());
                            turLuceneInstanceProcess.resetInstance(luceneInstance.getIndexPath());
                            return turLuceneInstanceProcess
                                    .initLuceneInstance(turSNSite.name(), locale)
                                    .map(fresh -> {
                                        turLucene.indexing(fresh, siteId(turSNSite), attributes);
                                        return true;
                                    }).orElse(false);
                        }
                        log.error("[Lucene] Indexing failed: {}", e.getMessage(), e);
                        return false;
                    } catch (org.apache.lucene.store.AlreadyClosedException e) {
                        // The cached IndexWriter was closed underneath us — typically the core
                        // directory was deleted/recreated (clear/reindex) without evicting the
                        // cache, so write.lock is missing and the writer tragically closed.
                        // Rebuild the instance (preserving any existing index files) and retry
                        // once, so a single stale writer can't keep tripping the circuit breaker.
                        log.warn("[Lucene] IndexWriter closed (stale instance) for core '{}'. "
                                + "Rebuilding and retrying. Cause: {}",
                                luceneInstance.getIndexPath().getFileName(), e.getMessage());
                        return turLuceneInstanceProcess.rebuildInstance(luceneInstance.getIndexPath())
                                .map(fresh -> {
                                    turLucene.indexing(fresh, siteId(turSNSite), attributes);
                                    return true;
                                }).orElse(false);
                    }
                }).orElse(false);
    }

    private static boolean isSchemaConflict(String message) {
        return message.contains("doc values type")
                || message.contains("index options")
                || message.contains("cannot change field");
    }

    /**
     * T804 / §LV.2 — real bulk override for the embedded Lucene engine: pushes the
     * whole batch through one {@code IndexWriter} session with a single trailing
     * {@code commit()} (see {@link com.viglet.turing.searchengine.lucene.TurLuceneDocumentHandler#indexingBatch}),
     * so a catalog-scale import pays one flush rather than one per document. Any
     * failure throws so {@code TurSNProcessQueue} degrades to the per-document
     * path, which carries the schema-conflict / stale-writer self-healing retries.
     *
     * @return the number of documents written to the index
     * @since 2026.3.4
     */
    @Override
    public int indexDocuments(TurSESite turSNSite, Locale locale,
            List<Map<String, Object>> documents) {
        if (documents == null || documents.isEmpty()) {
            return 0;
        }
        return turLuceneInstanceProcess.initLuceneInstance(turSNSite.name(), locale)
                .map(luceneInstance -> turLucene.indexingBatch(luceneInstance, siteId(turSNSite), documents))
                .orElse(0);
    }

    @Override
    public boolean deIndex(TurSESite turSNSite, Locale locale, String id) {
        return turLuceneInstanceProcess.initLuceneInstance(turSNSite.name(), locale)
                .map(luceneInstance -> {
                    turLucene.deIndexing(luceneInstance, id);
                    return true;
                }).orElse(false);
    }

    @Override
    public boolean deIndexByType(TurSESite turSNSite, Locale locale, String type) {
        return turLuceneInstanceProcess.initLuceneInstance(turSNSite.name(), locale)
                .map(luceneInstance -> {
                    turLucene.deIndexingByType(luceneInstance, type);
                    return true;
                }).orElse(false);
    }

    @Override
    public boolean deIndexByFields(TurSESite turSNSite, Locale locale, Map<String, String> fields) {
        return turLuceneInstanceProcess.initLuceneInstance(turSNSite.name(), locale)
                .map(luceneInstance -> {
                    turLucene.deIndexingByFields(luceneInstance, fields);
                    return true;
                }).orElse(false);
    }

    @Override
    public boolean commit(TurSESite turSNSite, Locale locale) {
        // Lucene commits are synchronous — nothing extra needed
        return true;
    }

    // ---- Content export ---------------------------------------------------

    @Override
    public List<Map<String, Object>> retrieveDocumentPage(TurSESiteLocale turSNSiteLocale,
            Map<String, ?> siteFieldMap, int start, int rows) {
        log.info("[Lucene] retrieveDocumentPage locale={} start={} rows={} siteFields={}",
                turSNSiteLocale.language(), start, rows, siteFieldMap.size());
        return turLuceneInstanceProcess.initLuceneInstance(turSNSiteLocale)
                .map(instance -> {
                    try {
                        var searcher = instance.getSearcher();
                        int totalDocs = searcher.getIndexReader().numDocs();
                        log.info("[Lucene] IndexReader numDocs={}", totalDocs);
                        if (totalDocs == 0) {
                            return List.<Map<String, Object>>of();
                        }
                        var topDocs = searcher.search(
                                org.apache.lucene.search.MatchAllDocsQuery.INSTANCE,
                                start + rows);
                        var scoreDocs = topDocs.scoreDocs;
                        log.info("[Lucene] Search returned {} scoreDocs (requested start={} rows={})",
                                scoreDocs.length, start, rows);
                        List<Map<String, Object>> docs = new java.util.ArrayList<>();
                        for (int i = start; i < scoreDocs.length && i < start + rows; i++) {
                            var doc = searcher.storedFields().document(scoreDocs[i].doc);
                            docs.add(extractDocFields(doc, siteFieldMap));
                        }
                        return docs;
                    } catch (Exception e) {
                        log.warn("[Lucene] Failed to retrieve document page: {}", e.getMessage());
                        return List.<Map<String, Object>>of();
                    }
                }).orElse(List.of());
    }

    /** Projects a stored doc into the requested site fields (plus id/type), folding multi-values into lists. */
    private Map<String, Object> extractDocFields(org.apache.lucene.document.Document doc,
            Map<String, ?> siteFieldMap) {
        Map<String, Object> fields = new java.util.LinkedHashMap<>();
        for (var field : doc.getFields()) {
            String name = field.name();
            if (!siteFieldMap.containsKey(name) && !"id".equals(name) && !"type".equals(name)) {
                continue;
            }
            mergeDocField(fields, name, field.stringValue());
        }
        return fields;
    }

    private static void mergeDocField(Map<String, Object> fields, String name, Object value) {
        Object existing = fields.get(name);
        if (existing == null) {
            fields.put(name, value);
        } else if (existing instanceof List<?> list) {
            // Multi-valued: collect into the existing list.
            @SuppressWarnings("unchecked")
            var mutableList = (List<Object>) list;
            mutableList.add(value);
        } else {
            var newList = new java.util.ArrayList<>();
            newList.add(existing);
            newList.add(value);
            fields.put(name, newList);
        }
    }

    // ---- Autocomplete -----------------------------------------------------

    /** T1310 — the language's stop words, the list the query analyzer drops (T1242). */
    @Override
    public List<String> stopWords(TurSESite turSNSite, Locale locale) {
        List<String> words = new ArrayList<>();
        for (Object word : TurLuceneFoldingAnalyzer.stopWordsFor(locale)) {
            words.add(word instanceof char[] chars ? new String(chars) : String.valueOf(word));
        }
        return words;
    }

    @Override
    public List<String> autoComplete(String siteName, String term, Locale locale, long rows) {
        if (term == null || term.length() < 2) {
            return List.of();
        }
        var optInstance = turLuceneInstanceProcess.initLuceneInstance(siteName, locale);
        var optSiteId = siteSearchConfig.siteId(siteName);
        if (optInstance.isEmpty() || optSiteId.isEmpty()) {
            return List.of();
        }
        return executeAutoComplete(optInstance.get(), optSiteId.get(), term, rows);
    }

    /**
     * Extracts individual word-level suggestions from the Lucene index,
     * mimicking Solr's suggest component behavior.
     *
     * <p>Algorithm:
     * <ol>
     *   <li>Split query into tokens; the last token is the prefix being typed.</li>
     *   <li>Search ngram {@code _ac} fields to find matching documents.</li>
     *   <li>From matched docs, extract all stored text fields and tokenize them.</li>
     *   <li>Collect words that start with the prefix and rebuild multi-word phrases
     *       preserving the leading context words.</li>
     * </ol>
     */
    private List<String> executeAutoComplete(TurLuceneInstance instance,
            String siteId, String term, long rows) {
        try {
            var searcher = instance.getSearcher();
            int maxHits = rows > 0 ? (int) rows : 20;

            var query = turLuceneQueryBuilder.buildAutoCompleteQuery(siteId, term);
            var topDocs = searcher.search(query, maxHits * 5);
            // T1076 — suggest only from the fields the query side matched on, so a
            // slug, URL or id stored on the same document never becomes a suggestion.
            Set<String> suggestionFields = Set.of(
                    turLuceneQueryBuilder.resolveAutoCompleteFields(siteId));

            // Split query: leading completed words + last partial token
            String[] queryTokens = term.trim().toLowerCase().split("\\s+");
            String prefix = queryTokens[queryTokens.length - 1];
            String leadingContext = queryTokens.length > 1
                    ? String.join(" ", java.util.Arrays.copyOf(queryTokens, queryTokens.length - 1)) + " "
                    : "";

            Set<String> seen = new java.util.LinkedHashSet<>();
            for (var scoreDoc : topDocs.scoreDocs) {
                var doc = searcher.storedFields().document(scoreDoc.doc);
                collectPrefixMatches(doc, suggestionFields, prefix, leadingContext, seen);
                if (seen.size() >= maxHits * 2) break;
            }

            return seen.stream().limit(maxHits).toList();
        } catch (Exception e) {
            log.warn("[Lucene] Autocomplete error: {}", e.getMessage());
            return List.of();
        }
    }

    /**
     * Adds every word of the {@code suggestionFields} stored values that starts
     * with {@code prefix} (case insensitive) to {@code seen}, prepended with the
     * already-typed {@code leadingContext}.
     *
     * <p>Only <em>edge</em> punctuation is trimmed (a trailing comma/period,
     * surrounding quotes/parentheses); punctuation <em>inside</em> a token — the
     * hyphen in {@code self-hosting}, the apostrophe in {@code user's} — is kept.
     * Stripping internal hyphens produced suggestions like {@code selfhosting}
     * that, when clicked, matched nothing: the index is tokenized with
     * {@code StandardAnalyzer}, which splits {@code self-hosting} into
     * {@code self}+{@code hosting}, so only the verbatim hyphenated term
     * round-trips through the main query analyzer back to real results.
     */
    private void collectPrefixMatches(org.apache.lucene.document.Document doc,
            Set<String> suggestionFields, String prefix, String leadingContext, Set<String> seen) {
        for (var field : doc.getFields()) {
            if (!suggestionFields.contains(field.name())) continue;
            String value = field.stringValue();
            if (value == null) continue;
            // Tokenize stored value and find words matching the prefix
            for (String word : value.split("\\s+")) {
                String clean = normalizeSuggestionToken(word);
                if (clean.length() >= prefix.length() && clean.startsWith(prefix)) {
                    seen.add(leadingContext + clean);
                }
            }
        }
    }

    /**
     * Lower-cases a stored-value token and trims only <em>edge</em> punctuation,
     * preserving punctuation inside the token (the hyphen in {@code self-hosting},
     * the apostrophe in {@code user's}). Package-private for direct unit testing
     * of the hyphen round-trip fix.
     */
    static String normalizeSuggestionToken(String word) {
        return word.toLowerCase()
                .replaceAll("^[^\\p{L}\\p{N}]+", "")   // trim leading punctuation
                .replaceAll("[^\\p{L}\\p{N}]+$", "");  // trim trailing punctuation
    }

    // ---- Similar documents (T685 / §XLI.1, Block AR) --------------------

    /** Standard fields fetched for similar-document hydration / seed content. */
    private static final List<String> SIMILAR_FIELDS = List.of(
            TurSNFieldName.ID, TurSNFieldName.TITLE, TurSNFieldName.TYPE, TurSNFieldName.URL,
            TurSNFieldName.ABSTRACT, TurSNFieldName.TEXT);
    /** Text fields {@link MoreLikeThis} scores against. */
    private static final String[] SIMILAR_MLT_FIELDS = {
            TurSNFieldName.TITLE, TurSNFieldName.ABSTRACT, TurSNFieldName.TEXT};
    /** Cap each field's seed text fed to MLT so a huge document can't blow up the query. */
    private static final int SIMILAR_MAX_SEED_CHARS = 1_000;
    /** Max result documents used to seed the query-level "Related" MoreLikeThis. */
    private static final int MLT_MAX_SEED_DOCS = 10;
    /** Similar hits requested per seed document before merge/de-dup. */
    private static final int MLT_ROWS_PER_SEED = 5;

    @Override
    public List<Map<String, Object>> getDocumentsByIds(TurSESiteLocale siteLocale, List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<String> wanted = ids.stream().filter(s -> s != null && !s.isBlank()).toList();
        if (wanted.isEmpty()) {
            return List.of();
        }
        return turLuceneInstanceProcess.initLuceneInstance(siteLocale)
                .map(instance -> fetchByIds(instance, wanted))
                .orElse(List.of());
    }

    /**
     * T1447 — the site's indexed document with this id, every stored field as a
     * search hit carries it, confined to the search's partition (T1209); empty when
     * the index holds no such document there. A spotlight then pins the indexed
     * document, as on Solr, instead of the copy its own stored fields describe.
     */
    @Override
    public Optional<TurSEResult> findById(TurSNSiteSearchContext context, TurSESite site, String id) {
        if (context == null || id == null || id.isBlank()) {
            return Optional.empty();
        }
        String siteName = site != null && site.name() != null ? site.name() : context.getSiteName();
        com.viglet.turing.commons.se.TurSEPartition partition = context.getTurSEParameters() == null ? null
                : context.getTurSEParameters().getPartition();
        Query query = turLuceneQueryBuilder.idQueryForSite(siteName, id, partition);
        if (query == null) {
            return Optional.empty();
        }
        return turLuceneInstanceProcess.initLuceneInstance(context.getSiteName(), context.getLocale())
                .flatMap(instance -> findOne(instance, query, id));
    }

    /** T1451 — most documents one field-value lookup returns, as a merge provider joins one item. */
    static final int FIELD_VALUES_MAX = 100;

    /**
     * T1451 — the site's documents whose fields hold every one of the values, as
     * their stored fields, so a merge provider joins its two providers' copies on
     * Lucene as on Solr.
     */
    @Override
    public List<Map<String, Object>> findByFieldValues(TurSESite site, Locale locale,
            Map<String, Object> fieldValues) {
        if (site == null || site.name() == null) {
            return List.of();
        }
        Query query = turLuceneQueryBuilder.fieldValuesQueryForSite(site.name(), fieldValues);
        if (query == null) {
            return List.of();
        }
        return turLuceneInstanceProcess.initLuceneInstance(site.name(), locale)
                .map(instance -> findAll(instance, query))
                .orElse(List.of());
    }

    @Override
    public boolean supportsFindByFieldValues() {
        return true;
    }

    private static List<Map<String, Object>> findAll(TurLuceneInstance instance, Query query) {
        try {
            IndexSearcher searcher = instance.getSearcher();
            TopDocs topDocs = searcher.search(query, FIELD_VALUES_MAX);
            List<Map<String, Object>> documents = new java.util.ArrayList<>(topDocs.scoreDocs.length);
            for (var hit : topDocs.scoreDocs) {
                documents.add(extractStoredFields(searcher.storedFields().document(hit.doc)));
            }
            return documents;
        } catch (Exception e) {
            log.warn("[Lucene] findByFieldValues failed: {}", e.getMessage());
            return List.of();
        }
    }

    private static Optional<TurSEResult> findOne(TurLuceneInstance instance, Query query, String id) {
        try {
            IndexSearcher searcher = instance.getSearcher();
            TopDocs topDocs = searcher.search(query, 1);
            if (topDocs.scoreDocs.length == 0) {
                return Optional.empty();
            }
            Document doc = searcher.storedFields().document(topDocs.scoreDocs[0].doc);
            return Optional.of(TurSEResult.builder().fields(extractStoredFields(doc)).build());
        } catch (Exception e) {
            log.warn("[Lucene] findById for id '{}' failed: {}", id, e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public List<Map<String, Object>> getStoredDocumentsByIds(TurSESiteLocale siteLocale, List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<String> wanted = ids.stream().filter(s -> s != null && !s.isBlank()).toList();
        if (wanted.isEmpty()) {
            return List.of();
        }
        return turLuceneInstanceProcess.initLuceneInstance(siteLocale)
                .map(instance -> fetchByIds(instance, wanted, TurLuceneSearchEnginePlugin::extractStoredFields))
                .orElse(List.of());
    }

    /** T1077 — every stored field, internal ({@code $}-prefixed) ones aside, multi-values as a list. */
    private static Map<String, Object> extractStoredFields(Document doc) {
        Map<String, Object> fields = new LinkedHashMap<>();
        for (var field : doc.getFields()) {
            if (field.name().startsWith("$")) {
                continue;
            }
            Object value = field.numericValue() != null ? field.numericValue() : field.stringValue();
            if (value != null) {
                mergeDocField(fields, field.name(), value);
            }
        }
        return fields;
    }

    /** Fetches the standard fields for {@code ids} via a term lookup on {@code id}, preserving input order. */
    private List<Map<String, Object>> fetchByIds(TurLuceneInstance instance, List<String> ids) {
        return fetchByIds(instance, ids, TurLuceneSearchEnginePlugin::extractSimilarFields);
    }

    private List<Map<String, Object>> fetchByIds(TurLuceneInstance instance, List<String> ids,
            java.util.function.Function<Document, Map<String, Object>> project) {
        try {
            IndexSearcher searcher = instance.getSearcher();
            Map<String, Map<String, Object>> byId = new HashMap<>();
            for (String id : ids) {
                TopDocs topDocs = searcher.search(
                        new TermQuery(new Term(TurSNFieldName.ID, id)), 1);
                if (topDocs.scoreDocs.length > 0) {
                    Document doc = searcher.storedFields().document(topDocs.scoreDocs[0].doc);
                    byId.put(id, project.apply(doc));
                }
            }
            List<Map<String, Object>> ordered = new ArrayList<>();
            for (String id : ids) {
                Map<String, Object> fields = byId.get(id);
                if (fields != null) {
                    ordered.add(fields);
                }
            }
            return ordered;
        } catch (Exception e) {
            log.warn("[Lucene] getDocumentsByIds failed: {}", e.getMessage());
            return List.of();
        }
    }

    /** Projects a stored doc down to {@link #SIMILAR_FIELDS} (first stored value), dropping absent fields. */
    private static Map<String, Object> extractSimilarFields(Document doc) {
        Map<String, Object> fields = new LinkedHashMap<>();
        for (String field : SIMILAR_FIELDS) {
            String value = doc.get(field);
            if (value != null) {
                fields.put(field, value);
            }
        }
        return fields;
    }

    @Override
    public List<TurSESimilarResult> getSimilarDocuments(TurSESiteLocale siteLocale, String id, int rows) {
        return getSimilarDocuments(siteLocale, id, rows, null);
    }

    /**
     * T1133 / T1132 — the constraints (filters and partition) are one filter
     * clause beside the MoreLikeThis query, built by the search's own query
     * builder so a filter reads its field's type as it does on search.
     */
    @Override
    public List<TurSESimilarResult> getSimilarDocuments(TurSESiteLocale siteLocale, String id, int rows,
            com.viglet.turing.commons.se.TurSEParameters constraints) {
        if (id == null || id.isBlank() || rows < 1) {
            return List.of();
        }
        TurSESite site = siteLocale == null ? null : siteLocale.site();
        String[] mltFields = resolveMltFields(siteId(site));
        Query filter = constraints == null || site == null ? null
                : turLuceneQueryBuilder.buildQueryForSite(site.name(), constraints);
        return turLuceneInstanceProcess.initLuceneInstance(siteLocale)
                .map(instance -> {
                    Map<String, Collection<Object>> like = seedFields(instance, id, mltFields);
                    return like.isEmpty()
                            ? List.<TurSESimilarResult>of()
                            : searchSimilarDocuments(instance, like, id, rows, mltFields, filter, site);
                })
                .orElse(List.of());
    }

    /** Runs a Lucene {@link MoreLikeThis} query built from the seed fields, excluding the seed and capping at {@code rows}. */
    private List<TurSESimilarResult> searchSimilarDocuments(TurLuceneInstance instance,
            Map<String, Collection<Object>> like, String id, int rows, String[] mltFields, Query filter,
            TurSESite site) {
        try {
            // One snapshot for the term statistics and the search: a second
            // refresh in between would close the reader MoreLikeThis reads.
            IndexSearcher searcher = instance.getSearcher();
            MoreLikeThis mlt = new MoreLikeThis(searcher.getIndexReader());
            mlt.setAnalyzer(new StandardAnalyzer());
            mlt.setFieldNames(mltFields);
            mlt.setMinTermFreq(1);
            mlt.setMinDocFreq(1);
            mlt.setMinWordLen(3);
            mlt.setMaxQueryTerms(40);
            // T1188 — each field's terms are weighed against that field: seeding
            // everything as one field (the first of an unordered list) left a
            // document whose text lives elsewhere with an empty query.
            Query query = mlt.like(like);
            if (filter != null) {
                query = new org.apache.lucene.search.BooleanQuery.Builder()
                        .add(query, org.apache.lucene.search.BooleanClause.Occur.MUST)
                        .add(filter, org.apache.lucene.search.BooleanClause.Occur.FILTER)
                        .build();
            }
            TopDocs topDocs = searcher.search(query, rows + 1);
            List<TurSESimilarResult> results = new ArrayList<>();
            for (ScoreDoc scoreDoc : topDocs.scoreDocs) {
                Document doc = searcher.storedFields().document(scoreDoc.doc);
                String docId = doc.get(TurSNFieldName.ID);
                if (docId == null || docId.equals(id)) {
                    continue;
                }
                results.add(TurSESite.withCard(site, TurSESimilarResult.builder()
                        .id(docId)
                        .title(doc.get(TurSNFieldName.TITLE))
                        .type(doc.get(TurSNFieldName.TYPE))
                        .url(doc.get(TurSNFieldName.URL)), doc::get)
                        .build());
                if (results.size() >= rows) {
                    break;
                }
            }
            return results;
        } catch (Exception e) {
            log.warn("[Lucene] getSimilarDocuments for id '{}' failed: {}", id, e.getMessage());
            return List.of();
        }
    }

    /**
     * Resolves the MoreLikeThis field set for a site from its per-field
     * {@code mlt} attribute (the fields where {@code mlt==1 && enabled==1}),
     * mirroring Solr's {@code prepareQueryMLT}. Falls back to the legacy
     * {@link #SIMILAR_MLT_FIELDS} when the site is unknown or has no MLT field
     * configured, so behaviour is unchanged for sites that never set the flag.
     */
    private String[] resolveMltFields(String siteId) {
        List<String> configured = siteSearchConfig.mltFields(siteId);
        return configured.isEmpty() ? SIMILAR_MLT_FIELDS : configured.toArray(new String[0]);
    }

    /**
     * Builds the MoreLikeThis seed from the seed document's configured MLT
     * fields, keyed by field (ALL stored values, so a multi-valued body field
     * like {@code paragraphs} contributes fully), each field capped to
     * {@link #SIMILAR_MAX_SEED_CHARS}. Returns an empty map when the seed id is
     * not found or has no text in those fields.
     */
    private Map<String, Collection<Object>> seedFields(TurLuceneInstance instance, String id,
            String[] mltFields) {
        try {
            IndexSearcher searcher = instance.getSearcher();
            TopDocs topDocs = searcher.search(new TermQuery(new Term(TurSNFieldName.ID, id)), 1);
            if (topDocs.scoreDocs.length == 0) {
                return Map.of();
            }
            Document doc = searcher.storedFields().document(topDocs.scoreDocs[0].doc);
            Map<String, Collection<Object>> seed = new LinkedHashMap<>();
            for (String field : mltFields) {
                String text = String.join(" ", java.util.Arrays.stream(doc.getValues(field))
                        .filter(value -> value != null && !value.isBlank())
                        .map(String::trim)
                        .toList());
                if (!text.isEmpty()) {
                    seed.put(field, List.of(text.length() > SIMILAR_MAX_SEED_CHARS
                            ? text.substring(0, SIMILAR_MAX_SEED_CHARS)
                            : text));
                }
            }
            return seed;
        } catch (Exception e) {
            log.warn("[Lucene] seedFields for id '{}' failed: {}", id, e.getMessage());
            return Map.of();
        }
    }

    // ---- Spell check (T686 / §XLI.2, Block AR) --------------------------

    /** Candidate text fields the spell-checker consults, in priority order. */
    private static final String[] SPELL_CHECK_FIELDS = {
            TurSNFieldName.TEXT, TurSNFieldName.TITLE, TurSNFieldName.ABSTRACT};

    @Override
    public TurSESpellCheckResult spellCheck(String siteName, String term, Locale locale) {
        if (term == null || term.isBlank()) {
            return new TurSESpellCheckResult();
        }
        return turLuceneInstanceProcess.initLuceneInstance(siteName, locale)
                .map(instance -> computeSpellCheck(instance, term))
                .orElseGet(TurSESpellCheckResult::new);
    }

    /**
     * Token-by-token "did you mean" over the live index using
     * {@link DirectSpellChecker}. A token already present in any candidate field
     * is kept verbatim; an unindexed token is replaced by its best suggestion.
     * The result is corrected only when at least one token changed. Fail-open:
     * any error yields an uncorrected result.
     */
    private TurSESpellCheckResult computeSpellCheck(TurLuceneInstance instance, String term) {
        try {
            IndexReader reader = instance.getReader();
            DirectSpellChecker checker = new DirectSpellChecker();
            String[] tokens = term.trim().toLowerCase().split("\\s+");
            List<String> out = new ArrayList<>(tokens.length);
            boolean corrected = false;
            for (String token : tokens) {
                if (token.isBlank()) {
                    continue;
                }
                String suggestion = bestSuggestion(checker, reader, token);
                if (suggestion != null) {
                    out.add(suggestion);
                    corrected = true;
                } else {
                    out.add(token);
                }
            }
            if (!corrected) {
                return new TurSESpellCheckResult();
            }
            return TurSpellCheckGuard.guard(term, String.join(" ", out));
        } catch (Exception e) {
            log.warn("[Lucene] spell-check for '{}' failed: {}", term, e.getMessage());
            return new TurSESpellCheckResult();
        }
    }

    /**
     * Returns the best correction for {@code token}, or {@code null} when the
     * token is already indexed in some candidate field (treated as correctly
     * spelled) or no suggestion clears the checker's threshold.
     */
    private static String bestSuggestion(DirectSpellChecker checker, IndexReader reader, String token)
            throws IOException {
        for (String field : SPELL_CHECK_FIELDS) {
            if (reader.docFreq(new Term(field, token)) > 0) {
                return null; // present in the index — accept the token as spelled
            }
        }
        for (String field : SPELL_CHECK_FIELDS) {
            SuggestWord[] words = checker.suggestSimilar(new Term(field, token), 1, reader,
                    SuggestMode.SUGGEST_ALWAYS);
            if (words.length > 0 && !words[0].string.equals(token)) {
                return words[0].string;
            }
        }
        return null;
    }

    @Override
    public boolean supportsCursorPaging() {
        return true;
    }

    /**
     * T1033 / §D.13 — the cursor-paged export read. The offset version had to
     * call {@code searcher.search(query, start + rows)}, materialising every hit
     * up to the offset to keep the last page's worth; walking the {@code id} term
     * dictionary from a {@code seekCeil} costs {@code rows} document reads no
     * matter how far into the index the page sits.
     */
    @Override
    public List<Map<String, Object>> retrieveDocumentPageAfter(TurSESiteLocale turSNSiteLocale,
            Map<String, ?> siteFieldMap, String afterId, int rows) {
        return turLuceneInstanceProcess.initLuceneInstance(turSNSiteLocale)
                .map(instance -> {
                    try {
                        return scanDocumentPage(instance, siteFieldMap, afterId, rows);
                    } catch (Exception e) {
                        log.warn("[Lucene] Failed to retrieve cursor page: {}", e.getMessage());
                        return List.<Map<String, Object>>of();
                    }
                }).orElse(List.of());
    }

    private List<Map<String, Object>> scanDocumentPage(TurLuceneInstance instance,
            Map<String, ?> siteFieldMap, String afterId, int rows) throws IOException {
        IndexSearcher searcher = instance.getSearcher();
        org.apache.lucene.index.Terms terms = org.apache.lucene.index.MultiTerms
                .getTerms(searcher.getIndexReader(), TurSNFieldName.ID);
        if (terms == null) {
            return List.of();
        }
        org.apache.lucene.index.TermsEnum termsEnum = terms.iterator();
        if (!seekPastCursor(termsEnum, afterId)) {
            return List.of();
        }
        List<Map<String, Object>> docs = new ArrayList<>();
        do {
            Document doc = inventoryDocument(searcher, termsEnum.term().utf8ToString());
            if (doc != null) {
                docs.add(extractDocFields(doc, siteFieldMap));
            }
        } while (docs.size() < rows && termsEnum.next() != null);
        return docs;
    }

    // ---- Index inventory (T1029 / §XX.16) ---------------------------------

    @Override
    public com.viglet.turing.searchengine.TurSEInventoryPage retrieveInventoryPage(
            TurSESiteLocale turSNSiteLocale, String sourceApp, String after, int rows) {
        return turLuceneInstanceProcess.initLuceneInstance(turSNSiteLocale)
                .map(instance -> {
                    try {
                        return scanInventory(instance, sourceApp, after, rows);
                    } catch (Exception e) {
                        log.warn("[Lucene] Inventory scan failed: {}", e.getMessage());
                        return com.viglet.turing.searchengine.TurSEInventoryPage.empty();
                    }
                })
                .orElseGet(com.viglet.turing.searchengine.TurSEInventoryPage::unsupported);
    }

    /**
     * Walks the {@code id} term dictionary, which Lucene already keeps in
     * lexicographic order, so the keyset cursor is a {@code seekCeil} and the
     * page costs {@code rows} document reads rather than a full-index sort. The
     * documents themselves are resolved one {@link TermQuery} at a time, which
     * also drops any id whose only document has since been deleted.
     */
    private com.viglet.turing.searchengine.TurSEInventoryPage scanInventory(
            TurLuceneInstance instance, String sourceApp, String after, int rows)
            throws IOException {
        IndexSearcher searcher = instance.getSearcher();
        org.apache.lucene.index.Terms terms = org.apache.lucene.index.MultiTerms
                .getTerms(searcher.getIndexReader(), TurSNFieldName.ID);
        if (terms == null) {
            return com.viglet.turing.searchengine.TurSEInventoryPage.empty();
        }
        long remaining = searcher.count(inventoryCountQuery(sourceApp, after));
        org.apache.lucene.index.TermsEnum termsEnum = terms.iterator();
        if (!seekPastCursor(termsEnum, after)) {
            return com.viglet.turing.searchengine.TurSEInventoryPage.empty();
        }
        List<com.viglet.turing.searchengine.TurSEInventoryEntry> entries = new ArrayList<>();
        do {
            String id = termsEnum.term().utf8ToString();
            Document doc = inventoryDocument(searcher, id);
            if (doc != null && matchesSource(doc, sourceApp)) {
                entries.add(com.viglet.turing.searchengine.TurSEInventoryEntry
                        .from(id, inventoryFields(doc)));
            }
        } while (entries.size() < rows && termsEnum.next() != null);
        return com.viglet.turing.searchengine.TurSEInventoryPage.of(entries, remaining);
    }

    /**
     * Positions the enumerator on the first id strictly after {@code cursor}
     * (or on the first id at all when there is no cursor).
     *
     * @return {@code false} when the dictionary is exhausted
     */
    private static boolean seekPastCursor(org.apache.lucene.index.TermsEnum termsEnum,
            String cursor) throws IOException {
        if (cursor == null || cursor.isBlank()) {
            return termsEnum.next() != null;
        }
        var status = termsEnum.seekCeil(new org.apache.lucene.util.BytesRef(cursor));
        if (status == org.apache.lucene.index.TermsEnum.SeekStatus.END) {
            return false;
        }
        // FOUND lands *on* the cursor, which the caller has already read.
        return status != org.apache.lucene.index.TermsEnum.SeekStatus.FOUND
                || termsEnum.next() != null;
    }

    /** The query behind {@code remaining}: the cursor's tail, narrowed to the source. */
    private static Query inventoryCountQuery(String sourceApp, String after) {
        var builder = new org.apache.lucene.search.BooleanQuery.Builder();
        boolean bounded = false;
        if (after != null && !after.isBlank()) {
            builder.add(org.apache.lucene.search.TermRangeQuery.newStringRange(
                            TurSNFieldName.ID, after, null, false, true),
                    org.apache.lucene.search.BooleanClause.Occur.FILTER);
            bounded = true;
        }
        if (sourceApp != null && !sourceApp.isBlank()) {
            builder.add(new TermQuery(new Term(TurSNFieldName.SOURCE_APPS, sourceApp)),
                    org.apache.lucene.search.BooleanClause.Occur.FILTER);
            bounded = true;
        }
        if (!bounded) {
            return org.apache.lucene.search.MatchAllDocsQuery.INSTANCE;
        }
        return builder.build();
    }

    /** Resolves one id to its live document, or {@code null} when nothing holds it. */
    private static Document inventoryDocument(IndexSearcher searcher, String id)
            throws IOException {
        TopDocs hits = searcher.search(new TermQuery(new Term(TurSNFieldName.ID, id)), 1);
        if (hits.scoreDocs.length == 0) {
            return null;
        }
        return searcher.storedFields().document(hits.scoreDocs[0].doc);
    }

    private static boolean matchesSource(Document doc, String sourceApp) {
        if (sourceApp == null || sourceApp.isBlank()) {
            return true;
        }
        for (String value : doc.getValues(TurSNFieldName.SOURCE_APPS)) {
            if (sourceApp.equals(value)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Projects only the fields the inventory reads: {@code type}, the T1034
     * {@code checksum} and the version candidates.
     */
    private static Map<String, Object> inventoryFields(Document doc) {
        Map<String, Object> fields = new LinkedHashMap<>();
        String type = doc.get(TurSNFieldName.TYPE);
        if (type != null) {
            fields.put(TurSNFieldName.TYPE, type);
        }
        String checksum = doc.get(TurSNFieldName.CHECKSUM);
        if (checksum != null) {
            fields.put(TurSNFieldName.CHECKSUM, checksum);
        }
        for (String field : com.viglet.turing.searchengine.TurSEInventoryEntry.VERSION_FIELDS) {
            var value = doc.getField(field);
            if (value != null) {
                // DATE fields are stored as epoch millis (StoredField long); an
                // unparsable source date falls back to a StringField.
                fields.put(field, value.numericValue() != null
                        ? value.numericValue()
                        : value.stringValue());
            }
        }
        return fields;
    }

    // ---- Monitoring ------------------------------------------------------

    @Override
    public long getDocumentTotal(TurSESiteLocale turSNSiteLocale) {
        return turLuceneInstanceProcess.initLuceneInstance(turSNSiteLocale)
                .map(instance -> {
                    try {
                        return (long) instance.getWriter().getDocStats().numDocs;
                    } catch (Exception e) {
                        log.warn("[Lucene] Could not get document total: {}", e.getMessage());
                        return 0L;
                    }
                }).orElse(0L);
    }

    @Override
    public long getDocumentCountWithField(TurSESiteLocale turSNSiteLocale, String fieldName) {
        return turLuceneInstanceProcess.initLuceneInstance(turSNSiteLocale)
                .map(instance -> {
                    try {
                        // FieldExistsQuery matches documents that have any value
                        // indexed for the field (points, doc values, norms or
                        // terms) — the Lucene analogue of Solr's field:[* TO *].
                        return (long) instance.getSearcher()
                                .count(new org.apache.lucene.search.FieldExistsQuery(fieldName));
                    } catch (Exception e) {
                        log.warn("[Lucene] Could not count documents with field '{}': {}",
                                fieldName, e.getMessage());
                        return -1L;
                    }
                }).orElse(-1L);
    }

    // ---- System info -----------------------------------------------------

    @Override
    public Map<String, String> getSystemInfo(TurSEInstance seInstance) {
        var info = new LinkedHashMap<String, String>();
        info.put("engine", "Apache Lucene (embedded)");
        info.put("status", "UP");
        info.put("version", org.apache.lucene.util.Version.LATEST.toString());
        info.put("indexPath", seInstance.getEndpointUrl());
        return info;
    }

    private static String siteId(TurSESite turSNSite) {
        return turSNSite == null ? null : turSNSite.id();
    }
}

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
package com.viglet.turing.llm.provider.store.lucene;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import org.apache.lucene.index.Term;
import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.TermQuery;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.viglet.turing.commons.exception.TurRuntimeException;
import com.viglet.turing.llm.provider.TurProviderOptionsParser;
import com.viglet.turing.llm.provider.store.TurGenAiStoreProvider;
import com.viglet.turing.llm.provider.store.TurStoreChunkPage;
import com.viglet.turing.llm.provider.store.TurStoreCollectionInfo;
import com.viglet.turing.llm.persistence.model.store.TurStoreInstance;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/**
 * Embedded vector store provider backed by Apache Lucene 10 KNN. Each collection maps to a single
 * directory under the configured base path, and is persisted on the local filesystem.
 * <p>
 * Configuration (all optional, inside {@code providerOptionsJson}):
 * <ul>
 *   <li>{@code basePath} — root directory for all Lucene vector indexes (default:
 *       {@code ./store/lucene-vector}). May also be supplied via {@link TurStoreInstance#url}.</li>
 *   <li>{@code collectionName} — default collection name when none is passed (falls back to
 *       {@link TurStoreInstance#collectionName} then to {@code turing}).</li>
 * </ul>
 * <p>
 * This provider owns the Lucene {@link TurLuceneVectorIndex} cache keyed by ({@code basePath},
 * {@code collectionName}); {@link VectorStore} instances returned from {@code createVectorStore}
 * are lightweight wrappers pointing at the shared index.
 *
 * @author Alexandre Oliveira
 * @since 2026.2.4
 */
@Slf4j
@Component
public class TurLuceneStoreProvider implements TurGenAiStoreProvider {

    private static final String DEFAULT_BASE_PATH = "./store/lucene-vector";
    private static final String DEFAULT_COLLECTION = "turing";
    private static final String BASE_PATH_OPTION = "basePath";
    private static final String COLLECTION_NAME_OPTION = "collectionName";
    /** T514 — provider option selecting scalar quantization ({@code none}/{@code int8}/{@code int4}/{@code seven_bit}/{@code binary}). */
    private static final String QUANTIZATION_OPTION = "quantization";

    /**
     * Metadata keys used to identify a logical document across its chunks, checked in order.
     * Mirrors the COALESCE chain used by {@code TurPgVectorStoreProvider}.
     */
    private static final List<String> DOCUMENT_IDENTIFIER_KEYS = List.of("source_id", "objectName", "fileName");

    private final TurProviderOptionsParser optionsParser;
    private final com.viglet.turing.tenant.TurTenantContext tenantContext;
    private final ConcurrentHashMap<String, TurLuceneVectorIndex> indexCache = new ConcurrentHashMap<>();

    public TurLuceneStoreProvider(TurProviderOptionsParser optionsParser,
            com.viglet.turing.tenant.TurTenantContext tenantContext) {
        this.optionsParser = optionsParser;
        this.tenantContext = tenantContext;
    }

    @Override
    public String getPluginType() {
        return "lucene";
    }

    @PreDestroy
    public void shutdown() {
        indexCache.values().forEach(TurLuceneVectorIndex::close);
        indexCache.clear();
    }

    /**
     * T1452 — commits every open index that was written since its last commit.
     * Writes no longer commit one by one (a commit fsyncs, about 190 ms each), so
     * this bounds how much a crash can lose to the delay; searches see a write at
     * once regardless. Each node commits its own local files, so no cluster lock.
     */
    @Scheduled(fixedDelayString = "${turing.store.lucene.commit-interval-ms:5000}")
    public void commitPendingWrites() {
        indexCache.forEach((key, index) -> {
            try {
                index.commitIfChanged();
            } catch (IOException | RuntimeException e) {
                log.warn("[Lucene] Failed to commit pending writes of '{}': {}", key, e.getMessage());
            }
        });
    }

    @Override
    public VectorStore createVectorStore(TurStoreInstance turStoreInstance,
            EmbeddingModel embeddingModel,
            String decryptedCredential) {
        return createVectorStore(turStoreInstance, embeddingModel, decryptedCredential, null);
    }

    @Override
    public VectorStore createVectorStore(TurStoreInstance turStoreInstance,
            EmbeddingModel embeddingModel,
            String decryptedCredential,
            String collectionNameOverride) {
        Map<String, Object> options = optionsParser.parse(turStoreInstance.getProviderOptionsJson());
        Path basePath = resolveBasePath(turStoreInstance, options);
        String collectionName = resolveCollectionName(turStoreInstance, options, collectionNameOverride);
        TurLuceneVectorIndex index = openIndex(basePath, collectionName, resolveQuantization(options));
        return new TurLuceneVectorStore(index, embeddingModel, collectionName);
    }

    @Override
    public List<TurStoreCollectionInfo> listCollections(TurStoreInstance turStoreInstance,
            String decryptedCredential) {
        Map<String, Object> options = optionsParser.parse(turStoreInstance.getProviderOptionsJson());
        Path basePath = resolveBasePath(turStoreInstance, options);
        if (!Files.isDirectory(basePath)) {
            return List.of();
        }
        try (Stream<Path> dirs = Files.list(basePath)) {
            List<TurStoreCollectionInfo> result = new ArrayList<>();
            dirs.filter(Files::isDirectory)
                    .sorted()
                    .forEach(dir -> {
                        String name = dir.getFileName().toString();
                        TurLuceneVectorIndex index = openIndex(basePath, name, resolveQuantization(options));
                        long chunkCount = safeNumDocs(index);
                        long documentCount = safeDistinctDocumentCount(index);
                        if (documentCount == 0) {
                            documentCount = chunkCount;
                        }
                        result.add(new TurStoreCollectionInfo(name, name, documentCount, chunkCount));
                    });
            return result;
        } catch (IOException e) {
            log.warn("[Lucene] Failed to list collections at {}: {}", basePath, e.getMessage());
            return List.of();
        }
    }

    @Override
    public void createCollection(TurStoreInstance turStoreInstance,
            String decryptedCredential,
            String collectionName) {
        Map<String, Object> options = optionsParser.parse(turStoreInstance.getProviderOptionsJson());
        Path basePath = resolveBasePath(turStoreInstance, options);
        openIndex(basePath, collectionName, resolveQuantization(options));
        log.info("[Lucene] Created collection '{}' at {}", collectionName, basePath);
    }

    @Override
    public void clearCollection(TurStoreInstance turStoreInstance,
            String decryptedCredential,
            String collectionName) {
        Map<String, Object> options = optionsParser.parse(turStoreInstance.getProviderOptionsJson());
        Path basePath = resolveBasePath(turStoreInstance, options);
        TurLuceneVectorIndex index = openIndex(basePath, collectionName, resolveQuantization(options));
        try {
            index.clear();
            log.info("[Lucene] Cleared collection '{}'", collectionName);
        } catch (IOException e) {
            throw new TurRuntimeException("Failed to clear Lucene collection: " + collectionName, e);
        }
    }

    @Override
    public void deleteCollection(TurStoreInstance turStoreInstance,
            String decryptedCredential,
            String collectionName) {
        Map<String, Object> options = optionsParser.parse(turStoreInstance.getProviderOptionsJson());
        Path basePath = resolveBasePath(turStoreInstance, options);
        String cacheKey = cacheKey(basePath, collectionName);
        TurLuceneVectorIndex cached = indexCache.remove(cacheKey);
        if (cached != null) {
            cached.close();
        }
        Path collectionPath = basePath.resolve(collectionName);
        if (!Files.exists(collectionPath)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(collectionPath)) {
            walk.sorted(Comparator.reverseOrder())
                    .forEach(path -> {
                        try {
                            Files.delete(path);
                        } catch (IOException e) {
                            log.warn("[Lucene] Failed to delete {}: {}", path, e.getMessage());
                        }
                    });
            log.info("[Lucene] Deleted collection '{}' at {}", collectionName, collectionPath);
        } catch (IOException e) {
            throw new TurRuntimeException("Failed to delete Lucene collection: " + collectionName, e);
        }
    }

    @Override
    public void deleteByMetadata(TurStoreInstance turStoreInstance,
            String decryptedCredential,
            String collectionName,
            String metadataKey,
            String metadataValue) {
        Map<String, Object> options = optionsParser.parse(turStoreInstance.getProviderOptionsJson());
        Path basePath = resolveBasePath(turStoreInstance, options);
        TurLuceneVectorIndex index = openIndex(basePath, collectionName, resolveQuantization(options));
        try {
            org.apache.lucene.index.Term term = new org.apache.lucene.index.Term(
                    TurLuceneVectorStore.METADATA_FIELD_PREFIX + metadataKey,
                    metadataValue);
            index.getWriter().deleteDocuments(term);
            index.markChanged();
            log.info("[Lucene] Deleted embeddings where {}={} from collection '{}'",
                    metadataKey, metadataValue, collectionName);
        } catch (IOException e) {
            log.warn("[Lucene] Failed to delete by metadata {}={} in '{}': {}",
                    metadataKey, metadataValue, collectionName, e.getMessage());
        }
    }

    /** T1158 — deletes the embeddings matching every entry of {@code match}. */
    @Override
    public boolean deleteByMetadata(TurStoreInstance turStoreInstance,
            String decryptedCredential,
            String collectionName,
            Map<String, String> match) {
        org.apache.lucene.search.Query query = deleteQuery(match);
        if (query == null) {
            return false;
        }
        Map<String, Object> options = optionsParser.parse(turStoreInstance.getProviderOptionsJson());
        Path basePath = resolveBasePath(turStoreInstance, options);
        TurLuceneVectorIndex index = openIndex(basePath, collectionName, resolveQuantization(options));
        try {
            index.getWriter().deleteDocuments(query);
            index.markChanged();
            log.info("[Lucene] Deleted embeddings where {} from collection '{}'", match, collectionName);
            return true;
        } catch (IOException e) {
            log.warn("[Lucene] Failed to delete by metadata {} in '{}': {}", match, collectionName, e.getMessage());
            return false;
        }
    }

    /**
     * T1158 — every entry as a required term on its {@code meta_<key>} field, or
     * {@code null} when an entry is blank: dropping one would widen the delete.
     */
    static org.apache.lucene.search.Query deleteQuery(Map<String, String> match) {
        if (match == null || match.isEmpty()) {
            return null;
        }
        var builder = new org.apache.lucene.search.BooleanQuery.Builder();
        for (Map.Entry<String, String> entry : match.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()
                    || entry.getValue() == null || entry.getValue().isBlank()) {
                return null;
            }
            builder.add(new org.apache.lucene.search.TermQuery(new org.apache.lucene.index.Term(
                    TurLuceneVectorStore.METADATA_FIELD_PREFIX + entry.getKey(), entry.getValue())),
                    org.apache.lucene.search.BooleanClause.Occur.FILTER);
        }
        return builder.build();
    }

    @Override
    public Map<String, String> getSystemInfo(TurStoreInstance turStoreInstance,
            String decryptedCredential) {
        Map<String, String> info = new LinkedHashMap<>();
        info.put("store", "Lucene");
        info.put("version", org.apache.lucene.util.Version.LATEST.toString());
        try {
            Map<String, Object> options = optionsParser.parse(turStoreInstance.getProviderOptionsJson());
            Path basePath = resolveBasePath(turStoreInstance, options);
            info.put(BASE_PATH_OPTION, basePath.toAbsolutePath().toString());
            info.put("status", Files.isDirectory(basePath) || !Files.exists(basePath) ? "UP" : "DOWN");
        } catch (Exception e) {
            info.put("status", "DOWN");
            info.put("error", e.getMessage());
        }
        return info;
    }

    @Override
    public TurStoreChunkPage listChunks(TurStoreInstance turStoreInstance,
            String decryptedCredential,
            String collectionName,
            int page,
            int pageSize,
            Map<String, List<String>> filters) {
        Map<String, Object> options = optionsParser.parse(turStoreInstance.getProviderOptionsJson());
        Path basePath = resolveBasePath(turStoreInstance, options);
        TurLuceneVectorIndex index = openIndex(basePath, collectionName, resolveQuantization(options));

        int safePageSize = Math.clamp(pageSize, 1, 200);
        int safePage = Math.max(0, page);
        int offset = safePage * safePageSize;
        Query filter = buildFilterQuery(filters);

        try {
            TurLuceneVectorIndex.ChunkPage indexPage = index.listChunks(filter, offset, safePageSize);
            List<TurStoreChunkPage.Chunk> chunks = new ArrayList<>(indexPage.chunks().size());
            for (var stored : indexPage.chunks()) {
                Map<String, Object> metadata = TurLuceneVectorStore.parseMetadata(stored.metadataJson());
                chunks.add(new TurStoreChunkPage.Chunk(
                        stored.id(),
                        stored.content() == null ? "" : stored.content(),
                        metadata));
            }
            return new TurStoreChunkPage(chunks, indexPage.total());
        } catch (Exception e) {
            log.warn("[Lucene] Failed to list chunks for collection '{}' (page={}, pageSize={}): {}",
                    collectionName, page, pageSize, e.getMessage());
            return new TurStoreChunkPage(List.of(), -1L);
        }
    }

    /**
     * F.7 / §X.8.c — bulk upsert with precomputed vectors (and re-embed for any
     * record missing one). Fills the Lucene gap that previously left
     * {@code importChunks} unimplemented: records that already carry an
     * {@code embedding} are written verbatim via
     * {@link TurLuceneVectorStore#addPrecomputed}, so a batch re-embedding job
     * (T158) can write its vectors back; records without an embedding fall back
     * to synchronous embedding via {@code embeddingModel} (when supplied).
     */
    @Override
    public com.viglet.turing.llm.provider.store.TurStoreImportResult importChunks(
            TurStoreInstance turStoreInstance,
            String decryptedCredential,
            String collectionName,
            Iterable<com.viglet.turing.llm.provider.store.TurStoreExportRecord> records,
            EmbeddingModel embeddingModel) {
        TurLuceneVectorStore store = (TurLuceneVectorStore) createVectorStore(
                turStoreInstance, embeddingModel, decryptedCredential, collectionName);

        List<org.springframework.ai.document.Document> precomputedDocs = new ArrayList<>();
        List<float[]> precomputedVectors = new ArrayList<>();
        List<org.springframework.ai.document.Document> toEmbed = new ArrayList<>();
        int total = 0;
        int failed = 0;

        for (var rec : records) {
            total++;
            if (rec == null || rec.id() == null) {
                failed++;
                continue;
            }
            org.springframework.ai.document.Document doc = org.springframework.ai.document.Document.builder()
                    .id(rec.id())
                    .text(rec.content() == null ? "" : rec.content())
                    .metadata(rec.metadata() == null ? Map.of() : rec.metadata())
                    .build();
            if (rec.embedding() != null && rec.embedding().length > 0) {
                precomputedDocs.add(doc);
                precomputedVectors.add(rec.embedding());
            } else if (embeddingModel != null) {
                toEmbed.add(doc);
            } else {
                failed++;
            }
        }

        store.addPrecomputed(precomputedDocs, precomputedVectors);
        if (!toEmbed.isEmpty()) {
            store.add(toEmbed);
        }
        int imported = precomputedDocs.size() + toEmbed.size();
        return new com.viglet.turing.llm.provider.store.TurStoreImportResult(
                total, imported, precomputedDocs.size(), toEmbed.size(), failed);
    }

    /**
     * Translates the {@code Map<String, List<String>>} convention used by the
     * ANN search endpoint into a Lucene {@link BooleanQuery}: keys joined
     * with {@code AND}, multi-value lists with {@code SHOULD} (≥1 must
     * match). Returns {@code null} when no filter applies — caller passes
     * {@code null} so the index does a {@code MatchAllDocsQuery}.
     */
    private Query buildFilterQuery(Map<String, List<String>> filters) {
        if (filters == null || filters.isEmpty()) {
            return null;
        }
        BooleanQuery.Builder andBuilder = new BooleanQuery.Builder();
        boolean anyClause = false;
        for (Map.Entry<String, List<String>> e : filters.entrySet()) {
            Query clause = buildFieldClause(e.getKey(), e.getValue());
            if (clause != null) {
                andBuilder.add(clause, BooleanClause.Occur.MUST);
                anyClause = true;
            }
        }
        return anyClause ? andBuilder.build() : null;
    }

    /**
     * Builds the clause for a single filter field — a {@link TermQuery} for one value or a
     * minimum-should-match-1 OR group for many — or {@code null} when the key/values are blank.
     */
    private Query buildFieldClause(String key, List<String> values) {
        if (key == null || key.isBlank() || values == null || values.isEmpty()) {
            return null;
        }
        List<String> nonBlank = values.stream().filter(v -> v != null && !v.isBlank()).toList();
        if (nonBlank.isEmpty()) {
            return null;
        }
        String field = TurLuceneVectorStore.METADATA_FIELD_PREFIX + key;
        if (nonBlank.size() == 1) {
            return new TermQuery(new Term(field, nonBlank.get(0)));
        }
        BooleanQuery.Builder orBuilder = new BooleanQuery.Builder();
        for (String v : nonBlank) {
            orBuilder.add(new TermQuery(new Term(field, v)), BooleanClause.Occur.SHOULD);
        }
        orBuilder.setMinimumNumberShouldMatch(1);
        return orBuilder.build();
    }

    /**
     * T514 — opens (or returns the cached) per-collection index, configuring the
     * scalar-quantized codec on first open when {@code quantization != NONE}. The
     * codec is decided once at open time because a Lucene {@link IndexWriter}
     * holds an exclusive lock per directory — so all callers for one store
     * instance must pass the same (instance-derived) quantization, and the first
     * opener wins for the lifetime of the cached handle.
     */
    private TurLuceneVectorIndex openIndex(Path basePath, String collectionName,
            TurLuceneQuantization quantization) {
        String key = cacheKey(basePath, collectionName);
        return indexCache.computeIfAbsent(key, k -> {
            Path indexPath = basePath.resolve(collectionName);
            try {
                Files.createDirectories(indexPath);
                log.info("[Lucene] Opening vector index at {} (quantization={})", indexPath, quantization);
                return new TurLuceneVectorIndex(indexPath, quantization);
            } catch (IOException e) {
                throw new TurRuntimeException("Failed to open Lucene vector index at " + indexPath, e);
            }
        });
    }

    /** T514 — resolves the scalar-quantization mode from the store's {@code quantization} provider option. */
    private TurLuceneQuantization resolveQuantization(Map<String, Object> options) {
        return TurLuceneQuantization.fromOption(optionsParser.stringValue(options, QUANTIZATION_OPTION));
    }

    private long safeNumDocs(TurLuceneVectorIndex index) {
        try {
            return index.numDocs();
        } catch (Exception e) {
            log.debug("[Lucene] Could not read numDocs: {}", e.getMessage());
            return 0L;
        }
    }

    /**
     * Counts distinct logical documents using {@link #DOCUMENT_IDENTIFIER_KEYS}
     * as a COALESCE chain — mirrors the semantics used by the PGVector
     * provider so the React collections UI shows comparable numbers.
     * <p>
     * Strategy:
     * <ol>
     *   <li>For each candidate key, try Lucene's terms dictionary on the
     *       indexed {@code meta_<key>} field — this is exact and O(n) over
     *       distinct values, and works even when {@code metadata_json} is
     *       absent or malformed (the case that previously made the
     *       collections page fall back to {@code chunkCount}).</li>
     *   <li>If no candidate key has any indexed terms (e.g., legacy chunks
     *       indexed before the meta-field columns existed), fall back to
     *       parsing the stored {@code metadata_json} of every chunk.</li>
     * </ol>
     */
    private long safeDistinctDocumentCount(TurLuceneVectorIndex index) {
        for (String key : DOCUMENT_IDENTIFIER_KEYS) {
            try {
                long count = index.distinctTermCount(TurLuceneVectorStore.METADATA_FIELD_PREFIX + key);
                if (count > 0) {
                    return count;
                }
            } catch (Exception e) {
                log.debug("[Lucene] distinctTermCount failed for meta_{}: {}", key, e.getMessage());
            }
        }
        Set<String> identifiers = new HashSet<>();
        try {
            index.visitStoredField(TurLuceneVectorStore.FIELD_METADATA_JSON, json ->
                    collectIdentifier(TurLuceneVectorStore.parseMetadata(json), identifiers));
        } catch (Exception e) {
            log.debug("[Lucene] Could not compute distinct document count: {}", e.getMessage());
        }
        return identifiers.size();
    }

    /**
     * Adds the first non-blank document-identifier value found in
     * {@code metadata} to {@code identifiers}. No-op when the metadata is empty
     * or carries no identifier key.
     */
    private void collectIdentifier(Map<String, Object> metadata, Set<String> identifiers) {
        if (metadata.isEmpty()) {
            return;
        }
        for (String key : DOCUMENT_IDENTIFIER_KEYS) {
            Object value = metadata.get(key);
            if (value != null) {
                String asString = String.valueOf(value);
                if (!asString.isBlank()) {
                    identifiers.add(asString);
                    return;
                }
            }
        }
    }

    private Path resolveBasePath(TurStoreInstance turStoreInstance, Map<String, Object> options) {
        String raw = firstNonBlank(
                optionsParser.stringValue(options, BASE_PATH_OPTION),
                turStoreInstance.getUrl(),
                DEFAULT_BASE_PATH);
        Path basePath = Path.of(raw).toAbsolutePath().normalize();
        // T270 / §XIV.4.4 — resolve under a per-tenant subdirectory so two tenants'
        // same-named collections never share a Lucene directory (and the index
        // cache key, derived from basePath, is tenant-distinct). No-op (no extra
        // segment) when tenancy is off or the tenant is DEFAULT.
        String tenantSegment = tenantSegment();
        return tenantSegment.isEmpty() ? basePath : basePath.resolve(tenantSegment).normalize();
    }

    private String tenantSegment() {
        if (tenantContext == null || !tenantContext.isTenancyEnabled()) {
            return "";
        }
        String tenant = tenantContext.resolveCurrentTenant();
        if (tenant == null
                || com.viglet.turing.tenant.persistence.model.TurTenant.DEFAULT_TENANT_ID.equals(tenant)) {
            return "";
        }
        return tenant;
    }

    private String resolveCollectionName(TurStoreInstance turStoreInstance,
            Map<String, Object> options,
            String collectionNameOverride) {
        if (StringUtils.hasText(collectionNameOverride)) {
            return sanitize(collectionNameOverride);
        }
        return sanitize(firstNonBlank(
                optionsParser.stringValue(options, COLLECTION_NAME_OPTION),
                turStoreInstance.getCollectionName(),
                DEFAULT_COLLECTION));
    }

    private String cacheKey(Path basePath, String collectionName) {
        return basePath.toString().toLowerCase(Locale.ROOT) + "|" + collectionName;
    }

    /**
     * Replaces characters invalid on common filesystems. Keeps ASCII letters, digits, dash,
     * underscore and dot; everything else becomes {@code _}.
     */
    private String sanitize(String name) {
        if (name == null) {
            return DEFAULT_COLLECTION;
        }
        String sanitized = name.replaceAll("[^A-Za-z0-9._-]", "_");
        return sanitized.isBlank() ? DEFAULT_COLLECTION : sanitized;
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                return value;
            }
        }
        return DEFAULT_BASE_PATH;
    }
}

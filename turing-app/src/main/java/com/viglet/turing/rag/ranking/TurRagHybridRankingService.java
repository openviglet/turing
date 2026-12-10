/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.rag.ranking;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.viglet.turing.commons.sn.field.TurSNFieldName;
import com.viglet.turing.sn.ranking.TurSNHybridRankingService;
import com.viglet.turing.sn.ranking.TurSNScoredNeighbor;
import com.viglet.turing.rag.TurRagContextBuilder;
import com.viglet.turing.rag.TurRagContextBuilder.RagInfrastructure;
import com.viglet.turing.rag.TurRagReranker;
import com.viglet.turing.rag.TurRagRrf;
import com.viglet.turing.shared.settings.TurRagRerankStrategyType;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.genai.TurSNRankingMode;
import com.viglet.turing.sn.persistence.model.genai.TurSNSiteGenAi;
import com.viglet.turing.searchengine.result.TurSEResult;
import com.viglet.turing.llm.TurDefaultChatModelResolver;
import com.viglet.turing.llm.provider.store.TurStoredVectorSearch;
import com.viglet.turing.llm.provider.store.lucene.TurLuceneVectorStore;
import com.viglet.turing.system.TurGlobalSettingsService;

import lombok.extern.slf4j.Slf4j;

/**
 * T383 / §XX.3 — RRF hybrid ranking for the <strong>public</strong> Semantic
 * Navigation search.
 *
 * <p>Public SN documents are not embedded by the lexical search engine, so this
 * service maintains a parallel, per-site embedded vector collection
 * ({@code sn_<siteId>}) built on the same default embedding model + store the
 * RAG path uses (via {@link TurRagContextBuilder#buildFromGlobalSettings}). It
 * mirrors the SN indexing pipeline: every {@code indexDocument} / {@code deIndex}
 * on a {@link TurSNRankingMode#HYBRID_RRF} site also writes/removes the matching
 * vector.
 *
 * <p>At query time, {@link #fuse(TurSNSite, Locale, String, List)} takes the
 * lexical (BM25) result page, runs a vector pass over the site collection, and
 * fuses the two rankings with {@link TurRagRrf} (k=60 — one fusion
 * implementation shared with RAG). The fusion is restricted to the documents
 * already on the page, so facet counts and pagination stay BM25-derived — the
 * conservative, objective-ranking-preserving choice for a public catalog.
 *
 * <p>Everything here is <strong>fail-open</strong>: any failure (no default
 * embedding model configured, embedding error, vector store unavailable) logs a
 * WARN and degrades to the legacy lexical behaviour. A site left on
 * {@link TurSNRankingMode#LEGACY} never touches this service.
 *
 * <p><strong>T389 / §XX.9</strong> generalizes this into a configurable
 * {@code retrieve → fuse → rerank} pipeline. {@link TurSNRankingMode#HYBRID_RRF}
 * stops after fusion; {@link TurSNRankingMode#HYBRID_RRF_RERANK} runs the fused
 * page once more through the Block N {@link TurRagReranker} strategy seam
 * (LLM | CROSS_ENCODER | COHERE). Both modes also attach a per-result
 * <em>ranking explanation</em> (lexical rank, semantic rank, fused rank, RRF
 * score, final rank, reranker delta) so the objective-ranking claim is auditable
 * — no commercial signal ever enters the pipeline.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.1
 */
@Slf4j
@Service
public class TurRagHybridRankingService implements TurSNHybridRankingService {

    /** Vector candidate depth for the semantic pass before fusion. */
    static final int VECTOR_TOP_K = 50;
    /**
     * T1459 — the deepest vector pass: the hybrid candidate window's own maximum, so a
     * window of up to that many candidates gets a semantic rank for each of them.
     */
    static final int VECTOR_TOP_K_MAX = 1000;
    /** T1103 — most documents semantic recall adds to one page. */
    static final int RECALL_MAX = 10;
    /** T1103 — the similarity a vector hit must clear to be recalled when the site sets none. */
    static final double DEFAULT_RECALL_MIN_SCORE = 0.6;
    /** T1105 — the vector share a site that sets none blends with: plain RRF. */
    static final double DEFAULT_VECTOR_WEIGHT = 0.5;
    /** Bound the embedded text so a pathological document can't blow up an embed call. */
    private static final int MAX_EMBED_CHARS = 8_000;
    private static final String META_LOCALE = "snLocale";
    private static final String META_TYPE = "snType";
    /** Collection prefix isolating per-site SN vectors from the RAG "turing" collection. */
    private static final String COLLECTION_PREFIX = "sn_";

    private final TurRagContextBuilder ragContextBuilder;
    private final TurGlobalSettingsService globalSettingsService;
    private final TurRagReranker reranker;
    private final TurDefaultChatModelResolver defaultChatModelResolver;
    private final com.viglet.turing.auth.persistence.repository.devtoken.TurDevTokenRepository devTokenRepository;
    /** T1449 — the site's ranking expressions and field types, read after fusion. */
    private final com.viglet.turing.searchengine.spi.TurSESiteSearchConfig siteSearchConfig;

    /** Cached infra per (site, embeddingModel, store) so search latency doesn't pay a rebuild per query. */
    private final Map<String, RagInfrastructure> infraCache = new ConcurrentHashMap<>();

    /** T1133 — how long the partition fields are kept between reads of the API keys. */
    static final java.time.Duration PARTITION_FIELDS_TTL = java.time.Duration.ofSeconds(60);
    private record PartitionFields(List<String> fields, long readAt) {
    }

    private final java.util.concurrent.atomic.AtomicReference<PartitionFields> partitionFields =
            new java.util.concurrent.atomic.AtomicReference<>();

    public TurRagHybridRankingService(TurRagContextBuilder ragContextBuilder,
            TurGlobalSettingsService globalSettingsService,
            TurRagReranker reranker,
            TurDefaultChatModelResolver defaultChatModelResolver,
            com.viglet.turing.auth.persistence.repository.devtoken.TurDevTokenRepository devTokenRepository,
            com.viglet.turing.searchengine.spi.TurSESiteSearchConfig siteSearchConfig) {
        this.ragContextBuilder = ragContextBuilder;
        this.globalSettingsService = globalSettingsService;
        this.reranker = reranker;
        this.defaultChatModelResolver = defaultChatModelResolver;
        this.devTokenRepository = devTokenRepository;
        this.siteSearchConfig = siteSearchConfig;
    }

    /**
     * T1133 — the fields API keys are partitioned by, read from the keys at most
     * once per {@link #PARTITION_FIELDS_TTL}: indexing calls this per document.
     * A failed read keeps the last answer.
     */
    List<String> partitionFields() {
        long now = System.nanoTime();
        PartitionFields known = partitionFields.get();
        if (known != null && now - known.readAt() < PARTITION_FIELDS_TTL.toNanos()) {
            return known.fields();
        }
        List<String> fields = known == null ? List.of() : known.fields();
        try {
            fields = devTokenRepository.findPartitionFields().stream()
                    .filter(StringUtils::hasText).map(String::trim).distinct().toList();
        } catch (RuntimeException e) {
            log.debug("[SN-HYBRID] could not read the partition fields: {}", e.getMessage());
        }
        partitionFields.set(new PartitionFields(fields, now));
        return fields;
    }

    /** T1133 — a partition field's value as point metadata: a scalar, or a list's first value. */
    private static String partitionValue(Object value) {
        Object first = value instanceof java.util.Collection<?> many
                ? many.stream().filter(java.util.Objects::nonNull).findFirst().orElse(null)
                : value;
        String text = first == null ? null : first.toString().trim();
        return StringUtils.hasText(text) ? text : null;
    }

    /**
     * Whether the site opted into a hybrid ranking mode ({@code HYBRID_RRF} or
     * {@code HYBRID_RRF_RERANK}) AND the platform has a default embedding model +
     * store configured (without those there is nothing to embed against, so we
     * stay on the legacy path).
     */
    public boolean isEnabled(TurSNSite turSNSite) {
        if (turSNSite == null) {
            return false;
        }
        // T790 — a site explicitly in VECTORLESS_STRUCTURED has no vector collection
        // by design, so the public hybrid ranking (BM25 ⊕ vector via RRF) can never
        // apply. Short-circuit to the pure lexical path here: this is the single gate
        // every embedding-dependent entry point (fuse / indexDocument / deIndex /
        // findScoredNeighbors) shares, so a vectorless catalog stays on the simplest
        // possible search path — no embedding work, and one less place the vector
        // machinery can fail on a site that opted out.
        TurSNSiteGenAi genAi = turSNSite.getTurSNSiteGenAi();
        if (genAi != null && genAi.getKnowledgeBaseMode() != null
                && !genAi.getKnowledgeBaseMode().needsVectorSetup()) {
            return false;
        }
        TurSNRankingMode mode = modeOf(turSNSite);
        if (!mode.isHybrid()) {
            return false;
        }
        return StringUtils.hasText(resolveEmbeddingModelId(turSNSite))
                && StringUtils.hasText(globalSettingsService.getDefaultEmbeddingStoreId());
    }

    /**
     * T513 / §XXVIII.9 — the embedding model this site indexes and queries
     * through: its per-site {@link TurSNSiteGenAi#getEmbeddingModelId() domain
     * override} when set, otherwise the Global Settings platform default.
     */
    private String resolveEmbeddingModelId(TurSNSite turSNSite) {
        TurSNSiteGenAi genAi = turSNSite.getTurSNSiteGenAi();
        if (genAi != null && StringUtils.hasText(genAi.getEmbeddingModelId())) {
            return genAi.getEmbeddingModelId();
        }
        return globalSettingsService.getDefaultEmbeddingModelId();
    }

    private static TurSNRankingMode modeOf(TurSNSite turSNSite) {
        TurSNSiteGenAi genAi = turSNSite.getTurSNSiteGenAi();
        return genAi != null && genAi.getSnRankingMode() != null
                ? genAi.getSnRankingMode()
                : TurSNRankingMode.LEGACY;
    }

    /**
     * Upserts the vector for one SN document. Called from the indexing pipeline
     * after the lexical index write succeeds, only for HYBRID_RRF sites.
     * Fail-open: errors are logged and swallowed so public indexing never breaks.
     */
    public void indexDocument(TurSNSite turSNSite, Locale locale, Map<String, Object> attributes) {
        if (!isEnabled(turSNSite) || attributes == null) {
            return;
        }
        String id = asString(attributes.get(TurSNFieldName.ID));
        if (!StringUtils.hasText(id)) {
            return;
        }
        String content = buildContent(attributes, embeddedFields(turSNSite));
        if (!StringUtils.hasText(content)) {
            return;
        }
        try {
            RagInfrastructure infra = infraFor(turSNSite);
            if (infra == null) {
                return;
            }
            Map<String, Object> metadata = new LinkedHashMap<>();
            if (locale != null) {
                metadata.put(META_LOCALE, locale.toString());
            }
            Optional.ofNullable(asString(attributes.get(TurSNFieldName.TYPE)))
                    .filter(StringUtils::hasText)
                    .ifPresent(type -> metadata.put(META_TYPE, type));
            // T1133 — the fields keys are partitioned by, so a partitioned key's
            // neighbour search can stay in its partition.
            for (String field : partitionFields()) {
                Optional.ofNullable(partitionValue(attributes.get(field)))
                        .ifPresent(value -> metadata.put(field, value));
            }
            Document doc = Document.builder().id(id).text(content).metadata(metadata).build();
            // Upsert. The Lucene store replaces a document by id in the same write
            // (T1452); other stores may not dedupe by id, so drop any prior copy first.
            if (!(infra.vectorStore() instanceof TurLuceneVectorStore)) {
                safeDelete(infra, List.of(id));
            }
            infra.vectorStore().add(List.of(doc));
        } catch (RuntimeException e) {
            log.warn("[SN-HYBRID] index of doc '{}' on site '{}' failed: {} — lexical index unaffected",
                    id, turSNSite.getName(), e.getMessage());
        }
    }

    /** Removes one document's vector by id. Fail-open. */
    public void deIndex(TurSNSite turSNSite, String id) {
        if (!isEnabled(turSNSite) || !StringUtils.hasText(id)) {
            return;
        }
        RagInfrastructure infra = infraFor(turSNSite);
        if (infra != null) {
            safeDelete(infra, List.of(id));
        }
    }

    /** Removes every vector of a given SN {@code type} (mirrors deIndexByType). Fail-open. */
    public void deIndexByType(TurSNSite turSNSite, String type) {
        if (!isEnabled(turSNSite) || !StringUtils.hasText(type)) {
            return;
        }
        try {
            RagInfrastructure infra = infraFor(turSNSite);
            if (infra != null) {
                infra.storeProvider().deleteByMetadata(infra.storeInstance(), infra.storeCredential(),
                        infra.collectionName(), META_TYPE, type);
            }
        } catch (RuntimeException e) {
            log.warn("[SN-HYBRID] deIndexByType '{}' on site '{}' failed: {}",
                    type, turSNSite.getName(), e.getMessage());
        }
    }

    /** Stage 1: index the BM25 page by id into {@code byId}, capturing 1-based lexical rank + hit docs. */
    private void indexBm25Page(List<TurSEResult> page, Map<String, TurSEResult> byId,
            Map<String, Integer> lexicalRank, List<Document> bm25Hits) {
        for (TurSEResult result : page) {
            String id = asString(result.getFields().get(TurSNFieldName.ID));
            if (StringUtils.hasText(id) && byId.putIfAbsent(id, result) == null) {
                lexicalRank.put(id, lexicalRank.size() + 1);
                bm25Hits.add(Document.builder().id(id).text("").build());
            }
        }
    }

    /** Stage 2: keep only vector hits already on the page, capturing 1-based semantic rank. */
    private List<Document> collectVectorHits(List<Document> vectorAll, Map<String, TurSEResult> byId,
            Map<String, Integer> semanticRank) {
        List<Document> vectorHits = new ArrayList<>();
        if (vectorAll != null) {
            for (Document d : vectorAll) {
                if (byId.containsKey(d.getId())
                        && !semanticRank.containsKey(d.getId())) {
                    semanticRank.put(d.getId(), vectorHits.size() + 1);
                    vectorHits.add(d);
                }
            }
        }
        return vectorHits;
    }

    /** Stage 2.5: capture 1-based fused rank + RRF score per id from the fused list. */
    private void rankFused(List<Document> fused, Map<String, Integer> fusedRank,
            Map<String, Double> rrfScore) {
        for (Document d : fused) {
            if (!fusedRank.containsKey(d.getId())) {
                fusedRank.put(d.getId(), fusedRank.size() + 1);
                rrfScore.put(d.getId(), d.getScore());
            }
        }
    }

    /**
     * Whether the site also opted into T1103 semantic recall: a hybrid site whose
     * {@link TurSNSiteGenAi#isSnSemanticRecall()} is on.
     */
    public boolean isSemanticRecallEnabled(TurSNSite turSNSite) {
        return isEnabled(turSNSite) && turSNSite.getTurSNSiteGenAi() != null
                && turSNSite.getTurSNSiteGenAi().isSnSemanticRecall();
    }

    public List<TurSEResult> fuse(TurSNSite turSNSite, Locale locale, String query, List<TurSEResult> page) {
        return fuse(turSNSite, locale, query, page, null);
    }

    /**
     * T1103 / §CXVI — {@link #fuse(TurSNSite, Locale, String, List)} with
     * <em>semantic recall</em>: when {@code recall} is given and the site opted
     * in, the vector hits that clear the site's similarity floor but are missing
     * from the lexical page (up to {@link #RECALL_MAX}) are hydrated through
     * {@code recall} and fused into the page, so a document sharing no word with
     * the query can still be returned. The caller decides when recall may run (it
     * cannot honour filters, so only on an unfiltered first page); a {@code null}
     * {@code recall} is the reorder-only behaviour.
     *
     * @param recall hydrates document ids into results, in any order, dropping
     *               ids that don't resolve; {@code null} disables recall
     */
    public List<TurSEResult> fuse(TurSNSite turSNSite, Locale locale, String query, List<TurSEResult> page,
            Function<List<String>, List<TurSEResult>> recall) {
        return fuse(turSNSite, locale, query, page, recall, null);
    }

    /** T1450 — a hybrid stage this long logs its breakdown at WARN, so a slow site says where. */
    static final long SLOW_STAGE_MS = 1_000;

    /**
     * T1450 — {@link #fuse(TurSNSite, Locale, String, List, Function)} that records
     * each stage's milliseconds in {@code timings} (when given) and logs them at
     * WARN when the whole stage took {@link #SLOW_STAGE_MS} or more. The stages
     * are {@code vector} (the query's embedding and the neighbour search),
     * {@code recall}, {@code rerank} and {@code expressions}; one that did not
     * run is absent.
     */
    List<TurSEResult> fuse(TurSNSite turSNSite, Locale locale, String query, List<TurSEResult> page,
            Function<List<String>, List<TurSEResult>> recall, Map<String, Long> timings) {
        Map<String, Long> stages = new LinkedHashMap<>();
        long start = System.nanoTime();
        try {
            return fuseTimed(turSNSite, locale, query, page, recall, stages);
        } finally {
            long total = (System.nanoTime() - start) / 1_000_000;
            if (timings != null) {
                timings.putAll(stages);
            }
            if (total >= SLOW_STAGE_MS && turSNSite != null) {
                log.warn("[SN-HYBRID] site '{}' spent {} ms in the hybrid stage: {}", turSNSite.getName(), total,
                        stages);
            }
        }
    }

    /** Runs {@code work}, adding the milliseconds it took to {@code stage}, even when it throws. */
    private static <T> T timed(Map<String, Long> stages, String stage, java.util.function.Supplier<T> work) {
        long start = System.nanoTime();
        try {
            return work.get();
        } finally {
            stages.merge(stage, (System.nanoTime() - start) / 1_000_000, Long::sum);
        }
    }

    /**
     * T1459 — how many neighbours the vector pass asks for: {@link #VECTOR_TOP_K} for a
     * page of that size or less, as before, and as many as the candidates past it, up to
     * {@link #VECTOR_TOP_K_MAX}, so a deep window is not ranked by keywords alone past 50.
     */
    static int vectorDepth(int candidates) {
        return Math.clamp(candidates, VECTOR_TOP_K, VECTOR_TOP_K_MAX);
    }

    private List<TurSEResult> fuseTimed(TurSNSite turSNSite, Locale locale, String query, List<TurSEResult> page,
            Function<List<String>, List<TurSEResult>> recall, Map<String, Long> stages) {
        boolean recallOn = recall != null && isSemanticRecallEnabled(turSNSite);
        if (!isEnabled(turSNSite) || page == null || !StringUtils.hasText(query)
                || nothingToFuse(page.size(), recallOn)) {
            return page;
        }
        try {
            RagInfrastructure infra = infraFor(turSNSite);
            if (infra == null) {
                return page;
            }
            // Stage 1 (retrieve): index the BM25 page by id, capturing 1-based lexical rank.
            Map<String, TurSEResult> byId = new LinkedHashMap<>();
            Map<String, Integer> lexicalRank = new LinkedHashMap<>();
            List<Document> bm25Hits = new ArrayList<>(page.size());
            indexBm25Page(page, byId, lexicalRank, bm25Hits);
            if (nothingToFuse(byId.size(), recallOn)) {
                return page;
            }
            // Stage 2 (fuse): vector pass over the per-site collection, restricted to
            // documents already on the page; fusion can only reorder what BM25 returned
            // (facets/pagination stay BM25-derived). Capture 1-based semantic rank.
            SearchRequest.Builder request = SearchRequest.builder()
                    .query(query)
                    .topK(vectorDepth(page.size()))
                    .similarityThreshold(0.0);
            // T1133 — a partitioned key's vector pass ranks only its partition's points,
            // so neither a recalled document nor the top-K depth comes from another one.
            // T1213 — and a caller's own filters (TurDslCallerFilters) the same way, so a
            // shared site's copilot neither recalls nor ranks another site's documents.
            Map<String, List<String>> vectorFilters = new LinkedHashMap<>(
                    com.viglet.turing.searchengine.dsl.TurDslCallerFilters.current());
            com.viglet.turing.auth.security.auth.TurApiKeyPartitionContext.current()
                    .ifPresent(partition -> vectorFilters.put(partition.field(), List.of(partition.value())));
            if (!vectorFilters.isEmpty()) {
                request.filterExpression(com.viglet.turing.rag.TurRagFilters.buildFilterExpression(vectorFilters));
            }
            // T1450 — "vector" is the query's embedding plus the nearest-neighbour search.
            List<Document> vectorAll = timed(stages, "vector",
                    () -> infra.vectorStore().similaritySearch(request.build()));
            // Stage 1.5 (recall, opt-in): bring in the vector hits the lexical page missed.
            Set<String> recalled = recallOn
                    ? timed(stages, "recall", () -> recallMissing(vectorAll, byId, recall, recallFloor(turSNSite)))
                    : Set.of();
            Map<String, Integer> semanticRank = new LinkedHashMap<>();
            List<Document> vectorHits = collectVectorHits(vectorAll, byId, semanticRank);
            if (vectorHits.isEmpty()) {
                return page;
            }
            List<Document> fused = weightedFuse(vectorHits, bm25Hits, vectorWeight(turSNSite), byId.size());
            Map<String, Integer> fusedRank = new LinkedHashMap<>();
            Map<String, Double> rrfScore = new LinkedHashMap<>();
            rankFused(fused, fusedRank, rrfScore);
            // Stage 3 (rerank, optional): re-order the fused page through the seam.
            TurSNRankingMode mode = modeOf(turSNSite);
            List<String> finalOrder = new ArrayList<>(fusedRank.keySet());
            boolean rerankApplied = false;
            TurRagRerankStrategyType rerankStrategy = null;
            if (mode.isRerank()) {
                rerankStrategy = globalSettingsService.getRagSnRerankStrategy();
                TurRagRerankStrategyType strategy = rerankStrategy;
                List<String> fusedOrder = finalOrder;
                List<String> rerankedOrder = timed(stages, "rerank", () -> rerank(strategy, query, fused, byId,
                        fusedOrder, embeddedFields(turSNSite)));
                if (rerankedOrder != null) {
                    finalOrder = rerankedOrder;
                    rerankApplied = true;
                }
            }
            // Build the reordered page and attach the per-result ranking explanation.
            List<TurSEResult> reordered = new ArrayList<>(page.size());
            for (String id : finalOrder) {
                TurSEResult result = byId.remove(id);
                if (result == null) {
                    continue;
                }
                attachExplanation(result, mode,
                        new RankBreakdown(lexicalRank.get(id), semanticRank.get(id),
                                fusedRank.get(id), rrfScore.get(id), reordered.size() + 1,
                                recalled.contains(id)),
                        rerankApplied, rerankStrategy);
                reordered.add(result);
            }
            // Any page result the pipeline didn't cover (shouldn't happen) keeps order at the tail.
            reordered.addAll(byId.values());
            return turSNSite.getTurSNSiteGenAi().isSnHybridRankingExpressions()
                    ? timed(stages, "expressions", () -> applyRankingExpressions(turSNSite, reordered))
                    : reordered;
        } catch (RuntimeException e) {
            log.warn("[SN-HYBRID] pipeline on site '{}' failed: {} — returning lexical order",
                    turSNSite.getName(), e.getMessage());
            return page;
        }
    }

    /**
     * T1449 — on a site that opted in, the ranking expressions applied once more to
     * the fused (and reranked) page through {@link TurHybridRankingBoost}, so a boost
     * is not capped at the lexical first place. Each boosted result's explanation
     * records the boost and the expressions that gave it, and every result's
     * {@code finalRank} is its position after the boost. Fail-open: a failure keeps
     * the fused order.
     */
    List<TurSEResult> applyRankingExpressions(TurSNSite turSNSite, List<TurSEResult> page) {
        TurSNSiteGenAi genAi = turSNSite.getTurSNSiteGenAi();
        if (genAi == null || !genAi.isSnHybridRankingExpressions() || siteSearchConfig == null
                || page.size() < 2 || !StringUtils.hasText(turSNSite.getId())) {
            return page;
        }
        try {
            List<com.viglet.turing.searchengine.spi.TurSERankingExpression> expressions =
                    siteSearchConfig.rankingExpressions(turSNSite.getId());
            if (expressions == null || expressions.isEmpty()) {
                return page;
            }
            Map<TurSEResult, TurHybridRankingBoost.Boost> boosts = new java.util.IdentityHashMap<>();
            List<TurSEResult> boosted = TurHybridRankingBoost.reorder(page, expressions,
                    siteSearchConfig.fieldTypes(turSNSite.getId()), System.currentTimeMillis(), boosts);
            for (int i = 0; i < boosted.size(); i++) {
                TurSEResult result = boosted.get(i);
                Map<String, Object> explain = result.getRankingExplanation();
                if (explain == null) {
                    continue;
                }
                explain.put("finalRank", i + 1);
                TurHybridRankingBoost.Boost boost = boosts.get(result);
                if (boost != null) {
                    explain.put("rankingBoost", Math.round(boost.value() * 1_000_000d) / 1_000_000d);
                    explain.put("rankingExpressions", boost.expressions());
                }
            }
            return boosted;
        } catch (RuntimeException e) {
            log.warn("[SN-HYBRID] ranking expressions on site '{}' failed: {} — keeping the fused order",
                    turSNSite.getName(), e.getMessage());
            return page;
        }
    }

    /**
     * T1103 — hydrates the vector hits that clear {@code floor} but are not on the
     * lexical page, best first and at most {@link #RECALL_MAX}, and adds them to
     * {@code byId}. A hit whose score is unknown is not recalled: without a score
     * nothing says it is related at all.
     *
     * @return the ids actually recalled (hydrated), so the explanation can mark them
     */
    private static Set<String> recallMissing(List<Document> vectorAll, Map<String, TurSEResult> byId,
            Function<List<String>, List<TurSEResult>> recall, double floor) {
        List<String> missing = missingIds(vectorAll, byId, floor);
        if (missing.isEmpty()) {
            return Set.of();
        }
        List<TurSEResult> hydrated = recall.apply(missing);
        Set<String> recalled = new LinkedHashSet<>();
        if (hydrated != null) {
            for (TurSEResult result : hydrated) {
                String id = idOf(result);
                if (id != null && missing.contains(id) && byId.putIfAbsent(id, result) == null) {
                    recalled.add(id);
                }
            }
        }
        return recalled;
    }

    /** The vector hits, best first, that clear {@code floor} and are not on the page, capped at {@link #RECALL_MAX}. */
    private static List<String> missingIds(List<Document> vectorAll, Map<String, TurSEResult> byId,
            double floor) {
        List<String> missing = new ArrayList<>();
        if (vectorAll == null) {
            return missing;
        }
        for (Document d : vectorAll) {
            String id = d.getId();
            boolean eligible = StringUtils.hasText(id) && !byId.containsKey(id) && !missing.contains(id)
                    && d.getScore() != null && d.getScore() >= floor;
            if (eligible) {
                missing.add(id);
            }
            if (missing.size() >= RECALL_MAX) {
                break;
            }
        }
        return missing;
    }

    private static String idOf(TurSEResult result) {
        return result == null || result.getFields() == null ? null
                : asString(result.getFields().get(TurSNFieldName.ID));
    }

    /** Fusion needs two documents, unless recall may still bring some in. */
    private static boolean nothingToFuse(int size, boolean recallOn) {
        return size < 2 && !recallOn;
    }

    private static double recallFloor(TurSNSite turSNSite) {
        Double floor = turSNSite.getTurSNSiteGenAi().getSnSemanticRecallMinScore();
        return floor != null && floor > 0.0 && floor <= 1.0 ? floor : DEFAULT_RECALL_MIN_SCORE;
    }

    /**
     * Re-orders the fused id list via the {@link TurRagReranker} seam. Builds
     * candidate documents whose text is rebuilt from the page result fields (so
     * the strategy has real content to judge), resolves a default chat model only
     * for the LLM strategy, and delegates to {@link TurRagReranker#reorder}.
     *
     * @return the reranked id order when it is a full permutation of the page, or
     *         {@code null} when reranking added no signal (caller keeps fused order)
     */
    private List<String> rerank(TurRagRerankStrategyType strategy, String query,
            List<Document> fused, Map<String, TurSEResult> byId, List<String> fusedOrder,
            List<String> fields) {
        // T517 — the LLM reranker rides the REASONING model lane (falls back to
        // the default LLM when the lane is unbound).
        ChatModel chatModel = strategy == TurRagRerankStrategyType.LLM
                ? defaultChatModelResolver.resolve(
                        com.viglet.turing.llm.lane.TurModelStage.RERANK).orElse(null)
                : null;
        List<Document> candidates = new ArrayList<>(fused.size());
        for (Document d : fused) {
            TurSEResult result = byId.get(d.getId());
            String text = result != null ? buildContent(result.getFields(), fields) : d.getText();
            candidates.add(Document.builder().id(d.getId()).text(text == null ? "" : text).build());
        }
        List<Document> reranked = reranker.reorder(chatModel, query, candidates);
        List<String> order = new ArrayList<>(reranked.size());
        for (Document d : reranked) {
            if (d.getId() != null && !order.contains(d.getId())) {
                order.add(d.getId());
            }
        }
        // Only adopt a complete permutation; otherwise keep the fused order.
        return order.size() == fusedOrder.size() ? order : null;
    }

    /**
     * The per-result rank signals that feed the "why this result ranked here"
     * breakdown: the lexical / semantic / fused input ranks, the RRF score and
     * the final position. Bundled so {@link #attachExplanation} stays below the
     * parameter threshold.
     */
    private record RankBreakdown(Integer lexicalRank, Integer semanticRank, Integer fusedRank,
            Double rrfScore, int finalRank, boolean recalled) {
    }

    /**
     * Attaches the "why this result ranked here" breakdown — objective signals
     * only (ranks + the RRF score), never any commercial weight.
     */
    private static void attachExplanation(TurSEResult result, TurSNRankingMode mode,
            RankBreakdown ranks, boolean rerankApplied, TurRagRerankStrategyType rerankStrategy) {
        Integer lexicalRank = ranks.lexicalRank();
        Integer semanticRank = ranks.semanticRank();
        Integer fusedRank = ranks.fusedRank();
        Double rrfScore = ranks.rrfScore();
        int finalRank = ranks.finalRank();
        Map<String, Object> explain = new LinkedHashMap<>();
        explain.put("pipeline", mode.name());
        if (lexicalRank != null) {
            explain.put("lexicalRank", lexicalRank);
        }
        if (semanticRank != null) {
            explain.put("semanticRank", semanticRank);
        }
        if (fusedRank != null) {
            explain.put("fusedRank", fusedRank);
        }
        if (rrfScore != null) {
            explain.put("rrfScore", Math.round(rrfScore * 1_000_000d) / 1_000_000d);
        }
        explain.put("finalRank", finalRank);
        if (ranks.recalled()) {
            // T1103 — on the page only because semantic recall brought it in.
            explain.put("semanticRecall", true);
        }
        if (rerankApplied) {
            if (rerankStrategy != null) {
                explain.put("rerankStrategy", rerankStrategy.name());
            }
            if (fusedRank != null) {
                explain.put("rerankerDelta", fusedRank - finalRank);
            }
        }
        result.setRankingExplanation(explain);
    }

    /**
     * T384 / §XX.4 — vector-neighbor retrieval: returns the ids of the documents
     * most semantically similar to a seed document, ordered by similarity
     * descending, excluding the seed itself. The seed's content is rebuilt from
     * {@code seedAttributes} (same {@link #buildContent} the indexing path uses)
     * and embedded against the per-site {@code sn_<siteId>} collection.
     *
     * <p>This is the semantic half of the public similar-documents endpoint and
     * the primitive {@code T390} (multi-source duplicate clustering) builds on.
     * Fail-open: any failure (no embedding model, store unavailable, embedding
     * error) returns an empty list so the caller can degrade to lexical MLT.
     *
     * @param turSNSite      the HYBRID_RRF site
     * @param seedAttributes the seed document's field map (must include its id)
     * @param topK           maximum number of neighbor ids to return
     * @return up to {@code topK} neighbor ids, seed excluded; empty on any failure
     */
    public List<String> findNeighbors(TurSNSite turSNSite, Map<String, Object> seedAttributes, int topK) {
        return findScoredNeighbors(turSNSite, seedAttributes, topK, 0.0).stream()
                .map(TurSNScoredNeighbor::id)
                .toList();
    }

    /**
     * T390 / §XX.10 — scored vector-neighbor retrieval: the same machinery as
     * {@link #findNeighbors} but it keeps the per-neighbor similarity score and
     * applies a minimum-similarity cut-off, so a caller can tell "near-identical"
     * (duplicate clustering) apart from merely "related" (similar documents).
     *
     * <p>Neighbors are returned ordered by similarity descending, seed excluded.
     * The {@code minSimilarity} cut-off is applied both as the store's
     * {@link SearchRequest#getSimilarityThreshold()} (so capable stores prune
     * server-side) and defensively in this method against each
     * {@link Document#getScore()}. A neighbor whose score is unknown ({@code null})
     * is kept only when {@code minSimilarity <= 0} — so any positive threshold
     * conservatively excludes scoreless hits rather than wrongly merging them.
     *
     * <p>Fail-open: any failure (no embedding model, store unavailable, embedding
     * error) returns an empty list.
     *
     * @param turSNSite      the HYBRID_RRF site
     * @param seedAttributes the seed document's field map (must include its id)
     * @param topK           maximum number of neighbors to return
     * @param minSimilarity  the minimum similarity score a neighbor must clear
     * @return up to {@code topK} scored neighbors, seed excluded; empty on any failure
     */
    public List<TurSNScoredNeighbor> findScoredNeighbors(TurSNSite turSNSite,
            Map<String, Object> seedAttributes, int topK, double minSimilarity) {
        return findScoredNeighbors(turSNSite, seedAttributes, topK, minSimilarity, null).orElse(List.of());
    }

    /**
     * T1133 — {@link #findScoredNeighbors(TurSNSite, Map, int, double)} confined to
     * {@code partition}: only points written with the partition's value come back.
     * Empty (not an empty list) when the search found no point of the partition
     * at all, not even the seed's own: the collection was written before its points
     * carried the partition, and a reindex is what fills it.
     */
    public Optional<List<TurSNScoredNeighbor>> findScoredNeighbors(TurSNSite turSNSite,
            Map<String, Object> seedAttributes, int topK, double minSimilarity,
            com.viglet.turing.commons.se.TurSEPartition partition) {
        if (!isEnabled(turSNSite) || seedAttributes == null || topK < 1) {
            return Optional.of(List.of());
        }
        String seedId = asString(seedAttributes.get(TurSNFieldName.ID));
        String content = buildContent(seedAttributes, embeddedFields(turSNSite));
        if (!StringUtils.hasText(content)) {
            return Optional.of(List.of());
        }
        try {
            RagInfrastructure infra = infraFor(turSNSite);
            if (infra == null) {
                return Optional.of(List.of());
            }
            org.springframework.ai.vectorstore.filter.Filter.Expression filter = partition == null ? null
                    : com.viglet.turing.rag.TurRagFilters.buildFilterExpression(
                            Map.of(partition.field(), List.of(partition.value())));
            // T1453 — an indexed seed's own stored vector, where the store can read one: no embed.
            Optional<float[]> stored = storedVector(infra, seedId);
            List<Document> hits;
            if (stored.isPresent()) {
                hits = ((TurStoredVectorSearch) infra.vectorStore()).similaritySearch(stored.get(), topK + 1,
                        Math.max(0.0, minSimilarity), filter);
            } else {
                SearchRequest.Builder request = SearchRequest.builder()
                        .query(content)
                        .topK(topK + 1)
                        .similarityThreshold(Math.max(0.0, minSimilarity));
                if (filter != null) {
                    request.filterExpression(filter);
                }
                hits = infra.vectorStore().similaritySearch(request.build());
            }
            if (hits == null || hits.isEmpty()) {
                return partition != null ? Optional.empty() : Optional.of(List.of());
            }
            return Optional.of(collectNeighbors(hits, seedId, topK, minSimilarity));
        } catch (RuntimeException e) {
            log.warn("[SN-HYBRID] neighbors of doc '{}' on site '{}' failed: {} — degrading to lexical",
                    seedId, turSNSite.getName(), e.getMessage());
            return Optional.of(List.of());
        }
    }

    /**
     * T1453 — {@link #findScoredNeighbors(TurSNSite, Map, int, double)} for every
     * seed of a page at once, keyed by seed id. On a store that reads its own
     * vectors ({@link TurStoredVectorSearch}) an indexed seed embeds nothing, and
     * the seeds that have no vector yet are embedded in one batched call; any other
     * store runs the text search once per seed. Fail-open per seed: a seed whose
     * lookup failed maps to an empty list or is absent.
     */
    @Override
    public Map<String, List<TurSNScoredNeighbor>> findScoredNeighbors(TurSNSite turSNSite,
            List<Map<String, Object>> seeds, int topK, double minSimilarity) {
        Map<String, List<TurSNScoredNeighbor>> bySeed = new LinkedHashMap<>();
        if (!isEnabled(turSNSite) || seeds == null || seeds.isEmpty() || topK < 1) {
            return bySeed;
        }
        RagInfrastructure infra;
        try {
            infra = infraFor(turSNSite);
        } catch (RuntimeException e) {
            log.warn("[SN-HYBRID] neighbours on site '{}' failed: {}", turSNSite.getName(), e.getMessage());
            return bySeed;
        }
        if (infra == null) {
            return bySeed;
        }
        if (!(infra.vectorStore() instanceof TurStoredVectorSearch search)) {
            return neighboursBySeedText(turSNSite, seeds, topK, minSimilarity);
        }
        Map<String, float[]> vectors = seedVectors(turSNSite, infra, seeds);
        double threshold = Math.max(0.0, minSimilarity);
        vectors.forEach((id, vector) -> {
            try {
                bySeed.put(id, collectNeighbors(search.similaritySearch(vector, topK + 1, threshold, null), id,
                        topK, minSimilarity));
            } catch (RuntimeException e) {
                log.warn("[SN-HYBRID] neighbours of doc '{}' on site '{}' failed: {}", id, turSNSite.getName(),
                        e.getMessage());
                bySeed.put(id, List.of());
            }
        });
        return bySeed;
    }

    /** T1453 — the text search once per seed, for a store that cannot read its own vectors. */
    private Map<String, List<TurSNScoredNeighbor>> neighboursBySeedText(TurSNSite turSNSite,
            List<Map<String, Object>> seeds, int topK, double minSimilarity) {
        Map<String, List<TurSNScoredNeighbor>> bySeed = new LinkedHashMap<>();
        for (Map<String, Object> seed : seeds) {
            String id = seedId(seed);
            if (StringUtils.hasText(id) && !bySeed.containsKey(id)) {
                bySeed.put(id, findScoredNeighbors(turSNSite, seed, topK, minSimilarity));
            }
        }
        return bySeed;
    }

    private static String seedId(Map<String, Object> seed) {
        return seed == null ? null : asString(seed.get(TurSNFieldName.ID));
    }

    /**
     * T1453 — each seed's vector: the stored one where the collection holds the
     * seed, else its text embedded, all such texts in one call.
     */
    private Map<String, float[]> seedVectors(TurSNSite turSNSite, RagInfrastructure infra,
            List<Map<String, Object>> seeds) {
        Map<String, float[]> vectors = new LinkedHashMap<>();
        Map<String, String> toEmbed = new LinkedHashMap<>();
        List<String> fields = embeddedFields(turSNSite);
        for (Map<String, Object> seed : seeds) {
            String id = seedId(seed);
            if (!StringUtils.hasText(id) || vectors.containsKey(id) || toEmbed.containsKey(id)) {
                continue;
            }
            Optional<float[]> stored = storedVector(infra, id);
            String content = stored.isPresent() ? null : buildContent(seed, fields);
            if (stored.isPresent()) {
                vectors.put(id, stored.get());
            } else if (StringUtils.hasText(content)) {
                toEmbed.put(id, content);
            }
        }
        if (!toEmbed.isEmpty() && infra.embeddingModel() != null) {
            vectors.putAll(embedBatch(turSNSite, infra, toEmbed));
        }
        return vectors;
    }

    /** T1453 — the texts of {@code toEmbed} embedded in one call, by seed id; empty on failure. */
    private static Map<String, float[]> embedBatch(TurSNSite turSNSite, RagInfrastructure infra,
            Map<String, String> toEmbed) {
        Map<String, float[]> vectors = new LinkedHashMap<>();
        try {
            List<float[]> embedded = infra.embeddingModel().embed(new ArrayList<>(toEmbed.values()));
            List<String> ids = new ArrayList<>(toEmbed.keySet());
            for (int i = 0; embedded != null && i < Math.min(ids.size(), embedded.size()); i++) {
                if (embedded.get(i) != null) {
                    vectors.put(ids.get(i), embedded.get(i));
                }
            }
        } catch (RuntimeException e) {
            log.warn("[SN-HYBRID] embedding {} seed(s) on site '{}' failed: {}", toEmbed.size(),
                    turSNSite.getName(), e.getMessage());
        }
        return vectors;
    }

    /** T1453 — the vector the store holds for {@code id}; empty where it cannot read one. */
    private static Optional<float[]> storedVector(RagInfrastructure infra, String id) {
        if (!(infra.vectorStore() instanceof TurStoredVectorSearch search) || !StringUtils.hasText(id)) {
            return Optional.empty();
        }
        try {
            return search.storedVector(id);
        } catch (RuntimeException e) {
            log.debug("[SN-HYBRID] stored vector of '{}' not read: {}", id, e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Reduces raw vector hits to scored neighbors: skips the seed itself,
     * duplicates, and sub-threshold scores, capped at {@code topK}.
     */
    private List<TurSNScoredNeighbor> collectNeighbors(List<Document> hits, String seedId,
            int topK, double minSimilarity) {
        List<TurSNScoredNeighbor> neighbors = new ArrayList<>(Math.min(topK, hits.size()));
        List<String> seen = new ArrayList<>(neighbors.size());
        for (Document d : hits) {
            String id = d.getId();
            Double score = d.getScore();
            boolean eligible = StringUtils.hasText(id) && !id.equals(seedId) && !seen.contains(id)
                    && !(minSimilarity > 0.0 && (score == null || score < minSimilarity));
            if (eligible) {
                seen.add(id);
                neighbors.add(new TurSNScoredNeighbor(id, score));
                if (neighbors.size() >= topK) {
                    break;
                }
            }
        }
        return neighbors;
    }

    /** Drops the cached infrastructure for a site (e.g. after deleting it). */
    public void evict(String siteId) {
        infraCache.keySet().removeIf(k -> k.startsWith(siteId + "|"));
    }

    private RagInfrastructure infraFor(TurSNSite turSNSite) {
        String embeddingModelId = resolveEmbeddingModelId(turSNSite);
        String storeId = globalSettingsService.getDefaultEmbeddingStoreId();
        if (!StringUtils.hasText(embeddingModelId) || !StringUtils.hasText(storeId)) {
            return null;
        }
        // Key on the defaults too: changing the platform embedding model/store
        // produces a new key and a fresh (correctly-configured) infra.
        String key = "%s|%s|%s".formatted(turSNSite.getId(), embeddingModelId, storeId);
        return infraCache.computeIfAbsent(key, k -> ragContextBuilder
                .build(embeddingModelId, storeId, COLLECTION_PREFIX + turSNSite.getId())
                .orElse(null));
    }

    private void safeDelete(RagInfrastructure infra, List<String> ids) {
        try {
            infra.vectorStore().delete(ids);
        } catch (RuntimeException e) {
            log.debug("[SN-HYBRID] delete {} skipped: {}", ids, e.getMessage());
        }
    }

    /**
     * Builds the text fed to the embedding model. Prefers the human-meaningful
     * fields (title, abstract, text) and falls back to concatenating every
     * String-valued attribute, capped at {@link #MAX_EMBED_CHARS}.
     */
    static String buildContent(Map<String, Object> attributes) {
        return buildContent(attributes, List.of());
    }

    /**
     * T1105 — {@link #buildContent(Map)} over the fields a site names, in its
     * order; an empty list is the default title / abstract / text choice. Named
     * fields are taken as they are, with no fallback: a site naming only
     * {@code title} embeds the title and nothing else.
     */
    static String buildContent(Map<String, Object> attributes, List<String> fields) {
        if (!fields.isEmpty()) {
            StringBuilder named = new StringBuilder();
            fields.forEach(field -> appendField(named, attributes.get(field)));
            return cap(named.toString().trim());
        }
        StringBuilder sb = new StringBuilder();
        appendField(sb, attributes.get(TurSNFieldName.TITLE));
        appendField(sb, attributes.get(TurSNFieldName.ABSTRACT));
        appendField(sb, attributes.get(TurSNFieldName.TEXT));
        if (sb.isEmpty()) {
            attributes.forEach((k, v) -> {
                if (!TurSNFieldName.ID.equals(k) && !TurSNFieldName.URL.equals(k)) {
                    appendField(sb, v);
                }
            });
        }
        return cap(sb.toString().trim());
    }

    private static String cap(String content) {
        return content.length() > MAX_EMBED_CHARS ? content.substring(0, MAX_EMBED_CHARS) : content;
    }

    /** T1105 — the fields the site embeds, from its comma-separated setting; empty for the default. */
    static List<String> embeddedFields(TurSNSite turSNSite) {
        TurSNSiteGenAi genAi = turSNSite == null ? null : turSNSite.getTurSNSiteGenAi();
        if (genAi == null || !StringUtils.hasText(genAi.getSnEmbeddedFields())) {
            return List.of();
        }
        return java.util.Arrays.stream(genAi.getSnEmbeddedFields().split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
    }

    /** T1105 — the site's vector share of the blend, clamped to 0..1; 0.5 when unset. */
    static double vectorWeight(TurSNSite turSNSite) {
        TurSNSiteGenAi genAi = turSNSite == null ? null : turSNSite.getTurSNSiteGenAi();
        Double weight = genAi == null ? null : genAi.getSnHybridVectorWeight();
        if (weight == null || weight.isNaN()) {
            return DEFAULT_VECTOR_WEIGHT;
        }
        return Math.clamp(weight, 0.0, 1.0);
    }

    /**
     * T1105 — Reciprocal Rank Fusion with each list's {@code 1/(k+rank)} term
     * scaled by its share: {@code 2w} for the vector list, {@code 2(1-w)} for the
     * lexical one. At {@code w = 0.5} both factors are 1, which is plain RRF, so
     * the default delegates to the shared {@link TurRagRrf#fuse}; the ids, scores
     * and order are the same either way.
     */
    static List<Document> weightedFuse(List<Document> vectorHits, List<Document> bm25Hits, double vectorWeight,
            int topK) {
        if (vectorWeight == DEFAULT_VECTOR_WEIGHT) {
            return TurRagRrf.fuse(vectorHits, bm25Hits, topK);
        }
        Map<String, Double> scores = new LinkedHashMap<>();
        addRanks(scores, vectorHits, 2 * vectorWeight);
        addRanks(scores, bm25Hits, 2 * (1 - vectorWeight));
        return scores.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .limit(topK)
                .map(e -> Document.builder().id(e.getKey()).text("").score(e.getValue()).build())
                .toList();
    }

    private static void addRanks(Map<String, Double> scores, List<Document> hits, double factor) {
        for (int i = 0; i < hits.size(); i++) {
            scores.merge(hits.get(i).getId(), factor / (TurRagRrf.RRF_K + i + 1), Double::sum);
        }
    }

    private static void appendField(StringBuilder sb, Object value) {
        String text = asString(value);
        if (StringUtils.hasText(text)) {
            if (!sb.isEmpty()) {
                sb.append('\n');
            }
            sb.append(text);
        }
    }

    private static String asString(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof List<?> list) {
            return list.stream().filter(Objects::nonNull).map(Object::toString)
                    .reduce((a, b) -> a + " " + b).orElse(null);
        }
        return value.toString();
    }
}

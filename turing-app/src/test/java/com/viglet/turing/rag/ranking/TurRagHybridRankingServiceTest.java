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

import com.viglet.turing.sn.ranking.TurSNScoredNeighbor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import com.viglet.turing.commons.sn.field.TurSNFieldName;
import com.viglet.turing.llm.provider.store.lucene.TurLuceneVectorStore;
import com.viglet.turing.rag.TurRagContextBuilder;
import com.viglet.turing.rag.TurRagContextBuilder.RagInfrastructure;
import com.viglet.turing.rag.TurRagReranker;
import com.viglet.turing.shared.settings.TurRagRerankStrategyType;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.genai.TurSNRankingMode;
import com.viglet.turing.sn.persistence.model.genai.TurSNSiteGenAi;
import com.viglet.turing.searchengine.result.TurSEResult;
import com.viglet.turing.llm.TurDefaultChatModelResolver;
import com.viglet.turing.system.TurGlobalSettingsService;

/**
 * T383 / §XX.3 — unit coverage for the public-SN hybrid ranking service:
 * the opt-in gating, RRF reordering of a result page, and the fail-open
 * degradation back to lexical order.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.1
 */
@ExtendWith(MockitoExtension.class)
class TurRagHybridRankingServiceTest {

    @Mock
    private TurRagContextBuilder ragContextBuilder;
    @Mock
    private TurGlobalSettingsService globalSettingsService;
    @Mock
    private VectorStore vectorStore;
    @Mock
    private TurRagReranker reranker;
    @Mock
    private TurDefaultChatModelResolver defaultChatModelResolver;
    @Mock
    private com.viglet.turing.auth.persistence.repository.devtoken.TurDevTokenRepository devTokenRepository;
    @Mock
    private com.viglet.turing.searchengine.spi.TurSESiteSearchConfig siteSearchConfig;

    private TurRagHybridRankingService service;

    @BeforeEach
    void setUp() {
        service = new TurRagHybridRankingService(ragContextBuilder, globalSettingsService,
                reranker, defaultChatModelResolver, devTokenRepository, siteSearchConfig);
        lenient().when(globalSettingsService.getDefaultEmbeddingModelId()).thenReturn("emb-1");
        lenient().when(globalSettingsService.getDefaultEmbeddingStoreId()).thenReturn("store-1");
    }

    private TurSNSite siteWithMode(TurSNRankingMode mode) {
        TurSNSite site = new TurSNSite();
        site.setId("site-1");
        site.setName("catalog");
        if (mode != null) {
            TurSNSiteGenAi genAi = new TurSNSiteGenAi();
            genAi.setSnRankingMode(mode);
            site.setTurSNSiteGenAi(genAi);
        }
        return site;
    }

    private RagInfrastructure infra() {
        return new RagInfrastructure(vectorStore, null, null, null, null, "sn_site-1");
    }

    private TurSEResult result(String id) {
        return TurSEResult.builder().fields(Map.of(TurSNFieldName.ID, id)).build();
    }

    // ---- isEnabled gating -------------------------------------------------

    @Test
    void legacyModeIsNotEnabled() {
        assertThat(service.isEnabled(siteWithMode(TurSNRankingMode.LEGACY))).isFalse();
    }

    @Test
    void noGenAiBindingIsNotEnabled() {
        assertThat(service.isEnabled(siteWithMode(null))).isFalse();
    }

    @Test
    void hybridModeWithDefaultsConfiguredIsEnabled() {
        assertThat(service.isEnabled(siteWithMode(TurSNRankingMode.HYBRID_RRF))).isTrue();
    }

    @Test
    void vectorlessStructuredSiteIsNeverEnabledEvenWithHybridMode() {
        // T790 — even with HYBRID_RRF ranking and the platform defaults present, a
        // VECTORLESS_STRUCTURED site has no vectors: hybrid ranking must stay off so
        // the catalog runs the pure lexical path (and never touches the embedder).
        TurSNSite site = siteWithMode(TurSNRankingMode.HYBRID_RRF);
        site.getTurSNSiteGenAi().setKnowledgeBaseMode(
                com.viglet.turing.sn.persistence.model.genai.TurSNKnowledgeBaseMode.VECTORLESS_STRUCTURED);

        assertThat(service.isEnabled(site)).isFalse();
    }

    @Test
    void fuseOnVectorlessStructuredSiteReturnsPageUntouchedAndNeverBuildsInfra() {
        TurSNSite site = siteWithMode(TurSNRankingMode.HYBRID_RRF);
        site.getTurSNSiteGenAi().setKnowledgeBaseMode(
                com.viglet.turing.sn.persistence.model.genai.TurSNKnowledgeBaseMode.VECTORLESS_STRUCTURED);

        List<TurSEResult> page = List.of(result("A"), result("B"));
        List<TurSEResult> fused = service.fuse(site, Locale.ENGLISH, "query", page);

        assertThat(fused).isSameAs(page);
        verify(ragContextBuilder, never()).build(anyString(), anyString(), anyString());
    }

    @Test
    void hybridModeWithoutDefaultEmbeddingModelIsNotEnabled() {
        when(globalSettingsService.getDefaultEmbeddingModelId()).thenReturn("");
        assertThat(service.isEnabled(siteWithMode(TurSNRankingMode.HYBRID_RRF))).isFalse();
    }

    @Test
    void rerankModeWithDefaultsConfiguredIsEnabled() {
        assertThat(service.isEnabled(siteWithMode(TurSNRankingMode.HYBRID_RRF_RERANK))).isTrue();
    }

    // ---- T513 per-site domain embedding model override --------------------

    @Test
    void siteEmbeddingOverrideEnablesEvenWithoutGlobalDefault() {
        // No platform default embedding model, but the site picks its own — the
        // override short-circuits the global lookup, so isEnabled is still true.
        lenient().when(globalSettingsService.getDefaultEmbeddingModelId()).thenReturn("");
        TurSNSite site = siteWithMode(TurSNRankingMode.HYBRID_RRF);
        site.getTurSNSiteGenAi().setEmbeddingModelId("voyage-law");

        assertThat(service.isEnabled(site)).isTrue();
    }

    @Test
    void siteEmbeddingOverrideRoutesInfraThroughChosenModel() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(Document.builder().id("B").text("").build()));

        TurSNSite site = siteWithMode(TurSNRankingMode.HYBRID_RRF);
        site.getTurSNSiteGenAi().setEmbeddingModelId("voyage-law");

        service.fuse(site, Locale.ENGLISH, "query", List.of(result("A"), result("B")));

        // The per-site override id (not the global "emb-1") is the one used to build infra.
        verify(ragContextBuilder).build(eq("voyage-law"), anyString(), anyString());
    }

    /** T1133 — a partitioned key's vector pass ranks only its partition's points. */
    @Test
    void aPartitionedRequestsFusionSearchesOnlyItsPartition() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString())).thenReturn(Optional.of(infra()));
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(Document.builder().id("B").text("").build()));
        var request = new org.springframework.mock.web.MockHttpServletRequest();
        request.setAttribute(com.viglet.turing.auth.security.auth.TurApiKeyPartitionContext.class.getName(),
                new com.viglet.turing.commons.se.TurSEPartition("site_key", "blog-a"));
        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                new org.springframework.web.context.request.ServletRequestAttributes(request));
        try {
            service.fuse(siteWithMode(TurSNRankingMode.HYBRID_RRF), Locale.ENGLISH, "query",
                    List.of(result("A"), result("B")));
        } finally {
            org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        }

        ArgumentCaptor<SearchRequest> searched = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(searched.capture());
        assertThat(searched.getValue().getFilterExpression().toString()).contains("site_key").contains("blog-a");
    }

    /** T1459 — a window deeper than 50 asks the vector pass for every candidate. */
    @Test
    void aDeepWindowsVectorPassReachesItsLastCandidate() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString())).thenReturn(Optional.of(infra()));
        // The nearest vector hit is the 80th keyword result: only a pass deeper than 50 sees it.
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenAnswer(call -> {
            SearchRequest asked = call.getArgument(0);
            return asked.getTopK() >= 80 ? List.of(Document.builder().id("D80").text("").build()) : List.of();
        });
        List<TurSEResult> window = new ArrayList<>();
        for (int i = 1; i <= 100; i++) {
            window.add(result("D" + i));
        }

        List<TurSEResult> fused = service.fuse(siteWithMode(TurSNRankingMode.HYBRID_RRF), Locale.ENGLISH,
                "query", window);

        ArgumentCaptor<SearchRequest> searched = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(searched.capture());
        assertThat(searched.getValue().getTopK()).isEqualTo(100);
        assertThat(fused.getFirst().getFields()).containsEntry(TurSNFieldName.ID, "D80");
    }

    /** T1459 — a page of 50 or fewer asks for 50 neighbours, as before; the depth is capped. */
    @Test
    void aShortPageAsksForTheDefaultDepth() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString())).thenReturn(Optional.of(infra()));
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(Document.builder().id("B").text("").build()));
        List<TurSEResult> page = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            page.add(result(i == 2 ? "B" : "D" + i));
        }

        service.fuse(siteWithMode(TurSNRankingMode.HYBRID_RRF), Locale.ENGLISH, "query", page);

        ArgumentCaptor<SearchRequest> searched = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(searched.capture());
        assertThat(searched.getValue().getTopK()).isEqualTo(TurRagHybridRankingService.VECTOR_TOP_K);
        assertThat(TurRagHybridRankingService.vectorDepth(5000))
                .isEqualTo(TurRagHybridRankingService.VECTOR_TOP_K_MAX);
    }

    // ---- fuse reordering --------------------------------------------------

    @Test
    void fuseMovesVectorWinnerToTheFront() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        // BM25 order: A, B. Vector pass returns only B → RRF lifts B above A.
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(Document.builder().id("B").text("").build()));

        List<TurSEResult> page = List.of(result("A"), result("B"));
        List<TurSEResult> fused = service.fuse(siteWithMode(TurSNRankingMode.HYBRID_RRF),
                Locale.ENGLISH, "query", page);

        assertThat(fused).hasSize(2);
        assertThat(fused.get(0).getFields()).containsEntry(TurSNFieldName.ID, "B");
        assertThat(fused.get(1).getFields()).containsEntry(TurSNFieldName.ID, "A");
    }

    @Test
    void fusePreservesTheFullResultSet() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(Document.builder().id("C").text("").build(),
                        Document.builder().id("A").text("").build()));

        List<TurSEResult> page = List.of(result("A"), result("B"), result("C"));
        List<TurSEResult> fused = service.fuse(siteWithMode(TurSNRankingMode.HYBRID_RRF),
                Locale.ENGLISH, "query", page);

        assertThat(fused).extracting(r -> r.getFields().get(TurSNFieldName.ID))
                .containsExactlyInAnyOrder("A", "B", "C");
    }

    @Test
    void fuseIsNoOpWhenVectorPassReturnsNothingOnThePage() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(Document.builder().id("Z").text("").build()));

        List<TurSEResult> page = List.of(result("A"), result("B"));
        List<TurSEResult> fused = service.fuse(siteWithMode(TurSNRankingMode.HYBRID_RRF),
                Locale.ENGLISH, "query", page);

        assertThat(fused).isSameAs(page);
    }

    // ---- ranking explanation (T389) --------------------------------------

    @Test
    void fuseAttachesObjectiveRankingExplanation() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        // BM25 order: A, B. Vector pass returns only B → RRF lifts B above A.
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(Document.builder().id("B").text("").build()));

        List<TurSEResult> page = List.of(result("A"), result("B"));
        List<TurSEResult> fused = service.fuse(siteWithMode(TurSNRankingMode.HYBRID_RRF),
                Locale.ENGLISH, "query", page);

        // B is the vector winner → fusedRank/finalRank 1, lexicalRank 2, semanticRank 1.
        Map<String, Object> bExplain = fused.get(0).getRankingExplanation();
        assertThat(bExplain).containsEntry("pipeline", "HYBRID_RRF")
                .containsEntry("lexicalRank", 2)
                .containsEntry("semanticRank", 1)
                .containsEntry("fusedRank", 1)
                .containsEntry("finalRank", 1)
                .containsKey("rrfScore")
                // No rerank stage on HYBRID_RRF → no rerankerDelta, reranker untouched.
                .doesNotContainKey("rerankerDelta");
        verify(reranker, never()).reorder(any(), anyString(), anyList());
    }

    // ---- rerank stage (T389) ---------------------------------------------

    @Test
    void rerankStageReordersFusedPageAndRecordsDelta() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        // BM25: A, B. Vector returns only B → fused order [B, A].
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(Document.builder().id("B").text("").build()));
        // HTTP strategy → no chat model needed; reranker reverses the fused order → [A, B].
        when(globalSettingsService.getRagSnRerankStrategy())
                .thenReturn(TurRagRerankStrategyType.CROSS_ENCODER);
        when(reranker.reorder(any(), anyString(), anyList())).thenAnswer(inv -> {
            List<Document> candidates = inv.getArgument(2);
            List<Document> reversed = new ArrayList<>(candidates);
            Collections.reverse(reversed);
            return reversed;
        });

        List<TurSEResult> page = List.of(result("A"), result("B"));
        List<TurSEResult> ranked = service.fuse(siteWithMode(TurSNRankingMode.HYBRID_RRF_RERANK),
                Locale.ENGLISH, "query", page);

        assertThat(ranked).extracting(r -> r.getFields().get(TurSNFieldName.ID))
                .containsExactly("A", "B");
        // A was fusedRank 2, reranked to finalRank 1 → delta +1; strategy recorded.
        Map<String, Object> aExplain = ranked.get(0).getRankingExplanation();
        assertThat(aExplain).containsEntry("pipeline", "HYBRID_RRF_RERANK")
                .containsEntry("fusedRank", 2)
                .containsEntry("finalRank", 1)
                .containsEntry("rerankerDelta", 1)
                .containsEntry("rerankStrategy", "CROSS_ENCODER");
        // HTTP strategy must not resolve a chat model.
        verify(defaultChatModelResolver, never()).resolve();
    }

    @Test
    void rerankStageKeepsFusedOrderWhenRerankerNoOps() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(Document.builder().id("B").text("").build()));
        when(globalSettingsService.getRagSnRerankStrategy())
                .thenReturn(TurRagRerankStrategyType.CROSS_ENCODER);
        // Reranker fails open: returns the candidates unchanged (fused order [B, A]).
        when(reranker.reorder(any(), anyString(), anyList())).thenAnswer(inv -> inv.getArgument(2));

        List<TurSEResult> page = List.of(result("A"), result("B"));
        List<TurSEResult> ranked = service.fuse(siteWithMode(TurSNRankingMode.HYBRID_RRF_RERANK),
                Locale.ENGLISH, "query", page);

        assertThat(ranked).extracting(r -> r.getFields().get(TurSNFieldName.ID))
                .containsExactly("B", "A");
        // Rerank ran but changed nothing → delta 0 for the top result.
        assertThat(ranked.get(0).getRankingExplanation()).containsEntry("rerankerDelta", 0);
    }

    // ---- fail-open --------------------------------------------------------

    @Test
    void fuseOnLegacySiteReturnsPageUntouchedAndNeverBuildsInfra() {
        List<TurSEResult> page = List.of(result("A"), result("B"));
        List<TurSEResult> fused = service.fuse(siteWithMode(TurSNRankingMode.LEGACY),
                Locale.ENGLISH, "query", page);

        assertThat(fused).isSameAs(page);
        verify(ragContextBuilder, never()).build(anyString(), anyString(), anyString());
    }

    @Test
    void fuseDegradesToLexicalWhenInfraCannotBeBuilt() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.empty());

        List<TurSEResult> page = List.of(result("A"), result("B"));
        List<TurSEResult> fused = service.fuse(siteWithMode(TurSNRankingMode.HYBRID_RRF),
                Locale.ENGLISH, "query", page);

        assertThat(fused).isSameAs(page);
    }

    @Test
    void fuseDegradesToLexicalWhenVectorSearchThrows() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenThrow(new RuntimeException("store down"));

        List<TurSEResult> page = List.of(result("A"), result("B"));
        List<TurSEResult> fused = service.fuse(siteWithMode(TurSNRankingMode.HYBRID_RRF),
                Locale.ENGLISH, "query", page);

        assertThat(fused).isSameAs(page);
    }

    @Test
    void fuseSkipsSingleResultPage() {
        List<TurSEResult> page = List.of(result("A"));
        List<TurSEResult> fused = service.fuse(siteWithMode(TurSNRankingMode.HYBRID_RRF),
                Locale.ENGLISH, "query", page);

        assertThat(fused).isSameAs(page);
        verify(ragContextBuilder, never()).build(anyString(), anyString(), anyString());
    }

    // ---- semantic recall (T1103) -----------------------------------------

    private TurSNSite recallSite(Double floor) {
        TurSNSite site = siteWithMode(TurSNRankingMode.HYBRID_RRF);
        site.getTurSNSiteGenAi().setSnSemanticRecall(true);
        site.getTurSNSiteGenAi().setSnSemanticRecallMinScore(floor);
        return site;
    }

    private static Document hit(String id, Double score) {
        return Document.builder().id(id).text("").score(score).build();
    }

    /** Hydrates every asked id, recording what was asked. */
    private Function<List<String>, List<TurSEResult>> hydrator(List<List<String>> asked) {
        return ids -> {
            asked.add(ids);
            return ids.stream().map(this::result).toList();
        };
    }

    @Test
    void recallReturnsADocumentTheLexicalPageMissedEntirely() {
        // "trabalho com crianças" shares no word with "auxiliar de creche": BM25 finds
        // nothing, the vector pass ranks the job first, and recall brings it in.
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(hit("auxiliar-de-creche", 0.82)));
        List<List<String>> asked = new ArrayList<>();

        List<TurSEResult> fused = service.fuse(recallSite(null), Locale.of("pt", "BR"),
                "trabalho com crianças", List.of(), hydrator(asked));

        assertThat(fused).extracting(r -> r.getFields().get(TurSNFieldName.ID))
                .containsExactly("auxiliar-de-creche");
        assertThat(fused.get(0).getRankingExplanation())
                .containsEntry("semanticRecall", true)
                .containsEntry("semanticRank", 1)
                .doesNotContainKey("lexicalRank");
        assertThat(asked).containsExactly(List.of("auxiliar-de-creche"));
    }

    @Test
    void recallKeepsLexicalHitsAndAddsTheMissingOnes() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(hit("C", 0.9), hit("A", 0.8)));

        List<TurSEResult> fused = service.fuse(recallSite(null), Locale.ENGLISH, "query",
                List.of(result("A"), result("B")), hydrator(new ArrayList<>()));

        assertThat(fused).extracting(r -> r.getFields().get(TurSNFieldName.ID))
                .containsExactlyInAnyOrder("A", "B", "C");
        assertThat(fused).filteredOn(r -> r.getRankingExplanation().containsKey("semanticRecall"))
                .extracting(r -> r.getFields().get(TurSNFieldName.ID)).containsExactly("C");
    }

    @Test
    void recallSkipsHitsBelowTheFloorAndScorelessHits() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(hit("near", 0.75), hit("far", 0.65), hit("unknown", null)));
        List<List<String>> asked = new ArrayList<>();

        List<TurSEResult> fused = service.fuse(recallSite(0.7), Locale.ENGLISH, "query",
                List.of(), hydrator(asked));

        assertThat(fused).extracting(r -> r.getFields().get(TurSNFieldName.ID)).containsExactly("near");
        assertThat(asked).containsExactly(List.of("near"));
    }

    @Test
    void recallAsksForAtMostRecallMaxDocuments() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        List<Document> hits = new ArrayList<>();
        for (int i = 0; i < TurRagHybridRankingService.RECALL_MAX + 5; i++) {
            hits.add(hit("doc-" + i, 0.9));
        }
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(hits);
        List<List<String>> asked = new ArrayList<>();

        List<TurSEResult> fused = service.fuse(recallSite(null), Locale.ENGLISH, "query",
                List.of(), hydrator(asked));

        assertThat(fused).hasSize(TurRagHybridRankingService.RECALL_MAX);
        assertThat(asked.get(0)).hasSize(TurRagHybridRankingService.RECALL_MAX).startsWith("doc-0");
    }

    @Test
    void recallDropsIdsTheEngineCannotResolve() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(hit("stale", 0.9), hit("live", 0.85)));

        List<TurSEResult> fused = service.fuse(recallSite(null), Locale.ENGLISH, "query",
                List.of(), ids -> List.of(result("live")));

        assertThat(fused).extracting(r -> r.getFields().get(TurSNFieldName.ID)).containsExactly("live");
    }

    @Test
    void siteWithoutRecallSwitchRanksExactlyAsBeforeEvenWhenCallerOffersRecall() {
        // The switch is off: an empty lexical page stays empty, nothing is hydrated,
        // and the store is never asked.
        List<TurSEResult> page = List.of();
        List<List<String>> asked = new ArrayList<>();

        List<TurSEResult> fused = service.fuse(siteWithMode(TurSNRankingMode.HYBRID_RRF),
                Locale.ENGLISH, "trabalho com crianças", page, hydrator(asked));

        assertThat(fused).isSameAs(page);
        assertThat(asked).isEmpty();
        verify(ragContextBuilder, never()).build(anyString(), anyString(), anyString());
    }

    @Test
    void recallSwitchIsInertWhenTheCallerOffersNoHydrator() {
        // A filtered request or a later page: the caller passes no hydrator.
        List<TurSEResult> page = List.of(result("A"));

        List<TurSEResult> fused = service.fuse(recallSite(null), Locale.ENGLISH, "query", page, null);

        assertThat(fused).isSameAs(page);
        verify(ragContextBuilder, never()).build(anyString(), anyString(), anyString());
    }

    @Test
    void recallSwitchOnALegacySiteIsNotEnabled() {
        TurSNSite site = siteWithMode(TurSNRankingMode.LEGACY);
        site.getTurSNSiteGenAi().setSnSemanticRecall(true);

        assertThat(service.isSemanticRecallEnabled(site)).isFalse();
    }

    // ---- per-site tuning (T1105) -----------------------------------------

    private List<Object> fusedIds(Double weight) {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        // Lexical order A, B, C; vector order C, B, A — the two disagree completely.
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(hit("C", 0.9), hit("B", 0.8), hit("A", 0.7)));
        TurSNSite site = siteWithMode(TurSNRankingMode.HYBRID_RRF);
        site.getTurSNSiteGenAi().setSnHybridVectorWeight(weight);

        return service.fuse(site, Locale.ENGLISH, "query", List.of(result("A"), result("B"), result("C")))
                .stream().map(r -> r.getFields().get(TurSNFieldName.ID)).toList();
    }

    @Test
    void aVectorWeightOfOneOrdersThePageByVectorRankAlone() {
        assertThat(fusedIds(1.0)).containsExactly("C", "B", "A");
    }

    @Test
    void aVectorWeightOfZeroKeepsTheLexicalOrder() {
        assertThat(fusedIds(0.0)).containsExactly("A", "B", "C");
    }

    @Test
    void weightedFuseAtTheDefaultIsPlainRrf() {
        List<Document> vector = List.of(hit("C", null), hit("A", null));
        List<Document> lexical = List.of(hit("A", null), hit("B", null), hit("C", null));

        List<Document> weighted = TurRagHybridRankingService.weightedFuse(vector, lexical,
                TurRagHybridRankingService.DEFAULT_VECTOR_WEIGHT, 3);
        List<Document> plain = com.viglet.turing.rag.TurRagRrf.fuse(vector, lexical, 3);

        assertThat(weighted).extracting(Document::getId)
                .containsExactlyElementsOf(plain.stream().map(Document::getId).toList());
    }

    @Test
    void anUnsetOrOutOfRangeWeightFallsBackSafely() {
        TurSNSite site = siteWithMode(TurSNRankingMode.HYBRID_RRF);
        assertThat(TurRagHybridRankingService.vectorWeight(site)).isEqualTo(0.5);
        site.getTurSNSiteGenAi().setSnHybridVectorWeight(7.0);
        assertThat(TurRagHybridRankingService.vectorWeight(site)).isEqualTo(1.0);
        site.getTurSNSiteGenAi().setSnHybridVectorWeight(-1.0);
        assertThat(TurRagHybridRankingService.vectorWeight(site)).isEqualTo(0.0);
    }

    @Test
    void aSiteNamingOnlyTitleEmbedsNothingElse() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        TurSNSite site = siteWithMode(TurSNRankingMode.HYBRID_RRF);
        site.getTurSNSiteGenAi().setSnEmbeddedFields(" title ");

        service.indexDocument(site, Locale.ENGLISH, Map.of(TurSNFieldName.ID, "job-1",
                TurSNFieldName.TITLE, "Auxiliar de creche", TurSNFieldName.TEXT, "Cuidar de criancas"));

        org.mockito.ArgumentCaptor<List<Document>> added = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(vectorStore).add(added.capture());
        assertThat(added.getValue()).singleElement()
                .satisfies(doc -> assertThat(doc.getText()).isEqualTo("Auxiliar de creche"));
    }

    @Test
    void namedFieldsAreEmbeddedInTheSiteOrder() {
        String content = TurRagHybridRankingService.buildContent(Map.of(
                TurSNFieldName.TITLE, "Babá",
                "skills", List.of("primeiros socorros", "recreação"),
                TurSNFieldName.TEXT, "ignored"), List.of("skills", TurSNFieldName.TITLE));

        assertThat(content).isEqualTo("primeiros socorros recreação\nBabá");
    }

    @Test
    void embeddedFieldsParseTheCommaSeparatedSetting() {
        TurSNSite site = siteWithMode(TurSNRankingMode.HYBRID_RRF);
        assertThat(TurRagHybridRankingService.embeddedFields(site)).isEmpty();
        site.getTurSNSiteGenAi().setSnEmbeddedFields("title, description,,title ,skills");
        assertThat(TurRagHybridRankingService.embeddedFields(site))
                .containsExactly("title", "description", "skills");
    }

    // ---- indexing side-write ---------------------------------------------

    @Test
    void indexDocumentUpsertsVectorForHybridSite() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));

        service.indexDocument(siteWithMode(TurSNRankingMode.HYBRID_RRF), Locale.ENGLISH,
                Map.of(TurSNFieldName.ID, "doc-1", TurSNFieldName.TITLE, "Hello",
                        TurSNFieldName.TEXT, "World"));

        verify(vectorStore).delete(List.of("doc-1"));
        verify(vectorStore).add(any());
    }

    /** T1452 — the Lucene store replaces by id in the write, so no delete goes first. */
    @Test
    void indexDocumentOnTheLuceneStoreWritesWithoutDeletingFirst() {
        TurLuceneVectorStore lucene = mock(TurLuceneVectorStore.class);
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(new RagInfrastructure(lucene, null, null, null, null, "sn_site-1")));

        service.indexDocument(siteWithMode(TurSNRankingMode.HYBRID_RRF), Locale.ENGLISH,
                Map.of(TurSNFieldName.ID, "doc-1", TurSNFieldName.TITLE, "Hello"));

        verify(lucene).add(any());
        verify(lucene, never()).delete(anyList());
    }

    /** T1133 — a field some key is partitioned by goes onto the point, so neighbours can be confined. */
    @Test
    void indexDocumentWritesThePartitionFieldsKeysUse() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString())).thenReturn(Optional.of(infra()));
        when(devTokenRepository.findPartitionFields()).thenReturn(List.of("site_key", " "));

        service.indexDocument(siteWithMode(TurSNRankingMode.HYBRID_RRF), Locale.ENGLISH,
                Map.of(TurSNFieldName.ID, "doc-1", TurSNFieldName.TITLE, "Hello", "site_key", List.of("blog-a"),
                        "author", "ana"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Document>> added = ArgumentCaptor.forClass(List.class);
        verify(vectorStore).add(added.capture());
        assertThat(added.getValue().getFirst().getMetadata()).containsEntry("site_key", "blog-a")
                .doesNotContainKey("author");
    }

    @Test
    void aPartitionedNeighbourSearchIsFilteredAndSaysWhenThePartitionIsMissing() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString())).thenReturn(Optional.of(infra()));
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(Document.builder().id("doc-1").text("").score(1.0).build(),
                        Document.builder().id("doc-2").text("").score(0.95).build()))
                .thenReturn(List.of());
        var partition = new com.viglet.turing.commons.se.TurSEPartition("site_key", "blog-a");
        TurSNSite site = siteWithMode(TurSNRankingMode.HYBRID_RRF);
        Map<String, Object> seed = Map.of(TurSNFieldName.ID, "doc-1", TurSNFieldName.TITLE, "Data Science");

        assertThat(service.findScoredNeighbors(site, seed, 5, 0.9, partition)).hasValueSatisfying(
                neighbors -> assertThat(neighbors).extracting(TurSNScoredNeighbor::id).containsExactly("doc-2"));
        ArgumentCaptor<SearchRequest> searched = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(searched.capture());
        assertThat(searched.getValue().getFilterExpression().toString()).contains("site_key").contains("blog-a");

        assertThat(service.findScoredNeighbors(site, seed, 5, 0.9, partition)).isEmpty();
    }

    @Test
    void indexDocumentIsNoOpForLegacySite() {
        service.indexDocument(siteWithMode(TurSNRankingMode.LEGACY), Locale.ENGLISH,
                Map.of(TurSNFieldName.ID, "doc-1", TurSNFieldName.TEXT, "World"));

        verify(ragContextBuilder, never()).build(anyString(), anyString(), anyString());
        verify(vectorStore, never()).add(any());
    }

    // ---- vector-neighbor retrieval (T384) --------------------------------

    @Test
    void findNeighborsReturnsSimilarIdsExcludingSeed() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        // The seed (doc-1) is echoed back by the store and must be dropped.
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(
                        Document.builder().id("doc-1").text("").build(),
                        Document.builder().id("doc-2").text("").build(),
                        Document.builder().id("doc-3").text("").build()));

        List<String> neighbors = service.findNeighbors(siteWithMode(TurSNRankingMode.HYBRID_RRF),
                Map.of(TurSNFieldName.ID, "doc-1", TurSNFieldName.TITLE, "Data Science"), 5);

        assertThat(neighbors).containsExactly("doc-2", "doc-3");
    }

    @Test
    void findNeighborsHonoursTopKLimit() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(
                        Document.builder().id("a").text("").build(),
                        Document.builder().id("b").text("").build(),
                        Document.builder().id("c").text("").build()));

        List<String> neighbors = service.findNeighbors(siteWithMode(TurSNRankingMode.HYBRID_RRF),
                Map.of(TurSNFieldName.ID, "seed", TurSNFieldName.TITLE, "X"), 2);

        assertThat(neighbors).containsExactly("a", "b");
    }

    @Test
    void findNeighborsIsEmptyOnLegacySite() {
        List<String> neighbors = service.findNeighbors(siteWithMode(TurSNRankingMode.LEGACY),
                Map.of(TurSNFieldName.ID, "seed", TurSNFieldName.TITLE, "X"), 5);

        assertThat(neighbors).isEmpty();
        verify(ragContextBuilder, never()).build(anyString(), anyString(), anyString());
    }

    @Test
    void findNeighborsDegradesToEmptyWhenVectorSearchThrows() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenThrow(new RuntimeException("store down"));

        List<String> neighbors = service.findNeighbors(siteWithMode(TurSNRankingMode.HYBRID_RRF),
                Map.of(TurSNFieldName.ID, "seed", TurSNFieldName.TITLE, "X"), 5);

        assertThat(neighbors).isEmpty();
    }

    @Test
    void findNeighborsIsEmptyWhenSeedHasNoContent() {
        List<String> neighbors = service.findNeighbors(siteWithMode(TurSNRankingMode.HYBRID_RRF),
                Map.of(TurSNFieldName.ID, "seed", TurSNFieldName.URL, "http://ignored"), 5);

        assertThat(neighbors).isEmpty();
        verify(ragContextBuilder, never()).build(anyString(), anyString(), anyString());
    }

    // ---- scored vector-neighbor retrieval (T390) -------------------------

    @Test
    void findScoredNeighborsKeepsScoresAndExcludesSeed() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(
                        Document.builder().id("seed").text("").score(1.0).build(),
                        Document.builder().id("dup-1").text("").score(0.97).build(),
                        Document.builder().id("dup-2").text("").score(0.94).build()));

        List<TurSNScoredNeighbor> neighbors = service.findScoredNeighbors(
                siteWithMode(TurSNRankingMode.HYBRID_RRF),
                Map.of(TurSNFieldName.ID, "seed", TurSNFieldName.TITLE, "Course"), 5, 0.9);

        assertThat(neighbors).extracting(TurSNScoredNeighbor::id).containsExactly("dup-1", "dup-2");
        assertThat(neighbors).extracting(TurSNScoredNeighbor::score).containsExactly(0.97, 0.94);
    }

    @Test
    void findScoredNeighborsDropsHitsBelowThreshold() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(
                        Document.builder().id("dup-1").text("").score(0.95).build(),
                        Document.builder().id("related").text("").score(0.70).build()));

        List<TurSNScoredNeighbor> neighbors = service.findScoredNeighbors(
                siteWithMode(TurSNRankingMode.HYBRID_RRF),
                Map.of(TurSNFieldName.ID, "seed", TurSNFieldName.TITLE, "Course"), 5, 0.9);

        assertThat(neighbors).extracting(TurSNScoredNeighbor::id).containsExactly("dup-1");
    }

    @Test
    void findScoredNeighborsExcludesScorelessHitsUnderPositiveThreshold() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(infra()));
        // No score from the store → conservatively below any positive threshold.
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(Document.builder().id("dup-1").text("").build()));

        List<TurSNScoredNeighbor> neighbors = service.findScoredNeighbors(
                siteWithMode(TurSNRankingMode.HYBRID_RRF),
                Map.of(TurSNFieldName.ID, "seed", TurSNFieldName.TITLE, "Course"), 5, 0.9);

        assertThat(neighbors).isEmpty();
    }

    // ---- stored vectors and the page batch (T1453) ------------------------

    @Test
    void findScoredNeighborsSearchesFromTheSeedsStoredVectorWithoutEmbedding() {
        TurLuceneVectorStore lucene = mock(TurLuceneVectorStore.class);
        EmbeddingModel embeddingModel = mock(EmbeddingModel.class);
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(new RagInfrastructure(lucene, embeddingModel, null, null, null, "sn_site-1")));
        float[] stored = { 1f, 0f };
        when(lucene.storedVector("seed")).thenReturn(Optional.of(stored));
        when(lucene.similaritySearch(eq(stored), eq(6), eq(0.9), isNull()))
                .thenReturn(List.of(Document.builder().id("seed").text("").score(1.0).build(),
                        Document.builder().id("dup-1").text("").score(0.97).build()));

        List<TurSNScoredNeighbor> neighbors = service.findScoredNeighbors(
                siteWithMode(TurSNRankingMode.HYBRID_RRF),
                Map.of(TurSNFieldName.ID, "seed", TurSNFieldName.TITLE, "Course"), 5, 0.9);

        assertThat(neighbors).extracting(TurSNScoredNeighbor::id).containsExactly("dup-1");
        verify(lucene, never()).similaritySearch(any(SearchRequest.class));
        verifyNoInteractions(embeddingModel);
    }

    @Test
    void aPageOfSeedsReusesStoredVectorsAndEmbedsTheRestInOneCall() {
        TurLuceneVectorStore lucene = mock(TurLuceneVectorStore.class);
        EmbeddingModel embeddingModel = mock(EmbeddingModel.class);
        when(ragContextBuilder.build(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(new RagInfrastructure(lucene, embeddingModel, null, null, null, "sn_site-1")));
        float[] storedA = { 1f, 0f };
        float[] embeddedB = { 0f, 1f };
        float[] embeddedC = { 0.5f, 0.5f };
        when(lucene.storedVector("a")).thenReturn(Optional.of(storedA));
        when(lucene.storedVector("b")).thenReturn(Optional.empty());
        when(lucene.storedVector("c")).thenReturn(Optional.empty());
        when(embeddingModel.embed(List.of("Beta", "Gamma"))).thenReturn(List.of(embeddedB, embeddedC));
        when(lucene.similaritySearch(eq(storedA), anyInt(), anyDouble(), isNull()))
                .thenReturn(List.of(Document.builder().id("a-twin").text("").score(0.95).build()));
        when(lucene.similaritySearch(eq(embeddedB), anyInt(), anyDouble(), isNull())).thenReturn(List.of());
        when(lucene.similaritySearch(eq(embeddedC), anyInt(), anyDouble(), isNull()))
                .thenThrow(new RuntimeException("store down"));

        Map<String, List<TurSNScoredNeighbor>> bySeed = service.findScoredNeighbors(
                siteWithMode(TurSNRankingMode.HYBRID_RRF),
                List.of(Map.of(TurSNFieldName.ID, "a", TurSNFieldName.TITLE, "Alpha"),
                        Map.of(TurSNFieldName.ID, "b", TurSNFieldName.TITLE, "Beta"),
                        Map.of(TurSNFieldName.ID, "c", TurSNFieldName.TITLE, "Gamma"),
                        Map.of(TurSNFieldName.ID, "a", TurSNFieldName.TITLE, "Alpha")),
                5, 0.9);

        assertThat(bySeed.get("a")).extracting(TurSNScoredNeighbor::id).containsExactly("a-twin");
        assertThat(bySeed.get("b")).isEmpty();
        assertThat(bySeed.get("c")).isEmpty();
        // One embed call for the two seeds the store holds no vector for, none per result.
        verify(embeddingModel).embed(List.of("Beta", "Gamma"));
        verify(embeddingModel, never()).embed(anyString());
        verify(lucene, never()).similaritySearch(any(SearchRequest.class));
    }

    @Test
    void aPageOfSeedsOnAStoreThatCannotReadVectorsSearchesByTextPerSeed() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString())).thenReturn(Optional.of(infra()));
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(Document.builder().id("twin").text("").score(0.95).build()));

        Map<String, List<TurSNScoredNeighbor>> bySeed = service.findScoredNeighbors(
                siteWithMode(TurSNRankingMode.HYBRID_RRF),
                List.of(Map.of(TurSNFieldName.ID, "a", TurSNFieldName.TITLE, "Alpha"),
                        Map.of(TurSNFieldName.ID, "b", TurSNFieldName.TITLE, "Beta")),
                5, 0.9);

        assertThat(bySeed).containsOnlyKeys("a", "b");
        verify(vectorStore, times(2)).similaritySearch(any(SearchRequest.class));
    }

    @Test
    void aPageOfSeedsIsEmptyOnALegacySite() {
        assertThat(service.findScoredNeighbors(siteWithMode(TurSNRankingMode.LEGACY),
                List.of(Map.of(TurSNFieldName.ID, "a", TurSNFieldName.TITLE, "Alpha")), 5, 0.9)).isEmpty();
        verify(ragContextBuilder, never()).build(anyString(), anyString(), anyString());
    }

    // ---- content extraction ----------------------------------------------

    @Test
    void buildContentPrefersTitleAbstractText() {
        String content = TurRagHybridRankingService.buildContent(Map.of(
                TurSNFieldName.ID, "x",
                TurSNFieldName.TITLE, "Course",
                TurSNFieldName.ABSTRACT, "Short",
                TurSNFieldName.TEXT, "Body"));
        assertThat(content).isEqualTo("Course\nShort\nBody");
    }

    @Test
    void buildContentFallsBackToOtherFieldsWhenNoMainText() {
        String content = TurRagHybridRankingService.buildContent(Map.of(
                TurSNFieldName.ID, "x",
                TurSNFieldName.URL, "http://ignored",
                TurSNFieldName.AUTHOR, "Ada"));
        assertThat(content).isEqualTo("Ada");
    }

    @Test
    void buildContentJoinsListValues() {
        String content = TurRagHybridRankingService.buildContent(Map.of(
                TurSNFieldName.TITLE, List.of("A", "B")));
        assertThat(content).isEqualTo("A B");
    }

    // ---- T1449 ranking expressions after fusion ---------------------------

    private static final String EVENT_END = "event_end";

    private TurSEResult event(String id, String end) {
        return TurSEResult.builder().fields(Map.of(TurSNFieldName.ID, id, EVENT_END, end)).build();
    }

    /** Three news posts lead lexically and semantically; the one upcoming event is third. */
    private List<TurSEResult> fusedEventPage() {
        when(ragContextBuilder.build(anyString(), anyString(), anyString())).thenReturn(Optional.of(infra()));
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(
                Document.builder().id("A").text("").build(),
                Document.builder().id("B").text("").build(),
                Document.builder().id("C").text("").build(),
                Document.builder().id("D").text("").build()));
        String future = java.time.Instant.now().plus(java.time.Duration.ofDays(10)).toString();
        return List.of(event("A", "2014-05-01T00:00:00Z"), event("B", "2016-05-01T00:00:00Z"),
                event("C", future), event("D", "2018-05-01T00:00:00Z"));
    }

    private void upcomingExpression(float weight) {
        when(siteSearchConfig.rankingExpressions("site-1")).thenReturn(List.of(
                new com.viglet.turing.searchengine.spi.TurSERankingExpression("upcoming events", weight,
                        List.of(new com.viglet.turing.searchengine.spi.TurSERankingCondition(EVENT_END,
                                com.viglet.turing.searchengine.spi.TurSERankingCondition.Kind.IS,
                                "upcoming")))));
        when(siteSearchConfig.fieldTypes("site-1")).thenReturn(
                Map.of(EVENT_END, com.viglet.turing.commons.se.field.TurSEFieldType.DATE));
    }

    private static List<String> ids(List<TurSEResult> page) {
        return page.stream().map(r -> (String) r.getFields().get(TurSNFieldName.ID)).toList();
    }

    @Test
    void anOptedInSiteBoostsAnUpcomingEventPastTheFusedFirstPlace() {
        TurSNSite site = siteWithMode(TurSNRankingMode.HYBRID_RRF);
        site.getTurSNSiteGenAi().setSnHybridRankingExpressions(true);
        List<TurSEResult> page = fusedEventPage();
        upcomingExpression(5f);

        List<TurSEResult> ranked = service.fuse(site, Locale.ENGLISH, "talk", page);

        assertThat(ids(ranked)).containsExactly("C", "A", "B", "D");
        Map<String, Object> explain = ranked.get(0).getRankingExplanation();
        assertThat(explain).containsEntry("finalRank", 1).containsEntry("fusedRank", 3)
                .containsEntry("rankingExpressions", List.of("upcoming events"));
        assertThat((Double) explain.get("rankingBoost")).isGreaterThan(4.0);
        assertThat(ranked.get(1).getRankingExplanation()).containsEntry("finalRank", 2)
                .doesNotContainKey("rankingBoost");
    }

    @Test
    void aSiteThatDidNotOptInKeepsTheFusedOrderAndReadsNoExpressions() {
        TurSNSite site = siteWithMode(TurSNRankingMode.HYBRID_RRF);
        List<TurSEResult> page = fusedEventPage();

        List<TurSEResult> ranked = service.fuse(site, Locale.ENGLISH, "talk", page);

        assertThat(ids(ranked)).containsExactly("A", "B", "C", "D");
        verify(siteSearchConfig, never()).rankingExpressions(anyString());
    }

    /** T1450 — each stage that ran reports its milliseconds; one that did not is absent. */
    @Test
    void fuseReportsTheTimeOfEachStageThatRan() {
        when(globalSettingsService.getRagSnRerankStrategy()).thenReturn(TurRagRerankStrategyType.COHERE);
        TurSNSite site = siteWithMode(TurSNRankingMode.HYBRID_RRF_RERANK);
        List<TurSEResult> page = fusedEventPage();
        when(reranker.reorder(any(), anyString(), anyList())).thenAnswer(inv -> inv.getArgument(2));
        Map<String, Long> timings = new java.util.LinkedHashMap<>();

        service.fuse(site, Locale.ENGLISH, "talk", page, null, timings);

        assertThat(timings).containsOnlyKeys("vector", "rerank");
        assertThat(timings.values()).allMatch(ms -> ms >= 0);
    }

    @Test
    void theBoostRunsAfterRerankSoTheRerankerCannotUndoIt() {
        when(globalSettingsService.getRagSnRerankStrategy()).thenReturn(TurRagRerankStrategyType.COHERE);
        TurSNSite site = siteWithMode(TurSNRankingMode.HYBRID_RRF_RERANK);
        site.getTurSNSiteGenAi().setSnHybridRankingExpressions(true);
        List<TurSEResult> page = fusedEventPage();
        upcomingExpression(5f);
        // The reranker sends the event last.
        when(reranker.reorder(any(), anyString(), anyList())).thenReturn(List.of(
                Document.builder().id("A").text("").build(), Document.builder().id("B").text("").build(),
                Document.builder().id("D").text("").build(), Document.builder().id("C").text("").build()));

        List<TurSEResult> ranked = service.fuse(site, Locale.ENGLISH, "talk", page);

        assertThat(ids(ranked)).containsExactly("C", "A", "B", "D");
    }
}

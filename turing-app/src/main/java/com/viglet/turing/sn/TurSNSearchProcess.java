/*
 * Copyright (C) 2016-2022 the original author or authors.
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
package com.viglet.turing.sn;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import org.apache.commons.collections.CollectionUtils;
import org.jetbrains.annotations.NotNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import com.viglet.turing.sn.bean.TurSNSiteFilterQueryBean;
import com.viglet.turing.commons.se.TurSEParameters;
import com.viglet.turing.commons.se.result.spellcheck.TurSESpellCheckResult;
import com.viglet.turing.commons.se.similar.TurSESimilarResult;
import com.viglet.turing.commons.se.TurSEPartition;
import com.viglet.turing.commons.sn.TurSNConfig;
import com.viglet.turing.commons.sn.field.TurSNFieldName;
import com.viglet.turing.commons.sn.bean.TurSNFilterParams;
import com.viglet.turing.commons.sn.bean.TurSNSearchParams;
import com.viglet.turing.commons.sn.bean.TurSNSiteLocaleBean;
import com.viglet.turing.commons.sn.bean.TurSNSitePostParamsBean;
import com.viglet.turing.commons.sn.bean.TurSNSiteSearchBean;
import com.viglet.turing.commons.sn.bean.TurSNSiteSearchGroupBean;
import com.viglet.turing.commons.sn.bean.TurSNSiteSearchWidgetBean;
import com.viglet.turing.commons.sn.bean.TurSNSiteSpotlightDocumentBean;
import com.viglet.turing.commons.sn.bean.spellcheck.TurSNSiteSpellCheckBean;
import com.viglet.turing.commons.sn.field.TurSNFieldLabel;
import com.viglet.turing.commons.sn.search.TurSNParamType;
import com.viglet.turing.commons.sn.search.TurSNSiteSearchContext;
import com.viglet.turing.commons.utils.TurCommonsUtils;
import com.viglet.turing.sn.domain.TurSNSiteMetricAccessRepositoryPort;
import com.viglet.turing.sn.domain.TurSNSiteMetricAccessTermDomain;
import com.viglet.turing.observability.TurMeterNames;
import com.viglet.turing.observability.TurSearchPipelineObservation;
import com.viglet.turing.sn.persistence.dto.field.TurSNSiteFieldExtDto;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExt;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExtFacet;
import com.viglet.turing.sn.persistence.model.genai.TurSNSiteGenAi;
import com.viglet.turing.sn.persistence.model.locale.TurSNSiteLocale;
import com.viglet.turing.sn.persistence.model.metric.TurSNSearchOrigin;
import com.viglet.turing.sn.persistence.model.metric.TurSNSiteMetricAccess;
import com.viglet.turing.sn.persistence.repository.TurSNSiteRepository;
import com.viglet.turing.sn.persistence.repository.metric.TurSNSiteMetricAccessRepository;
import com.viglet.turing.searchengine.TurSNQueryRelaxer;
import com.viglet.turing.searchengine.TurSearchEnginePlugin;
import com.viglet.turing.searchengine.TurSearchEnginePluginFactory;
import com.viglet.turing.searchengine.facet.TurSEFacetResult;
import com.viglet.turing.searchengine.result.TurSEResult;
import com.viglet.turing.searchengine.result.TurSEResults;
import com.viglet.turing.sn.document.TurSNDocumentResponse;
import com.viglet.turing.sn.facet.TurSNFacetDefinition;
import com.viglet.turing.sn.facet.TurSNFacetDefinitionFactory;
import com.viglet.turing.sn.facet.TurSNFacetRenderer;
import com.viglet.turing.sn.facet.TurSNFacetTypeContext;
import com.viglet.turing.sn.pagination.TurSNPaginationBuilder;
import com.viglet.turing.sn.querycontext.TurSNQueryContextBuilder;
import com.viglet.turing.sn.manifest.TurSNManifestGenAi;
import com.viglet.turing.sn.ranking.TurSNHybridRankingService;
import com.viglet.turing.sn.snapshot.TurSNSiteSearchSnapshot;
import com.viglet.turing.sn.snapshot.TurSNSiteSearchSnapshotService;
import com.viglet.turing.sn.spotlight.TurSNSpotlightProcess;
import com.viglet.turing.searchengine.TurSEPaging;
import com.viglet.turing.sn.facet.TurSNEnabledFacets;
import com.viglet.turing.auth.security.auth.TurApiKeyPartitionContext;

import lombok.extern.slf4j.Slf4j;
import com.viglet.turing.sn.api.TurSNSiteRefs;

/**
 * @author Alexandre Oliveira
 * @since 0.3.6
 */
@Slf4j
@Component
public class TurSNSearchProcess {
        public static final String GROUP = "group";
        public static final String LANGUAGE = "language";
        private final TurSNSiteSearchSnapshotService snapshotService;
        private final TurSNSiteRepository turSNSiteRepository;
        private final TurSNSpotlightProcess turSNSpotlightProcess;
        private final TurSNSiteMetricAccessRepository turSNSiteMetricAccessRepository;
        private final TurSNSiteMetricAccessRepositoryPort turSNSiteMetricAccessRepositoryPort;
        private final boolean metricsEnabled;
        private final TurSearchEnginePluginFactory searchEnginePluginFactory;
        private final TurSNEnabledFacets turSNEnabledFacets;
        private final TurSNFacetDefinitionFactory turSNFacetDefinitionFactory;
        private final TurSNFacetRenderer facetRenderer;
        private final TurSNPaginationBuilder paginationBuilder;
        private final TurSNDocumentResponse documentResponse;
        private final TurSNQueryContextBuilder queryContextBuilder;
        private final TurSearchPipelineObservation pipelineObservation;
        private final TurSNHybridRankingService hybridRankingService;
        private final TurSNDuplicateClusteringService duplicateClusteringService;

        public TurSNSearchProcess(TurSNSiteSearchSnapshotService snapshotService,
                        TurSNSiteRepository turSNSiteRepository,
                        TurSNSpotlightProcess turSNSpotlightProcess,
                        TurSNSiteMetricAccessRepository turSNSiteMetricAccessRepository,
                        TurSNSiteMetricAccessRepositoryPort turSNSiteMetricAccessRepositoryPort,
                        @Value("${turing.search.metrics.enabled:false}") boolean metricsEnabled,
                        TurSearchEnginePluginFactory searchEnginePluginFactory,
                        TurSNEnabledFacets turSNEnabledFacets,
                        TurSNFacetDefinitionFactory turSNFacetDefinitionFactory,
                        TurSNFacetRenderer facetRenderer,
                        TurSNPaginationBuilder paginationBuilder,
                        TurSNDocumentResponse documentResponse,
                        TurSNQueryContextBuilder queryContextBuilder,
                        TurSearchPipelineObservation pipelineObservation,
                        TurSNHybridRankingService hybridRankingService,
                        TurSNDuplicateClusteringService duplicateClusteringService) {
                this.snapshotService = snapshotService;
                this.turSNSiteRepository = turSNSiteRepository;
                this.turSNSpotlightProcess = turSNSpotlightProcess;
                this.turSNSiteMetricAccessRepository = turSNSiteMetricAccessRepository;
                this.turSNSiteMetricAccessRepositoryPort = turSNSiteMetricAccessRepositoryPort;
                this.metricsEnabled = metricsEnabled;
                this.searchEnginePluginFactory = searchEnginePluginFactory;
                this.turSNEnabledFacets = turSNEnabledFacets;
                this.turSNFacetDefinitionFactory = turSNFacetDefinitionFactory;
                this.facetRenderer = facetRenderer;
                this.paginationBuilder = paginationBuilder;
                this.documentResponse = documentResponse;
                this.queryContextBuilder = queryContextBuilder;
                this.pipelineObservation = pipelineObservation;
                this.hybridRankingService = hybridRankingService;
                this.duplicateClusteringService = duplicateClusteringService;
        }

        /**
         * The site entity, loaded fresh — deliberately NOT the snapshot's cached one
         * (T952 / §LXXI.2).
         *
         * <p>This is the genai/ann accessor: 22 call sites across 11 files take what
         * it returns and walk {@code turSNSiteGenAi -> turAIAgent} and past it, into
         * {@code agent.getLlmInstanceIds()} and {@code agent.getPersonaIds()}. Those two
         * are {@code LAZY} and are <em>not</em> covered by the snapshot query's two
         * fetch joins, so serving them off a detached instance cached in an earlier
         * request left them as proxies on a closed session — the failure mode Block
         * AC exists to end, and one the snapshot's own comment already documents one
         * lap of. Seven of those call sites also hand the entity straight to
         * {@code findByTurSNSiteAndLanguage}, which wants a managed one.
         *
         * <p>Loading here costs one indexed query per genai/ann request and buys
         * back a managed entity inside the caller's own session. Nothing in the
         * search path calls this method, so the search hot path is untouched — it
         * reads {@code snapshot.site()} directly.
         */
        public Optional<TurSNSite> getSNSite(String siteName) {
                return turSNSiteRepository.findByNameIgnoreCaseWithGenAi(siteName);
        }

        public boolean existsByTurSNSiteAndLanguage(String siteName, Locale locale) {
                return snapshotService.getSnapshot(siteName, locale)
                                .map(snap -> snap.allLocales().stream()
                                                .map(TurSNSiteSearchSnapshot.LocaleView::language)
                                                .anyMatch(l -> l != null && l.equals(locale)))
                                .orElse(false);
        }

        public List<String> latestSearches(String siteName, String locale, String userId,
                        int rows) {
                return snapshotService.getSnapshot(siteName, null)
                                .map(snap -> turSNSiteMetricAccessRepositoryPort
                                                .findLatestSearches(snap.siteId(), locale,
                                                                userId, PageRequest.of(0, rows))
                                                .stream()
                                                .map(TurSNSiteMetricAccessTermDomain::term)
                                                .toList())
                                .orElse(Collections.emptyList());
        }

        public TurSNSiteSearchBean search(TurSNSiteSearchContext context) {
                return pipelineObservation.record(TurMeterNames.STAGE_SEARCH_TOTAL,
                                () -> searchInternal(context, true));
        }

        /**
         * T1397 — the search without its metric row, for the cached read path: a
         * cache hit never runs the search, so the caller records every request
         * itself with {@link #recordSearch}, hit or miss, and the cached method
         * stays a pure read.
         */
        public TurSNSiteSearchBean searchUnrecorded(TurSNSiteSearchContext context) {
                return pipelineObservation.record(TurMeterNames.STAGE_SEARCH_TOTAL,
                                () -> searchInternal(context, false));
        }

        /**
         * T1397 — records a search answered by {@link #searchUnrecorded} (or the
         * cache in front of it) with the count its page carries, and this
         * request's own origin, user and opt-out, which the cache key may not
         * hold. A page with no query context (an unknown site) records nothing.
         */
        public void recordSearch(TurSNSiteSearchContext context, TurSNSiteSearchBean page) {
                if (page == null || page.getQueryContext() == null) {
                        return;
                }
                snapshotService.getSnapshot(context.getSiteName(), context.getLocale())
                                .ifPresent(snap -> populateMetrics(snap.site(), context,
                                                page.getQueryContext().getCount()));
        }

        /**
         * T1133 — binds the search to the partition of a shared site that the
         * request's API key is bound to. Every search path runs through here, and
         * the engines apply the partition as a filter on top of the request's own.
         */
        private static void applyPartition(TurSNSiteSearchContext context) {
                TurApiKeyPartitionContext.current()
                                .ifPresent(partition -> context.getTurSEParameters().setPartition(partition));
        }

        private static boolean isPartitioned(TurSNSiteSearchContext context) {
                return context.getTurSEParameters().getPartition() != null;
        }

        private TurSNSiteSearchBean searchInternal(TurSNSiteSearchContext context, boolean recorded) {
                applyPartition(context);
                Optional<TurSNSiteSearchSnapshot> snapOpt = snapshotService
                                .getSnapshot(context.getSiteName(), context.getLocale());
                if (snapOpt.isEmpty()) {
                        return new TurSNSiteSearchBean();
                }
                TurSNSiteSearchSnapshot snap = snapOpt.get();
                TurSearchEnginePlugin plugin = searchEnginePluginFactory.getPlugin(snap.pluginType());
                String typedQuery = context.getTurSEParameters().getQuery();
                RequestedPage requested = widenToCandidateWindow(context, snap);
                requestCollapse(context, snap);
                TurSEResults turSEResults;
                try {
                        Optional<TurSEResults> resultsOpt = plugin.retrieveSearchResults(context);
                        if (resultsOpt.isEmpty()) {
                                return new TurSNSiteSearchBean();
                        }
                        turSEResults = relaxIfNothingFound(context, snap, plugin, typedQuery,
                                        resultsOpt.get());
                } finally {
                        if (requested != null) {
                                requested.restore(context.getTurSEParameters());
                        }
                }
                applyHybridRanking(context, snap, turSEResults, requested);
                attachDuplicateClusters(context, snap, plugin, turSEResults);
                foldByKey(context, snap, turSEResults);
                return pipelineObservation.record(TurMeterNames.STAGE_SEARCH_RESPONSE,
                                () -> searchResponse(context, snap, plugin, turSEResults, recorded));
        }

        /**
         * T1176 — when the site opted in and a search found nothing with every
         * word required (the engine's own wildcard retry included), searches
         * again with the {@code typedQuery}'s main words ORed under a
         * minimum-should-match. Zero results is the only trigger; the relaxed
         * results are kept only when they found something, flagged
         * {@code relaxed} and carrying the query as typed. T1396 — a request can
         * ask for it where the site has not, so a client that relaxes a search
         * records the count it shows instead of the zero before it.
         */
        private TurSEResults relaxIfNothingFound(TurSNSiteSearchContext context,
                        TurSNSiteSearchSnapshot snap, TurSearchEnginePlugin plugin, String typedQuery,
                        TurSEResults results) {
                if (results.getNumFound() > 0 || !relaxRequested(context, snap)) {
                        return results;
                }
                // T1488 — a colon naming none of the site's fields is text (Name: Subtitle).
                Optional<String> mainWords = TurSNQueryRelaxer.relax(typedQuery, context.getLocale(),
                                snap.enabledFields() == null ? List.of()
                                                : snap.enabledFields().stream()
                                                                .map(TurSNSiteSearchSnapshot.FieldExtView::name)
                                                                .filter(java.util.Objects::nonNull).toList());
                if (mainWords.isEmpty()) {
                        return results;
                }
                TurSEParameters params = context.getTurSEParameters();
                String query = params.getQuery();
                params.setQuery(mainWords.get());
                params.setRelaxedMatch(true);
                try {
                        Optional<TurSEResults> relaxed = plugin.retrieveSearchResults(context);
                        if (relaxed.isEmpty() || relaxed.get().getNumFound() == 0) {
                                return results;
                        }
                        relaxed.get().setRelaxed(true);
                        relaxed.get().setQueryString(typedQuery);
                        return relaxed.get();
                } finally {
                        params.setQuery(query);
                        params.setRelaxedMatch(false);
                }
        }

        /**
         * T1176 / T1396 — the close-match retry runs when the site turned it on
         * for every search, or this search asked for it.
         */
        static boolean relaxRequested(TurSNSiteSearchContext context, TurSNSiteSearchSnapshot snap) {
                return TurSNUtils.isTrue(snap.site().getRelaxNoResults())
                                || Optional.ofNullable(context.getTurSNSitePostParamsBean())
                                                .map(TurSNSitePostParamsBean::isRelaxNoResults)
                                                .orElse(false);
        }

        /**
         * T1176 — whether the engine's spell-check suggestion is worth showing.
         * Not when the relaxed retry matched the query's words, which are then
         * indexed, nor when the suggestion is the query itself told apart only by
         * case, punctuation or spacing: a question came back as its own "did you
         * mean".
         */
        static boolean offersSpellCheck(TurSNSiteSearchContext context, TurSEResults results) {
                TurSESpellCheckResult spellCheck = results.getSpellCheck();
                if (spellCheck == null) {
                        return false;
                }
                if (results.isRelaxed()) {
                        return false;
                }
                return !spellCheck.isCorrected() || !normalizedWords(spellCheck.getCorrectedText())
                                .equals(normalizedWords(context.getTurSEParameters().getQuery()));
        }

        private static String normalizedWords(String text) {
                return text == null ? ""
                                : String.join(" ", text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")).strip();
        }

        /**
         * T383 / §XX.3 — when the site opted into {@code HYBRID_RRF} and the
         * request is a relevance-sorted, ungrouped keyword query, reorder the
         * lexical result page by fusing BM25 with a vector ranking via RRF.
         * T1454 — with a candidate window ({@code requested}) the window is
         * reordered instead and the requested page cut from it.
         * Pagination stays BM25-derived, and facet counts too unless semantic
         * recall added documents (T1103/T1105); explicit sorts and the
         * match-all ({@code *}) query are left untouched. No-op (and never
         * throws) for legacy sites — fusion itself is fail-open.
         */
        private void applyHybridRanking(TurSNSiteSearchContext context,
                        TurSNSiteSearchSnapshot snap, TurSEResults turSEResults, RequestedPage requested) {
                // T1454 — a page past the candidate window keeps the engine's order.
                boolean pastWindow = requested == null && candidateWindow(snap) > 0;
                if (pastWindow || !hybridApplies(context, snap) || turSEResults.getResults() == null) {
                        if (requested != null) {
                                requested.cut(turSEResults, turSEResults.getResults(), Set.of());
                        }
                        return;
                }
                String query = context.getTurSEParameters().getQuery();
                List<TurSEResult> engineResults = turSEResults.getResults();
                // T1454 — the window is fused, and what the engine returned past it keeps its order.
                List<TurSEResult> page = requested == null ? engineResults
                                : engineResults.subList(0, Math.min(requested.window(), engineResults.size()));
                AtomicReference<List<TurSEFacetResult>> recalledFacets = new AtomicReference<>();
                long start = System.nanoTime();
                List<TurSEResult> fused = hybridRankingService.fuse(snap.site(),
                                context.getLocale(), query, page, recallFor(context, snap, recalledFacets));
                // T1450 — queryContext.responseTime counts the hybrid stage, not the engine alone.
                turSEResults.setElapsedTime(turSEResults.getElapsedTime()
                                + (System.nanoTime() - start) / 1_000_000);
                // T1103 — recalled documents were not counted by the engine.
                int recalled = fused.size() - page.size();
                if (recalled > 0) {
                        turSEResults.setNumFound(turSEResults.getNumFound() + recalled);
                        // T1105 — nor by its facets.
                        turSEResults.setFacetResults(addFacetCounts(turSEResults.getFacetResults(),
                                        recalledFacets.get()));
                }
                if (requested == null) {
                        turSEResults.setResults(fused);
                        return;
                }
                List<TurSEResult> ordered = new ArrayList<>(fused);
                ordered.addAll(engineResults.subList(page.size(), engineResults.size()));
                requested.cut(turSEResults, ordered, idsOf(engineResults));
        }

        /**
         * T383 — hybrid ranking runs on a relevance-sorted, ungrouped keyword
         * query of a site that opted in; explicit sorts and the match-all
         * ({@code *}) query keep the engine's order.
         */
        private boolean hybridApplies(TurSNSiteSearchContext context, TurSNSiteSearchSnapshot snap) {
                if (!hybridRankingService.isEnabled(snap.site())) {
                        return false;
                }
                String query = context.getTurSEParameters().getQuery();
                String sort = context.getTurSEParameters().getSort();
                boolean relevanceSort = sort == null || sort.isBlank()
                                || "relevance".equalsIgnoreCase(sort);
                return relevanceSort && query != null && !query.trim().equals("*")
                                && !TurSEPaging.hasGroup(context.getTurSEParameters());
        }

        /**
         * T1454 — when the site set a hybrid candidate window and the requested
         * page starts inside it, asks the engine for the window's results instead
         * of the page's, so hybrid ranking orders the same candidates whatever
         * {@code rows} is; the page is cut from them afterwards. {@code null}, with
         * the request untouched, when there is no window or the page starts past
         * it, where the engine's order stands.
         */
        private RequestedPage widenToCandidateWindow(TurSNSiteSearchContext context,
                        TurSNSiteSearchSnapshot snap) {
                int window = candidateWindow(snap);
                if (window <= 0 || !hybridApplies(context, snap)) {
                        return null;
                }
                TurSEParameters params = context.getTurSEParameters();
                int size = pageSize(params.getRows(), snap.site().getRowsPerPage());
                Integer currentPage = params.getCurrentPage();
                int pageNumber = currentPage != null && currentPage > 0 ? currentPage : 1;
                long first = (long) (pageNumber - 1) * size;
                if (first >= window) {
                        return null;
                }
                RequestedPage requested = new RequestedPage(currentPage, params.getRows(), pageNumber,
                                (int) first, size, window);
                params.setCurrentPage(1);
                params.setRows(Math.max(window, (int) first + size));
                return requested;
        }

        /** T1454 — the site's hybrid candidate window, 0 when it has none. */
        private static int candidateWindow(TurSNSiteSearchSnapshot snap) {
                TurSNSiteGenAi genAi = snap.site().getTurSNSiteGenAi();
                return genAi == null ? 0
                                : Math.min(genAi.getSnHybridCandidateWindow(),
                                                TurSNManifestGenAi.MAX_HYBRID_CANDIDATE_WINDOW);
        }

        /** The page size an engine resolves: the request's rows, else the site's, else 10. */
        private static int pageSize(Integer rows, Integer rowsPerPage) {
                if (rows != null && rows > 0) {
                        return rows;
                }
                return rowsPerPage != null && rowsPerPage > 0 ? rowsPerPage : 10;
        }

        private static Set<String> idsOf(List<TurSEResult> results) {
                Set<String> ids = new HashSet<>();
                for (TurSEResult result : results) {
                        Object id = result.getFields() == null ? null : result.getFields().get(TurSNFieldName.ID);
                        if (id != null) {
                                ids.add(id.toString());
                        }
                }
                return ids;
        }

        /**
         * T1454 — the page a request asked for while the engine was asked for the
         * hybrid candidate window: the parameters to put back, and where the page
         * lies in the window's order.
         *
         * @param currentPage the request's own page parameter, {@code null} kept
         * @param rows        the request's own rows parameter, {@code null} kept
         * @param pageNumber  the page, 1-based
         * @param first       the 0-based offset of the page's first result
         * @param size        the page size, the site's rows per page when the
         *                    request named none
         * @param window      the number of results hybrid ranking reorders
         */
        record RequestedPage(Integer currentPage, Integer rows, int pageNumber, int first, int size,
                        int window) {

                void restore(TurSEParameters params) {
                        params.setCurrentPage(currentPage);
                        params.setRows(rows);
                }

                /**
                 * Sets the requested page from {@code ordered}, the window's results in
                 * their final order: the results in positions {@code first} to
                 * {@code first + size}, counted over the engine's documents only. A
                 * document semantic recall brought in (not in {@code engineIds}, and
                 * recalled on page one alone) is kept on that page where fusion put it,
                 * as without a window. Paging metadata is the request's again.
                 */
                void cut(TurSEResults results, List<TurSEResult> ordered, Set<String> engineIds) {
                        List<TurSEResult> page = new ArrayList<>(size);
                        int position = 0;
                        for (TurSEResult result : ordered == null ? List.<TurSEResult>of() : ordered) {
                                Object id = result.getFields() == null ? null
                                                : result.getFields().get(TurSNFieldName.ID);
                                boolean recalled = !engineIds.isEmpty() && id != null
                                                && !engineIds.contains(id.toString());
                                if (recalled) {
                                        if (first == 0) {
                                                page.add(result);
                                        }
                                        continue;
                                }
                                if (position >= first && position < first + size) {
                                        page.add(result);
                                }
                                position++;
                        }
                        results.setResults(page);
                        results.setStart(first);
                        results.setLimit(size);
                        results.setCurrentPage(pageNumber);
                        results.setPageCount((int) Math.ceil(results.getNumFound() / (double) size));
                }
        }

        /**
         * T1103 / §CXVI — hydrates semantically recalled ids through the site's
         * engine, or {@code null} (no recall) past the first page, which must not
         * repeat what page one recalled. An engine that can restrict a search to ids
         * runs {@link #restrictedSearch}, so the request's own filters bind the
         * recalled documents and (T1105) its facet pass counts exactly them, kept in
         * {@code facets}. Any other engine reads the ids directly on an unfiltered
         * request, and recalls nothing under a filter it could not apply.
         */
        private Function<List<String>, List<TurSEResult>> recallFor(TurSNSiteSearchContext context,
                        TurSNSiteSearchSnapshot snap, AtomicReference<List<TurSEFacetResult>> facets) {
                TurSEParameters params = context.getTurSEParameters();
                Integer currentPage = params.getCurrentPage();
                if (currentPage != null && currentPage > 1) {
                        return null;
                }
                TurSearchEnginePlugin plugin = searchEnginePluginFactory.getPlugin(snap.pluginType());
                if (plugin.supportsIdRestriction()) {
                        return ids -> restrictedSearch(plugin, context, ids)
                                        .map(results -> {
                                                facets.set(results.getFacetResults());
                                                return results.getResults();
                                        })
                                        .orElse(List.of());
                }
                // T1133 — an unrestricted read would ignore the partition too.
                if (hasFilters(params.getTurSNFilterParams()) || params.getPartition() != null) {
                        return null;
                }
                TurSNSiteLocale siteLocale = TurSNDuplicateClusteringService.resolveLocale(snap,
                                context.getLocale());
                if (siteLocale == null) {
                        return null;
                }
                return ids -> plugin.getStoredDocumentsByIds(TurSNSiteRefs.toSE(siteLocale), ids).stream()
                                .map(fields -> TurSEResult.builder().fields(fields).build())
                                .toList();
        }

        /**
         * T1132 — the ids among {@code ids} that {@code filters} and {@code partition}
         * admit, asked of the engine with the search's own filter semantics. Empty
         * when the engine answers nothing.
         */
        static java.util.Set<String> admittedIds(TurSearchEnginePlugin plugin, String siteName, Locale locale,
                        TurSNFilterParams filters, TurSEPartition partition, List<String> ids) {
                TurSEParameters params = new TurSEParameters(new TurSNSearchParams());
                params.setTurSNFilterParams(filters);
                params.setPartition(partition);
                return restrictedSearch(plugin, new TurSNSiteSearchContext(siteName, new TurSNConfig(), params,
                                locale, null), ids)
                                .map(results -> results.getResults().stream()
                                                .map(result -> result.getFields() == null ? null
                                                                : result.getFields().get(TurSNFieldName.ID))
                                                .filter(java.util.Objects::nonNull)
                                                .map(Object::toString)
                                                .collect(java.util.stream.Collectors.toSet()))
                                .orElse(java.util.Set.of());
        }

        /**
         * T1103 — the request's filters over a match-all query, restricted to
         * {@code ids}: what comes back is exactly the recalled documents the filter
         * admits. The filter params are copied, because the engine's search rules
         * write into the object they are given.
         */
        private static Optional<TurSEResults> restrictedSearch(TurSearchEnginePlugin plugin,
                        TurSNSiteSearchContext context, List<String> ids) {
                TurSEParameters original = context.getTurSEParameters();
                TurSNFilterParams filters = Optional.ofNullable(original.getTurSNFilterParams())
                                .orElseGet(() -> TurSNFilterParams.builder().build());
                TurSEParameters restricted = new TurSEParameters(new TurSNSearchParams());
                restricted.setQuery("*");
                restricted.setTurSNFilterParams(TurSNFilterParams.builder()
                                .defaultValues(copyOf(filters.getDefaultValues()))
                                .and(copyOf(filters.getAnd()))
                                .or(copyOf(filters.getOr()))
                                .operator(filters.getOperator())
                                .itemOperator(filters.getItemOperator())
                                .build());
                restricted.setFieldList(original.getFieldList());
                // T1250 — the recall pass leaves out the same facets.
                restricted.setExcludedFacets(original.getExcludedFacets());
                restricted.setCurrentPage(1);
                restricted.setRows(ids.size());
                restricted.setAutoCorrectionDisabled(1);
                restricted.setRestrictIds(ids);
                restricted.setPartition(original.getPartition());
                return plugin.retrieveSearchResults(new TurSNSiteSearchContext(context.getSiteName(),
                                context.getTurSNConfig(), restricted, context.getLocale(), context.getUri()));
        }

        /**
         * T1105 — the lexical facet counts plus the recall pass's, value by value.
         * The recall pass ran over the recalled documents only, none of which the
         * lexical search matched, so adding never counts a document twice. A facet or
         * value only the recalled documents carry is added as it came.
         */
        static List<TurSEFacetResult> addFacetCounts(List<TurSEFacetResult> lexical,
                        List<TurSEFacetResult> recalled) {
                if (CollectionUtils.isEmpty(recalled)) {
                        return lexical;
                }
                List<TurSEFacetResult> merged = new ArrayList<>(lexical == null ? List.of() : lexical);
                for (TurSEFacetResult facet : recalled) {
                        TurSEFacetResult target = merged.stream()
                                        .filter(existing -> Objects.equals(existing.getFacet(), facet.getFacet()))
                                        .findFirst()
                                        .orElse(null);
                        if (target == null) {
                                merged.add(facet);
                                continue;
                        }
                        facet.getTurSEFacetResultAttr().forEach((value, attr) -> target
                                        .getTurSEFacetResultAttr()
                                        .merge(value, attr, (mine, theirs) -> {
                                                mine.setCount(mine.getCount() + theirs.getCount());
                                                return mine;
                                        }));
                }
                return merged;
        }

        private static List<String> copyOf(List<String> values) {
                return values == null ? new ArrayList<>() : new ArrayList<>(values);
        }

        private static boolean hasFilters(TurSNFilterParams filters) {
                return filters != null && (!CollectionUtils.isEmpty(filters.getDefaultValues())
                                || !CollectionUtils.isEmpty(filters.getAnd())
                                || !CollectionUtils.isEmpty(filters.getOr()));
        }

        /**
         * T390 / §XX.10 — when the site turned duplicate clustering on and is on a
         * hybrid ranking mode (so a vector collection exists), attach to each result
         * its cluster of near-identical documents — the same real-world entity
         * arriving from many sources — with provenance, so the catalog can collapse
         * the duplicates. T1453 — its own switch ({@code snDuplicateClustering}), no
         * longer the MoreLikeThis toggle; the page-level lexical {@code widget.similar}
         * is left as-is. No-op (and never throws) on non-hybrid sites, so legacy
         * responses are unchanged.
         */
        private void attachDuplicateClusters(TurSNSiteSearchContext context,
                        TurSNSiteSearchSnapshot snap, TurSearchEnginePlugin plugin,
                        TurSEResults turSEResults) {
                TurSNSiteGenAi genAi = snap.site().getTurSNSiteGenAi();
                // T1133 — a cluster's members are looked up across the whole site.
                if (genAi == null || !genAi.isSnDuplicateClustering()
                                || CollectionUtils.isEmpty(turSEResults.getResults())
                                || isPartitioned(context)) {
                        return;
                }
                long start = System.nanoTime();
                duplicateClusteringService.attachClusters(snap, context.getLocale(), plugin,
                                turSEResults.getResults(),
                                TurSNDuplicateClusteringService.DEFAULT_THRESHOLD,
                                TurSNDuplicateClusteringService.DEFAULT_MAX_MEMBERS);
                // T1453 — queryContext.responseTime counts the clustering, as it does the hybrid stage.
                turSEResults.setElapsedTime(turSEResults.getElapsedTime()
                                + (System.nanoTime() - start) / 1_000_000);
        }

        /**
         * T1479 — when the site names key fields, the results on the page that share
         * a key value fold into one (see {@link TurSNKeyFold}), the others riding in
         * its {@code duplicateCluster}. A grouped response is left as is: its groups
         * are pages of their own. A key fold replaces a T390 cluster on its head,
         * since declared identity outranks a similarity guess. {@code numFound}
         * drops by the results folded away, so the count matches what the page shows.
         */
        static void foldByKey(TurSNSiteSearchContext context, TurSNSiteSearchSnapshot snap,
                        TurSEResults turSEResults) {
                List<String> keyFields = TurSNKeyFold.parseList(snap.site().getFoldKeyFields());
                if (keyFields.isEmpty() || CollectionUtils.isEmpty(turSEResults.getResults())
                                || TurSEPaging.hasGroup(context.getTurSEParameters())) {
                        return;
                }
                List<String> sourceOrder = TurSNKeyFold.parseList(snap.site().getFoldSourceOrder());
                List<TurSEResult> page = foldCollapsed(turSEResults.getResults(), sourceOrder);
                List<TurSEResult> folded = TurSNKeyFold.fold(page, keyFields, sourceOrder);
                if (page != turSEResults.getResults()) {
                        turSEResults.setResults(new ArrayList<>(page));
                }
                int removed = page.size() - folded.size();
                if (removed > 0) {
                        turSEResults.setResults(new ArrayList<>(folded));
                        turSEResults.setNumFound(Math.max(folded.size(),
                                        turSEResults.getNumFound() - removed));
                }
        }

        /**
         * T1479 — asks the engine to collapse the whole result set on the indexed
         * fold key when the site folds by key, so a work counts once in
         * {@code numFound} and in Solr's facets, and its copies on later pages fold
         * too. An engine that cannot collapse ignores it and the page fold stands.
         */
        static void requestCollapse(TurSNSiteSearchContext context, TurSNSiteSearchSnapshot snap) {
                if (!TurSNKeyFold.parseList(snap.site().getFoldKeyFields()).isEmpty()
                                && !TurSEPaging.hasGroup(context.getTurSEParameters())) {
                        context.getTurSEParameters().setCollapseField(TurSNKeyFold.FIELD);
                }
        }

        /**
         * T1479 — each result an engine collapsed others into becomes its group's
         * head, the member from the preferred source, at the result's place.
         *
         * @return the page itself when the engine collapsed nothing
         */
        private static List<TurSEResult> foldCollapsed(List<TurSEResult> page, List<String> sourceOrder) {
                if (page.stream().allMatch(result -> CollectionUtils.isEmpty(result.getCollapsedMembers()))) {
                        return page;
                }
                List<TurSEResult> folded = new ArrayList<>(page.size());
                for (TurSEResult result : page) {
                        List<TurSEResult> collapsed = result.getCollapsedMembers();
                        if (CollectionUtils.isEmpty(collapsed)) {
                                folded.add(result);
                                continue;
                        }
                        List<TurSEResult> group = new ArrayList<>(collapsed.size() + 1);
                        group.add(result);
                        group.addAll(collapsed);
                        result.setCollapsedMembers(null);
                        folded.add(TurSNKeyFold.foldGroup(group, sourceOrder));
                }
                return folded;
        }

        public List<Object> searchList(TurSNSiteSearchContext context) {
                applyPartition(context);
                context.getTurSNConfig().setHlEnabled(false);
                return snapshotService.getSnapshot(context.getSiteName(), context.getLocale())
                                .map(snap -> {
                                        TurSearchEnginePlugin plugin = searchEnginePluginFactory
                                                        .getPlugin(snap.pluginType());
                                        return plugin.retrieveSearchResults(context)
                                                        .map(turSEResults -> {
                                                                populateMetrics(snap.site(), context,
                                                                                turSEResults.getNumFound());
                                                                return documentResponse.responseList(context,
                                                                                turSEResults.getResults());
                                                        })
                                                        .orElse(Collections.<Object>emptyList());
                                })
                                .orElse(Collections.emptyList());
        }

        private TurSNSiteSearchBean searchResponse(TurSNSiteSearchContext context,
                        TurSNSiteSearchSnapshot snap,
                        TurSearchEnginePlugin plugin, TurSEResults turSEResults, boolean recorded) {
                TurSNSite turSNSite = snap.site();
                if (recorded) {
                        populateMetrics(turSNSite, context, turSEResults.getNumFound());
                }
                // T898 / §LXXI.1 — the snapshot holds FieldExtView records; the facet
                // contract still takes the entity, so it is rebuilt at this boundary.
                List<TurSNFacetDefinition> facetDefinitions = snap.enabledFields()
                                .stream()
                                .filter(view -> view.facet() == 1
                                                || snap.fieldIdsWithCustomFacets().contains(view.id()))
                                .map(view -> TurSNSiteSearchSnapshotService.toEntity(view, turSNSite))
                                .flatMap(field -> turSNFacetDefinitionFactory.fromField(field,
                                                context.getLocale(), facetLocalesFor(snap, field,
                                                                context.getLocale()))
                                                .stream())
                                .toList();
                List<TurSNSiteFieldExtDto> turSNSiteFieldExtDtoList = facetDefinitions.stream()
                                .map(TurSNFacetDefinition::toFacetFieldExtDto)
                                .toList();
                Map<String, TurSNSiteFieldExtDto> facetMap = setFacetMap(turSNSiteFieldExtDtoList);
                if (TurSEPaging.hasGroup(context.getTurSEParameters())) {
                        return getSearchBeanForGroup(context, snap, plugin, turSEResults,
                                        facetMap);
                }
                return getSearchBeanForResults(context, snap, plugin, turSEResults,
                                facetMap);
        }

        /**
         * T809 / §LVI.2 (Block BH) — the facet-label rows a facet definition is built
         * from. A configured label wins; when the field has no label row carrying text
         * (auto-created crawl/structured-feed fields have none) the synthetic row falls
         * back to {@code facetName}, then to a humanized field name, so the group header
         * never renders blank.
         */
        @NotNull
        private HashSet<TurSNSiteFieldExtFacet> facetLocalesFor(TurSNSiteSearchSnapshot snap,
                        TurSNSiteFieldExt field, Locale locale) {
                // T898 / §LXXI.1 — the snapshot caches FacetLabelView records now, so the
                // transient entity the TurSNFacetDefinition contract wants is built here
                // rather than served from the cache. Same builder the no-label fallback
                // below already used, and with the same absent id: the only reader of
                // these, TurSNFacetRenderer#groupLabel, matches locale and reads label.
                Set<TurSNSiteSearchSnapshot.FacetLabelView> labels = snap.facetLabelsByFieldId()
                                .getOrDefault(field.getId(), Collections.emptySet());
                return new HashSet<>(Collections.singletonList(labels.stream()
                                .filter(label -> label.label() != null
                                                && !label.label().isBlank())
                                .findFirst()
                                .map(label -> TurSNSiteFieldExtFacet.builder()
                                                .locale(label.locale()).label(label.label())
                                                .build())
                                .orElseGet(() -> TurSNSiteFieldExtFacet.builder().locale(locale)
                                                .label(TurSNFieldLabel.orHumanized(
                                                                field.getFacetName(),
                                                                field.getName()))
                                                .build())));
        }

        private TurSNSiteSearchBean getSearchBeanForResults(TurSNSiteSearchContext context,
                        TurSNSiteSearchSnapshot snap, TurSearchEnginePlugin plugin,
                        TurSEResults turSEResults, Map<String, TurSNSiteFieldExtDto> facetMap) {
                TurSNSite turSNSite = snap.site();
                return new TurSNSiteSearchBean()
                                .setResults(documentResponse.responseDocuments(context, plugin,
                                                turSNSite, facetMap, turSEResults.getResults()))
                                .setPagination(paginationBuilder.build(context.getUri(), turSEResults))
                                .setWidget(responseWidget(context, snap, facetMap, turSEResults))
                                .setQueryContext(queryContextBuilder.build(turSNSite, turSEResults,
                                                context.getLocale()));
        }

        private TurSNSiteSearchBean getSearchBeanForGroup(TurSNSiteSearchContext context,
                        TurSNSiteSearchSnapshot snap, TurSearchEnginePlugin plugin,
                        TurSEResults turSEResults, Map<String, TurSNSiteFieldExtDto> facetMap) {
                TurSNSite turSNSite = snap.site();
                return new TurSNSiteSearchBean()
                                .setGroups(responseGroups(context, plugin, turSNSite,
                                                facetMap, turSEResults))
                                .setWidget(responseWidget(context, snap, facetMap, turSEResults))
                                .setQueryContext(queryContextBuilder.build(turSNSite, turSEResults,
                                                context.getLocale()));
        }

        private List<TurSNSiteSearchGroupBean> responseGroups(TurSNSiteSearchContext context,
                        TurSearchEnginePlugin plugin, TurSNSite turSNSite,
                        Map<String, TurSNSiteFieldExtDto> facetMap, TurSEResults turSEResults) {
                List<TurSNSiteSearchGroupBean> turSNSiteSearchGroupBeans = new ArrayList<>();
                Optional.ofNullable(turSEResults.getGroups()).ifPresent(g -> g.forEach(group -> {
                        int lastItemOfFullPage = (int) group.getStart() + group.getLimit();
                        int firstItemOfFullPage = (int) group.getStart() + 1;
                        int count = (int) group.getNumFound();
                        int pageEnd = Math.min(lastItemOfFullPage, count);
                        turSNSiteSearchGroupBeans.add(new TurSNSiteSearchGroupBean()
                                        .setName(group.getName())
                                        .setCount((int) group.getNumFound())
                                        .setPageCount(group.getPageCount())
                                        .setPage(group.getCurrentPage()).setCount(count)
                                        .setPageEnd(pageEnd)
                                        .setPageStart(Math.min(firstItemOfFullPage, pageEnd))
                                        .setLimit(group.getLimit())
                                        .setPagination(paginationBuilder.build(
                                                        changeGroupURIForPagination(
                                                                        context.getUri(),
                                                                        group.getName()),
                                                        group))
                                        .setResults(documentResponse.responseDocuments(context,
                                                        plugin, turSNSite, facetMap,
                                                        group.getResults())));
                }));
                return turSNSiteSearchGroupBeans;
        }

        public void populateMetrics(TurSNSite turSNSite,
                        TurSNSiteSearchContext turSNSiteSearchContext, long numFound) {
                if (!turSNSiteSearchContext.getTurSEParameters().getQuery().trim().equals("*")
                                && useMetrics(turSNSiteSearchContext)) {
                        TurSNSiteMetricAccess turSNSiteMetricAccess = new TurSNSiteMetricAccess();
                        turSNSiteMetricAccess.setAccessDate(Instant.now());
                        turSNSiteMetricAccess.setLanguage(turSNSiteSearchContext.getLocale());
                        // T1298 / T1329 — personal data masked by the site's own setting.
                        turSNSiteMetricAccess.setTerm(com.viglet.turing.sn.api.TurSearchTermPrivacy.mask(
                                                        turSNSiteSearchContext.getTurSEParameters().getQuery(),
                                                        turSNSite.getMetricsMaskPersonalData()));
                        // T953 — the site is rebuilt from the cached view now, so the FK
                        // takes a managed reference by id rather than a transient
                        // instance. getReferenceById issues no query.
                        turSNSiteMetricAccess.setTurSNSite(
                                        turSNSiteRepository.getReferenceById(turSNSite.getId()));
                        turSNSiteMetricAccess.setNumFound(numFound);
                        // T1133 — a partitioned key's searches are its partition's metrics.
                        Optional.ofNullable(turSNSiteSearchContext.getTurSEParameters().getPartition())
                                        .ifPresent(partition -> turSNSiteMetricAccess
                                                        .setPartitionKey(partition.key()));
                        Optional.ofNullable(turSNSiteSearchContext.getTurSNSitePostParamsBean())
                                        .ifPresent(p -> {
                                                turSNSiteMetricAccess.setTargetingRules(Optional
                                                                .ofNullable(p.getTargetingRules())
                                                                .map(HashSet::new)
                                                                .orElse(new HashSet<>()));
                                                turSNSiteMetricAccess.setUserId(p.getUserId());
                                                // T1388 — where the search came from (a 404 page's).
                                                turSNSiteMetricAccess.setOrigin(TurSNSearchOrigin.clean(p.getOrigin()));
                                        });
                        // T1244 — recording a search never fails it: a metric row the
                        // database refuses is logged and the visitor still gets results.
                        try {
                                turSNSiteMetricAccessRepository.save(turSNSiteMetricAccess);
                        } catch (RuntimeException e) {
                                log.warn("Search metric for site {} not recorded: {}",
                                                turSNSite.getId(), e.getMessage());
                                log.debug("Search metric save failure", e);
                        }
                }
        }

        private boolean useMetrics(TurSNSiteSearchContext turSNSiteSearchContext) {
                if (!metricsEnabled) {
                        return false;
                }
                return Optional.ofNullable(turSNSiteSearchContext.getTurSNSitePostParamsBean())
                                .map(TurSNSitePostParamsBean::isPopulateMetrics).orElse(true);
        }

        private Map<String, TurSNSiteFieldExtDto> setFacetMap(
                        List<TurSNSiteFieldExtDto> turSNSiteFacetFieldExtList) {
                Map<String, TurSNSiteFieldExtDto> facetMap = new HashMap<>();
                turSNSiteFacetFieldExtList.forEach(turSNSiteFacetFieldExt -> {
                        facetMap.put(turSNSiteFacetFieldExt.getName(), turSNSiteFacetFieldExt);
                });

                return facetMap;
        }

        private TurSNSiteFilterQueryBean requestFilterQuery(List<String> fq) {
                List<String> facetsInFilterQueries = new ArrayList<>();
                List<String> filterQueryModified = new ArrayList<>();
                processFilterQuery(fq, facetsInFilterQueries, filterQueryModified);
                return new TurSNSiteFilterQueryBean()
                                .setFacetsInFilterQueries(facetsInFilterQueries)
                                .setItems(filterQueryModified);
        }

        private void processFilterQuery(List<String> fq, List<String> facetsInFilterQueries,
                        List<String> filterQueryModified) {
                if (!CollectionUtils.isEmpty(fq)) {
                        fq.forEach(filterQuery -> TurCommonsUtils.getKeyValueFromColon(filterQuery)
                                        .ifPresentOrElse(f -> {
                                                addFacetInFilterQuery(facetsInFilterQueries,
                                                                f.getKey());
                                                if (!f.getValue().startsWith("\"")
                                                                && !f.getValue().startsWith("[")) {
                                                        filterQueryModified.add("%s:\"%s\""
                                                                        .formatted(f.getKey(), f
                                                                                        .getValue()));
                                                }
                                        }, () -> filterQueryModified.add(filterQuery)));
                }
        }

        private void addFacetInFilterQuery(List<String> facetsInFilterQueries, String key) {
                if (!facetsInFilterQueries.contains(key)) {
                        facetsInFilterQueries.add(key);
                }
        }

        public List<String> requestTargetingRules(List<String> tr) {
                List<String> targetingRuleModified = new ArrayList<>();
                if (!CollectionUtils.isEmpty(tr)) {
                        tr.forEach(targetingRule -> TurCommonsUtils
                                        .getKeyValueFromColon(targetingRule).ifPresentOrElse(t -> {
                                                if (!t.getValue().startsWith("\"")
                                                                && !t.getValue().startsWith("[")) {
                                                        targetingRuleModified.add("%s:\"%s\""
                                                                        .formatted(t.getKey(), t
                                                                                        .getValue()));
                                                }
                                        }, () -> targetingRuleModified.add(targetingRule)));
                }
                return targetingRuleModified;
        }

        private TurSNSiteSearchWidgetBean responseWidget(TurSNSiteSearchContext context,
                        TurSNSiteSearchSnapshot snap,
                        Map<String, TurSNSiteFieldExtDto> facetMap, TurSEResults turSEResults) {
                return pipelineObservation.record(TurMeterNames.STAGE_WIDGET_BUILD,
                                () -> buildWidget(context, snap, facetMap, turSEResults));
        }

        private TurSNSiteSearchWidgetBean buildWidget(TurSNSiteSearchContext context,
                        TurSNSiteSearchSnapshot snap,
                        Map<String, TurSNSiteFieldExtDto> facetMap, TurSEResults turSEResults) {
                TurSNSite turSNSite = snap.site();
                List<String> facetsInFilterQueries = requestFilterQuery(context.getTurSEParameters()
                                .getTurSNFilterParams().getDefaultValues())
                                .getFacetsInFilterQueries();
                List<String> facetFieldsInFilterQuery = getFacetFieldsInFilterQuery(context, turSNSite);
                return new TurSNSiteSearchWidgetBean()
                                .setFacet(facetRenderer.responseFacet(context, turSNSite,
                                                facetsInFilterQueries, facetMap, turSEResults))
                                .setSecondaryFacet(facetRenderer.responseSecondaryFacet(context,
                                                turSNSite, facetsInFilterQueries, facetMap, turSEResults))
                                .setStructuredFacet(facetRenderer.responseStructuredFacet(context,
                                                turSNSite, facetsInFilterQueries, facetMap, turSEResults))
                                .setStructuredSecondaryFacet(facetRenderer.responseStructuredSecondaryFacet(
                                                context, turSNSite, facetsInFilterQueries, facetMap,
                                                turSEResults))
                                .setFacetToRemove(facetRenderer.responseFacetToRemove(context, turSNSite))
                                // T1133 — similar documents are found across the whole site.
                                .setSimilar(isPartitioned(context) ? Collections.emptyList()
                                                : responseMLT(turSNSite, turSEResults))
                                .setSpellCheck(offersSpellCheck(context, turSEResults)
                                                ? new TurSNSiteSpellCheckBean(context, turSEResults.getSpellCheck())
                                                : new TurSNSiteSpellCheckBean())
                                .setIcon(turSNSite.getIcon())
                                .setLocales(responseLocales(snap, context.getUri()))
                                .setSpotlights(responseSpotlights(context, turSNSite,
                                                searchEnginePluginFactory.getPlugin(snap.pluginType())))
                                // T1249 — clearing the facets keeps the secondary ones (the tab
                                // the visitor is on).
                                .setCleanUpFacets(TurSNUtils.removeFilterQueryByFieldNames(context.getUri(),
                                                primaryFacetFields(facetFieldsInFilterQuery, facetMap))
                                                .toString())
                                .setSelectedFilterQueries(TurSNUtils.filterQueryByFieldNames(context.getUri(),
                                                facetFieldsInFilterQuery));
        }

        /**
         * T1444 — each pinned document once, titled as the result list titles it
         * when its stored title is blank or only restates its file name.
         */
        private List<TurSNSiteSpotlightDocumentBean> responseSpotlights(
                        TurSNSiteSearchContext context, TurSNSite turSNSite, TurSearchEnginePlugin plugin) {
                List<TurSNSiteSpotlightDocumentBean> turSNSiteSpotlightDocumentBeans = new ArrayList<>();
                turSNSpotlightProcess.getSpotlightsFromQuery(context, turSNSite).forEach((key,
                                value) -> value.forEach(document -> turSNSiteSpotlightDocumentBeans
                                                .add(new TurSNSiteSpotlightDocumentBean()
                                                                .setId(document.getId())
                                                                .setContent(document.getContent())
                                                                .setLink(document.getLink())
                                                                .setPosition(document.getPosition())
                                                                .setReferenceId(document
                                                                                .getReferenceId())
                                                                .setTitle(turSNSpotlightProcess.displayTitle(context,
                                                                                plugin, turSNSite, document))
                                                                .setType(document.getType()))));
                turSNSiteSpotlightDocumentBeans.sort(Comparator
                                .comparingInt(TurSNSiteSpotlightDocumentBean::getPosition));
                return turSNSiteSpotlightDocumentBeans;
        }

        /**
         * Builds the locale switcher from a pre-loaded snapshot — no DB hit. Used by
         * the search response pipeline where the snapshot is already in scope.
         */
        public List<TurSNSiteLocaleBean> responseLocales(TurSNSiteSearchSnapshot snap, URI uri) {
                return responseLocaleBeans(snap.allLocales(), uri);
        }

        public List<TurSNSiteLocaleBean> responseLocales(TurSNSite turSNSite, URI uri) {
                return snapshotService.getSnapshot(turSNSite.getName(), null)
                                .map(snap -> responseLocaleBeans(snap.allLocales(), uri))
                                .orElseGet(ArrayList::new);
        }

        /**
         * Domain-friendly overload — controllers that already hold a
         * {@link com.viglet.turing.sn.domain.TurSNSiteDomain} from the port can call
         * this directly without re-loading the JPA entity.
         */
        public List<TurSNSiteLocaleBean> responseLocales(
                        com.viglet.turing.sn.domain.TurSNSiteDomain site, URI uri) {
                return snapshotService.getSnapshot(site.name(), null)
                                .map(snap -> responseLocaleBeans(snap.allLocales(), uri))
                                .orElseGet(ArrayList::new);
        }

        private List<TurSNSiteLocaleBean> responseLocaleBeans(
                                List<TurSNSiteSearchSnapshot.LocaleView> locales, URI uri) {
                List<TurSNSiteLocaleBean> turSNSiteLocaleBeans = new ArrayList<>();
                locales.forEach(turSNSiteLocale -> turSNSiteLocaleBeans
                                .add(new TurSNSiteLocaleBean()
                                                .setLocale(turSNSiteLocale.language())
                                                .setLink(TurCommonsUtils.addOrReplaceParameter(uri,
                                                                TurSNParamType.LOCALE,
                                                                turSNSiteLocale.language(),
                                                                true)
                                                                .toString())));
                return turSNSiteLocaleBeans;
        }

        private List<TurSESimilarResult> responseMLT(TurSNSite turSNSite,
                        TurSEResults turSEResults) {
                return hasMLT(turSNSite, turSEResults) ? turSEResults.getSimilarResults()
                                : Collections.emptyList();
        }

        private boolean hasMLT(TurSNSite turSNSite, TurSEResults turSEResults) {
                return TurSNUtils.isTrue(turSNSite.getMlt())
                                && turSEResults.getSimilarResults() != null
                                && !turSEResults.getSimilarResults().isEmpty();
        }

        /** T1249 — {@code fields} without the site's secondary facet fields. */
        static List<String> primaryFacetFields(List<String> fields,
                        Map<String, TurSNSiteFieldExtDto> facetMap) {
                Set<String> secondary = new HashSet<>();
                if (facetMap != null) {
                        facetMap.values().stream()
                                        .filter(field -> field != null
                                                        && Boolean.TRUE.equals(field.getSecondaryFacet()))
                                        .forEach(field -> secondary.add(field.getName()));
                }
                return fields.stream().filter(field -> !secondary.contains(field)).toList();
        }

        private List<String> getFacetFieldsInFilterQuery(TurSNSiteSearchContext context,
                        TurSNSite turSNSite) {
                return turSNEnabledFacets.facetFieldsInFilterQuery(new TurSNFacetTypeContext(null,
                                turSNSite, context.getTurSEParameters().getTurSNFilterParams()));
        }

        private URI changeGroupURIForPagination(URI uri, String fieldName) {
                return TurCommonsUtils.addOrReplaceParameter(
                                TurSNUtils.removeQueryStringParameter(uri, GROUP),
                                TurSNParamType.FILTER_QUERIES_DEFAULT, fieldName, true);
        }
}

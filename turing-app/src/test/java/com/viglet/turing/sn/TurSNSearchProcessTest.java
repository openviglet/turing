/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package com.viglet.turing.sn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageRequest;

import com.viglet.turing.commons.se.TurSEParameters;
import com.viglet.turing.commons.se.result.spellcheck.TurSESpellCheckResult;
import com.viglet.turing.commons.sn.TurSNConfig;
import com.viglet.turing.commons.sn.bean.TurSNSearchParams;
import com.viglet.turing.commons.sn.bean.TurSNSitePostParamsBean;
import com.viglet.turing.commons.sn.search.TurSNSiteSearchContext;
import com.viglet.turing.sn.domain.TurSNSiteMetricAccessRepositoryPort;
import com.viglet.turing.sn.domain.TurSNSiteMetricAccessTermDomain;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.searchengine.TurSNSiteFacetFieldEnum;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExt;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExtFacet;
import com.viglet.turing.sn.persistence.model.locale.TurSNSiteLocale;
import com.viglet.turing.sn.persistence.model.spotlight.TurSNSiteSpotlightDocument;
import com.viglet.turing.sn.persistence.repository.field.TurSNSiteFieldExtRepository;
import com.viglet.turing.sn.persistence.repository.metric.TurSNSiteMetricAccessRepository;
import com.viglet.turing.searchengine.TurSearchEnginePlugin;
import com.viglet.turing.searchengine.TurSearchEnginePluginFactory;
import com.viglet.turing.searchengine.facet.TurSEFacetResult;
import com.viglet.turing.searchengine.facet.TurSEFacetResultAttr;
import com.viglet.turing.searchengine.result.TurSEGroup;
import com.viglet.turing.searchengine.result.TurSEResult;
import com.viglet.turing.searchengine.result.TurSEResults;
import com.viglet.turing.sn.facet.TurSNFacetDefinitionFactory;
import com.viglet.turing.sn.snapshot.TurSNSiteSearchSnapshot;
import com.viglet.turing.sn.snapshot.TurSNSiteSearchSnapshotService;
import com.viglet.turing.sn.spotlight.TurSNSpotlightProcess;
import com.viglet.turing.sn.facet.TurSNEnabledFacets;

/**
 * Unit tests for TurSNSearchProcess. Site configuration now flows through the
 * {@link TurSNSiteSearchSnapshotService} mock — tests assemble a snapshot per
 * scenario instead of stubbing each repository call.
 *
 * @author Alexandre Oliveira
 * @since 2026.2.4
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TurSNSearchProcessTest {

        @Mock
        private TurSNSiteSearchSnapshotService snapshotService;

        @Mock
        private TurSNSpotlightProcess turSNSpotlightProcess;

        @Mock
        private TurSNSiteMetricAccessRepository turSNSiteMetricAccessRepository;
        @Mock
        private com.viglet.turing.sn.persistence.repository.TurSNSiteRepository turSNSiteRepository;

        @Mock
        private TurSNSiteMetricAccessRepositoryPort turSNSiteMetricAccessRepositoryPort;

        @Mock
        private TurSearchEnginePluginFactory searchEnginePluginFactory;

        @Mock
        private TurSNEnabledFacets turSNEnabledFacets;

        @Mock
        private com.viglet.turing.sn.persistence.repository.field.TurSNSiteCustomFacetRepository turSNSiteCustomFacetRepository;

        @Mock
        private TurSNSiteFieldExtRepository turSNSiteFieldExtRepository;

        @Mock
        private com.viglet.turing.sn.ranking.TurSNHybridRankingService hybridRankingService;

        @Mock
        private TurSNDuplicateClusteringService duplicateClusteringService;

        private com.viglet.turing.sn.facet.TurSNFacetRenderer turSNFacetRenderer() {
                return new com.viglet.turing.sn.facet.TurSNFacetRenderer(
                                searchEnginePluginFactory, turSNEnabledFacets);
        }

        private TurSNFacetDefinitionFactory turSNFacetDefinitionFactory() {
                return new TurSNFacetDefinitionFactory(turSNSiteCustomFacetRepository);
        }

        private com.viglet.turing.sn.pagination.TurSNPaginationBuilder turSNPaginationBuilder() {
                return new com.viglet.turing.sn.pagination.TurSNPaginationBuilder();
        }

        private com.viglet.turing.sn.document.TurSNDocumentResponse turSNDocumentResponse() {
                return new com.viglet.turing.sn.document.TurSNDocumentResponse(
                                turSNSiteFieldExtRepository, turSNSpotlightProcess);
        }

        private com.viglet.turing.sn.querycontext.TurSNQueryContextBuilder turSNQueryContextBuilder() {
                return new com.viglet.turing.sn.querycontext.TurSNQueryContextBuilder();
        }

        private TurSNSearchProcess process(boolean metricsEnabled) {
                return new TurSNSearchProcess(snapshotService, turSNSiteRepository,
                                turSNSpotlightProcess,
                                turSNSiteMetricAccessRepository,
                                turSNSiteMetricAccessRepositoryPort,
                                metricsEnabled, searchEnginePluginFactory, turSNEnabledFacets,
                                turSNFacetDefinitionFactory(), turSNFacetRenderer(),
                                turSNPaginationBuilder(), turSNDocumentResponse(),
                                turSNQueryContextBuilder(),
                                new com.viglet.turing.observability.TurSearchPipelineObservation(null),
                                hybridRankingService, duplicateClusteringService);
        }

        private TurSNSiteSearchContext context(String query) {
                TurSNSearchParams searchParams = new TurSNSearchParams();
                searchParams.setQ(query);
                searchParams.setLocale(Locale.US);
                return new TurSNSiteSearchContext("site", new TurSNConfig(),
                                new TurSEParameters(searchParams, new TurSNSitePostParamsBean()),
                                Locale.US,
                                URI.create("http://localhost/search?q=" + query));
        }

        /** Build a snapshot tailored to a scenario. */
        private static TurSNSiteSearchSnapshot snapshot(TurSNSite site, Locale locale,
                        List<TurSNSiteSearchSnapshot.FieldExtView> enabledFields,
                        Map<String, Set<TurSNSiteSearchSnapshot.FacetLabelView>> facetLabels,
                        List<TurSNSiteSearchSnapshot.LocaleView> allLocales) {
                return new TurSNSiteSearchSnapshot(view(site), locale, "solr", false,
                                enabledFields, Set.of(),
                                Map.of(), facetLabels, allLocales, List.of());
        }

        private static TurSNSite site(String id, String name) {
                TurSNSite s = new TurSNSite();
                s.setId(id);
                s.setName(name);
                return s;
        }

        private static TurSNSiteSearchSnapshot.LocaleView snLocale(String id, Locale language,
                        int position) {
                return new TurSNSiteSearchSnapshot.LocaleView(language, "core", position);
        }

        @Test
        void testGetSNSiteReturnsOptional() {
                TurSNSite site = site("id", "site");
                when(turSNSiteRepository.findByNameIgnoreCaseWithGenAi("site"))
                                .thenReturn(Optional.of(site));

                assertThat(process(false).getSNSite("site")).contains(site);
        }

        /**
         * T952 / §LXXI.2 — getSNSite must load, not serve the snapshot's cached
         * instance. Its 22 callers walk turSNSiteGenAi -> turAIAgent and then into
         * agent.getLlmInstances() / getPersonas(), which the snapshot query does not
         * fetch-join, so a detached instance from an earlier request left those as
         * proxies on a closed session. Seven of them also pass the entity to
         * findByTurSNSiteAndLanguage, which wants a managed one.
         */
        @Test
        void testGetSNSiteLoadsInsteadOfServingTheCachedInstance() {
                TurSNSite loaded = site("id", "site");
                when(turSNSiteRepository.findByNameIgnoreCaseWithGenAi("site"))
                                .thenReturn(Optional.of(loaded));

                assertThat(process(false).getSNSite("site")).containsSame(loaded);
                verify(snapshotService, never()).getSnapshot(eq("site"), any());
        }

        @Test
        void testGetSNSiteReturnsEmptyWhenMissing() {
                when(turSNSiteRepository.findByNameIgnoreCaseWithGenAi("site"))
                                .thenReturn(Optional.empty());

                assertThat(process(false).getSNSite("site")).isEmpty();
        }

        @Test
        void testExistsByTurSNSiteAndLanguage() {
                TurSNSite site = site("site-id", "site");
                when(snapshotService.getSnapshot("site", Locale.US)).thenReturn(Optional.of(
                                snapshot(site, Locale.US, List.of(), Map.of(),
                                                List.of(snLocale("loc-en", Locale.US, 0)))));

                assertThat(process(false).existsByTurSNSiteAndLanguage("site", Locale.US)).isTrue();
        }

        @Test
        void testExistsByTurSNSiteAndLanguageReturnsFalseWhenSiteMissing() {
                when(snapshotService.getSnapshot("site", Locale.US)).thenReturn(Optional.empty());

                assertThat(process(false).existsByTurSNSiteAndLanguage("site", Locale.US)).isFalse();
        }

        @Test
        void testExistsByTurSNSiteAndLanguageReturnsFalseWhenLocaleNotConfigured() {
                TurSNSite site = site("site-id", "site");
                when(snapshotService.getSnapshot("site", Locale.JAPAN)).thenReturn(Optional.of(
                                snapshot(site, Locale.JAPAN, List.of(), Map.of(),
                                                List.of(snLocale("loc-en", Locale.US, 0)))));

                assertThat(process(false).existsByTurSNSiteAndLanguage("site", Locale.JAPAN)).isFalse();
        }

        @Test
        void testLatestSearchesReturnsTerms() {
                TurSNSite site = site("site-id", "site");
                when(snapshotService.getSnapshot("site", null)).thenReturn(Optional.of(
                                snapshot(site, null, List.of(), Map.of(), List.of())));
                TurSNSiteMetricAccessTermDomain term1 = TurSNSiteMetricAccessTermDomain
                                .latest("one", Instant.parse("2026-06-15T12:00:00Z"));
                TurSNSiteMetricAccessTermDomain term2 = TurSNSiteMetricAccessTermDomain
                                .latest("two", Instant.parse("2026-06-15T12:00:00Z"));
                when(turSNSiteMetricAccessRepositoryPort.findLatestSearches(eq("site-id"), eq("en"),
                                eq("user"), any(PageRequest.class)))
                                .thenReturn(List.of(term1, term2));

                List<String> results = process(false).latestSearches("site", "en", "user", 10);

                assertThat(results).containsExactly("one", "two");
        }

        @Test
        void testLatestSearchesReturnsEmptyWhenSiteMissing() {
                when(snapshotService.getSnapshot("site", null)).thenReturn(Optional.empty());

                assertThat(process(false).latestSearches("site", "en", "user", 10)).isEmpty();
        }

        @Test
        void testSearchReturnsEmptyWhenPluginReturnsEmpty() {
                TurSearchEnginePlugin plugin = org.mockito.Mockito.mock(TurSearchEnginePlugin.class);
                TurSNSite site = site("site-id", "site");
                when(snapshotService.getSnapshot("site", Locale.US)).thenReturn(Optional.of(
                                snapshot(site, Locale.US, List.of(), Map.of(), List.of())));
                when(searchEnginePluginFactory.getPlugin("solr")).thenReturn(plugin);
                when(plugin.retrieveSearchResults(any())).thenReturn(Optional.empty());

                assertThat(process(false).search(context("java")).getResults()).isNull();
        }

        @Test
        void testSearchListReturnsEmptyWhenPluginReturnsEmpty() {
                TurSearchEnginePlugin plugin = org.mockito.Mockito.mock(TurSearchEnginePlugin.class);
                TurSNSite site = site("site-id", "site");
                when(snapshotService.getSnapshot("site", Locale.US)).thenReturn(Optional.of(
                                snapshot(site, Locale.US, List.of(), Map.of(), List.of())));
                when(searchEnginePluginFactory.getPlugin("solr")).thenReturn(plugin);
                when(plugin.retrieveSearchResults(any())).thenReturn(Optional.empty());

                assertThat(process(false).searchList(context("java"))).isEmpty();
        }

        @Test
        void testRequestTargetingRulesFormatsValues() {
                List<String> result = process(true).requestTargetingRules(
                                List.of("segment:vip", "price:[10 TO 20]", "rawRule"));

                assertThat(result)
                                .contains("segment:\"vip\"")
                                .contains("rawRule")
                                .doesNotContain("price:[10 TO 20]");
        }

        @Test
        void testRequestTargetingRulesReturnsEmptyForNull() {
                assertThat(process(true).requestTargetingRules(null)).isEmpty();
        }

        @Test
        void testResponseLocalesBuildsLocaleLinks() {
                TurSNSite site = site("site-id", "site");
                when(snapshotService.getSnapshot("site", null)).thenReturn(Optional.of(
                                snapshot(site, null, List.of(), Map.of(),
                                                List.of(snLocale("loc-en", Locale.US, 0),
                                                                snLocale("loc-pt", Locale.of("pt", "BR"), 1)))));

                var locales = process(true).responseLocales(site, URI.create("http://localhost/search?q=test"));

                assertThat(locales).hasSize(2);
                assertThat(locales.get(0).getLink()).contains("locale=");
                assertThat(locales.get(1).getLink()).contains("locale=");
        }

        @Test
        void testPopulateMetricsSavesWhenEnabledAndQueryIsNotWildcard() {
                TurSNSearchParams searchParams = new TurSNSearchParams();
                searchParams.setQ("java");
                searchParams.setLocale(Locale.US);
                TurSNSitePostParamsBean post = new TurSNSitePostParamsBean();
                post.setUserId("user-1");
                post.setTargetingRules(List.of("segment:vip"));
                post.setPopulateMetrics(true);

                TurSNSiteSearchContext context = new TurSNSiteSearchContext("site", new TurSNConfig(),
                                new TurSEParameters(searchParams, post), Locale.US,
                                URI.create("http://localhost/search?q=java"), post);

                process(true).populateMetrics(new TurSNSite(), context, 3);

                verify(turSNSiteMetricAccessRepository).save(any());
        }

        /** T1249 — the clean-up link drops the primary facet fields and keeps the secondary ones. */
        @Test
        void testCleanUpKeepsTheSecondaryFacetFields() {
                com.viglet.turing.sn.persistence.dto.field.TurSNSiteFieldExtDto type =
                                new com.viglet.turing.sn.persistence.dto.field.TurSNSiteFieldExtDto();
                type.setName("type");
                type.setSecondaryFacet(true);
                com.viglet.turing.sn.persistence.dto.field.TurSNSiteFieldExtDto year =
                                new com.viglet.turing.sn.persistence.dto.field.TurSNSiteFieldExtDto();
                year.setName("year");

                assertThat(TurSNSearchProcess.primaryFacetFields(List.of("type", "year"),
                                Map.of("type", type, "year", year))).containsExactly("year");
                assertThat(TurSNSearchProcess.primaryFacetFields(List.of("type", "year"), null))
                                .containsExactly("type", "year");
        }

        /** T1244 — a 2,000-character query is recorded by its first 255 characters. */
        @Test
        void testPopulateMetricsCapsALongQueryToTheColumn() {
                String longQuery = "a".repeat(2000);
                TurSNSearchParams searchParams = new TurSNSearchParams();
                searchParams.setQ(longQuery);
                TurSNSitePostParamsBean post = new TurSNSitePostParamsBean();
                post.setPopulateMetrics(true);
                TurSNSiteSearchContext context = new TurSNSiteSearchContext("site", new TurSNConfig(),
                                new TurSEParameters(searchParams, post), Locale.US,
                                URI.create("http://localhost/search"), post);

                process(true).populateMetrics(new TurSNSite(), context, 0);

                verify(turSNSiteMetricAccessRepository).save(argThat(m -> m.getTerm().length() == 255
                                && m.getSanatizedTerm().length() == 255));
        }

        /** T1244 — a metric row the database refuses never fails the search. */
        @Test
        void testPopulateMetricsSwallowsAFailingSave() {
                TurSNSearchParams searchParams = new TurSNSearchParams();
                searchParams.setQ("java");
                TurSNSitePostParamsBean post = new TurSNSitePostParamsBean();
                post.setPopulateMetrics(true);
                TurSNSiteSearchContext context = new TurSNSiteSearchContext("site", new TurSNConfig(),
                                new TurSEParameters(searchParams, post), Locale.US,
                                URI.create("http://localhost/search?q=java"), post);
                when(turSNSiteMetricAccessRepository.save(any()))
                                .thenThrow(new org.springframework.dao.DataIntegrityViolationException(
                                                "Data too long for column 'sanatized_term'"));

                org.assertj.core.api.Assertions.assertThatCode(
                                () -> process(true).populateMetrics(new TurSNSite(), context, 0))
                                .doesNotThrowAnyException();
        }

        @Test
        void testPopulateMetricsSkipsWhenDisabledOrWildcard() {
                TurSNSearchProcess processDisabled = process(false);

                TurSNSearchParams searchParamsWildcard = new TurSNSearchParams();
                searchParamsWildcard.setQ("*");
                TurSNSitePostParamsBean post = new TurSNSitePostParamsBean();
                post.setPopulateMetrics(true);
                TurSNSiteSearchContext contextWildcard = new TurSNSiteSearchContext("site", new TurSNConfig(),
                                new TurSEParameters(searchParamsWildcard, post), Locale.US,
                                URI.create("http://localhost/search?q=*"), post);

                processDisabled.populateMetrics(new TurSNSite(), contextWildcard, 0);

                verify(turSNSiteMetricAccessRepository, never()).save(any());

                TurSNSearchProcess processEnabled = process(true);

                TurSNSearchParams searchParams = new TurSNSearchParams();
                searchParams.setQ("java");
                TurSNSitePostParamsBean postNoMetrics = new TurSNSitePostParamsBean();
                postNoMetrics.setPopulateMetrics(false);
                TurSNSiteSearchContext contextNoMetrics = new TurSNSiteSearchContext("site", new TurSNConfig(),
                                new TurSEParameters(searchParams, postNoMetrics), Locale.US,
                                URI.create("http://localhost/search?q=java"), postNoMetrics);

                processEnabled.populateMetrics(new TurSNSite(), contextNoMetrics, 0);

                verify(turSNSiteMetricAccessRepository, never()).save(any());
        }

        /** T1176 — a search on a site with {@code relaxNoResults}, the engine matching only relaxed. */
        private TurSearchEnginePlugin relaxingSearch(int relaxNoResults, List<String> relaxedQueries) {
                TurSearchEnginePlugin plugin = org.mockito.Mockito.mock(TurSearchEnginePlugin.class);
                TurSNSite site = site("site-id", "site");
                site.setRelaxNoResults(relaxNoResults);
                when(snapshotService.getSnapshot("site", Locale.US)).thenReturn(Optional.of(
                                snapshot(site, Locale.US, List.of(), Map.of(),
                                                List.of(snLocale("loc-en", Locale.US, 0)))));
                when(searchEnginePluginFactory.getPlugin("solr")).thenReturn(plugin);
                when(plugin.retrieveSearchResults(any())).thenAnswer(inv -> {
                        TurSEParameters params = inv.<TurSNSiteSearchContext>getArgument(0).getTurSEParameters();
                        if (!params.isRelaxedMatch()) {
                                return Optional.of(TurSEResults.builder().results(List.of()).numFound(0)
                                                .currentPage(1).pageCount(0).limit(10)
                                                .queryString(params.getQuery()).build());
                        }
                        relaxedQueries.add(params.getQuery());
                        return Optional.of(TurSEResults.builder()
                                        .results(List.of(TurSEResult.builder()
                                                        .fields(Map.of("id", "kit-guide", "title", "Kit guide"))
                                                        .build()))
                                        .numFound(1).currentPage(1).pageCount(1).limit(10)
                                        .queryString(params.getQuery()).build());
                });
                return plugin;
        }

        @Test
        void testAQuestionThatFoundNothingIsRetriedWithItsMainWords() {
                List<String> relaxedQueries = new java.util.ArrayList<>();
                relaxingSearch(1, relaxedQueries);
                TurSNSiteSearchContext context = searchContext("What do I need for two days in the hills?", 1,
                                List.of());

                var bean = process(false).search(context);

                assertThat(relaxedQueries).containsExactly("need two days hills");
                assertThat(bean.getQueryContext().getCount()).isEqualTo(1);
                assertThat(bean.getQueryContext().isRelaxed()).isTrue();
                assertThat(bean.getQueryContext().getQuery().getQueryString())
                                .isEqualTo("What do I need for two days in the hills?");
                assertThat(context.getTurSEParameters().getQuery())
                                .isEqualTo("What do I need for two days in the hills?");
                assertThat(context.getTurSEParameters().isRelaxedMatch()).isFalse();
        }

        @Test
        void testAQuestionIsNotOfferedBackAsItsOwnSpellCheck() {
                TurSNSiteSearchContext context = searchContext("What do I need for two days in the hills?", 1,
                                List.of());
                java.util.function.Function<String, TurSEResults> suggesting = text -> TurSEResults.builder()
                                .spellCheck(new com.viglet.turing.commons.se.result.spellcheck.TurSESpellCheckResult(
                                                true, text))
                                .build();

                assertThat(TurSNSearchProcess.offersSpellCheck(context,
                                suggesting.apply("what do i need for two days in the hills"))).isFalse();
                assertThat(TurSNSearchProcess.offersSpellCheck(context,
                                suggesting.apply("What do I need for two days in the hilts?"))).isTrue();
                TurSEResults relaxed = suggesting.apply("whet do I need");
                relaxed.setRelaxed(true);
                assertThat(TurSNSearchProcess.offersSpellCheck(context, relaxed)).isFalse();
                assertThat(TurSNSearchProcess.offersSpellCheck(context, TurSEResults.builder().build())).isFalse();
        }

        @Test
        void testNoRelaxedRetryWhenTheSiteIsOffOrTheQueryIsOneWord() {
                List<String> relaxedQueries = new java.util.ArrayList<>();
                relaxingSearch(0, relaxedQueries);
                var off = process(false).search(searchContext("What do I need for two days in the hills?", 1,
                                List.of()));
                assertThat(off.getQueryContext().getCount()).isZero();
                assertThat(off.getQueryContext().isRelaxed()).isFalse();

                relaxingSearch(1, relaxedQueries);
                var oneWord = process(false).search(searchContext("backpack", 1, List.of()));
                assertThat(oneWord.getQueryContext().getCount()).isZero();
                assertThat(relaxedQueries).isEmpty();
        }

        /**
         * T1396 — a search that asks for close matches gets them on a site that has
         * not turned them on, and is logged once: the words as typed, with where it
         * came from and the count the visitor was shown, not the zero before it.
         */
        @Test
        void testASearchThatAsksIsRelaxedAndLoggedWithTheCountItShows() {
                List<String> relaxedQueries = new java.util.ArrayList<>();
                relaxingSearch(0, relaxedQueries);
                TurSNSiteSearchContext context = searchContext("exposicao casarao anos", 1, List.of());
                context.getTurSNSitePostParamsBean().setRelaxNoResults(true);
                context.getTurSNSitePostParamsBean().setOrigin("404");

                var bean = process(true).search(context);

                assertThat(relaxedQueries).hasSize(1);
                assertThat(bean.getQueryContext().getCount()).isEqualTo(1);
                assertThat(bean.getQueryContext().isRelaxed()).isTrue();
                verify(turSNSiteMetricAccessRepository).save(argThat(m -> "exposicao casarao anos".equals(m.getTerm())
                                && m.getNumFound() == 1 && "404".equals(m.getOrigin())));
        }

        /**
         * T1397 — the cached path searches without a metric row and records each
         * request after, so a page served from the cache is logged with its count
         * and the asking request's own origin.
         */
        @Test
        void testACachedPageIsRecordedWithItsCountAndThisRequestsOrigin() {
                relaxingSearch(1, new java.util.ArrayList<>());
                TurSNSearchProcess process = process(true);
                var page = process.searchUnrecorded(searchContext("two days in the hills", 1, List.of()));
                org.mockito.Mockito.verifyNoInteractions(turSNSiteMetricAccessRepository);

                TurSNSiteSearchContext hit = searchContext("two days in the hills", 1, List.of());
                hit.getTurSNSitePostParamsBean().setOrigin("404");
                process.recordSearch(hit, page);

                verify(turSNSiteMetricAccessRepository).save(argThat(m -> "two days in the hills".equals(m.getTerm())
                                && m.getNumFound() == 1 && "404".equals(m.getOrigin())));
        }

        /** T1397 — a request that opted out of the metrics is not recorded from the cache either. */
        @Test
        void testACachedPageForAnOptedOutRequestIsNotRecorded() {
                relaxingSearch(1, new java.util.ArrayList<>());
                TurSNSearchProcess process = process(true);
                var page = process.searchUnrecorded(searchContext("two days in the hills", 1, List.of()));

                TurSNSiteSearchContext probe = searchContext("two days in the hills", 1, List.of());
                probe.getTurSNSitePostParamsBean().setPopulateMetrics(false);
                process.recordSearch(probe, page);
                process.recordSearch(probe, null);

                org.mockito.Mockito.verifyNoInteractions(turSNSiteMetricAccessRepository);
        }

        /** T1103 — a hybrid-site search whose plugin returns {@code page}; fuse answered by {@code fuse}. */
        private TurSearchEnginePlugin hybridSearch(List<TurSEResult> page, long numFound) {
                TurSearchEnginePlugin plugin = org.mockito.Mockito.mock(TurSearchEnginePlugin.class);
                TurSNSite site = site("site-id", "site");
                when(snapshotService.getSnapshot("site", Locale.US)).thenReturn(Optional.of(
                                snapshot(site, Locale.US, List.of(), Map.of(),
                                                List.of(snLocale("loc-en", Locale.US, 0)))));
                when(searchEnginePluginFactory.getPlugin("solr")).thenReturn(plugin);
                when(hybridRankingService.isEnabled(any())).thenReturn(true);
                when(plugin.retrieveSearchResults(any())).thenReturn(Optional.of(TurSEResults.builder()
                                .results(page).numFound(numFound).currentPage(1).pageCount(1)
                                .limit(10).build()));
                return plugin;
        }

        private TurSNSiteSearchContext searchContext(String query, Integer page, List<String> fq) {
                TurSNSearchParams params = new TurSNSearchParams();
                params.setQ(query);
                params.setP(page);
                params.setRows(10);
                params.setFq(fq);
                TurSNSitePostParamsBean post = new TurSNSitePostParamsBean();
                return new TurSNSiteSearchContext("site", new TurSNConfig(),
                                new TurSEParameters(params, post), Locale.US,
                                URI.create("http://localhost/search?q=x"), post);
        }

        @Test
        @SuppressWarnings("unchecked")
        void testHybridSearchRecallsThroughTheEngineOnAnUnfilteredFirstPage() {
                TurSearchEnginePlugin plugin = hybridSearch(List.of(), 0);
                when(plugin.getStoredDocumentsByIds(any(), eq(List.of("auxiliar-de-creche"))))
                                .thenReturn(List.of(Map.of("id", "auxiliar-de-creche",
                                                "title", "Auxiliar de creche")));
                // The service decides what to recall; here it asks for one id and returns it.
                when(hybridRankingService.fuse(any(), any(), any(), any(), any())).thenAnswer(inv -> {
                        java.util.function.Function<List<String>, List<TurSEResult>> recall = inv
                                        .getArgument(4);
                        return recall.apply(List.of("auxiliar-de-creche"));
                });

                var bean = process(false).search(searchContext("trabalho com crianças", 1, List.of()));

                assertThat(bean.getResults().getDocument()).hasSize(1);
                verify(plugin).getStoredDocumentsByIds(
                                argThat(locale -> Locale.US.equals(locale.language())
                                                && "core".equals(locale.core())),
                                eq(List.of("auxiliar-de-creche")));
                // The engine counted nothing; the recalled document is counted.
                assertThat(bean.getQueryContext().getCount()).isEqualTo(1);
        }

        @Test
        @SuppressWarnings("unchecked")
        void testFilteredHybridSearchRecallsThroughARestrictedPassThatKeepsTheFilter() {
                TurSearchEnginePlugin plugin = hybridSearch(List.of(), 0);
                when(plugin.supportsIdRestriction()).thenReturn(true);
                TurSEResult recalledJob = TurSEResult.builder()
                                .fields(Map.of("id", "auxiliar-de-creche")).build();
                // The main search and the recall pass both go through retrieveSearchResults;
                // the recall pass is the one carrying restrictIds.
                when(plugin.retrieveSearchResults(argThat(c -> c != null
                                && c.getTurSEParameters().getRestrictIds() != null)))
                                .thenReturn(Optional.of(TurSEResults.builder()
                                                .results(List.of(recalledJob)).build()));
                when(hybridRankingService.fuse(any(), any(), any(), any(), any())).thenAnswer(inv -> {
                        java.util.function.Function<List<String>, List<TurSEResult>> recall = inv
                                        .getArgument(4);
                        return recall.apply(List.of("auxiliar-de-creche", "baba"));
                });
                TurSNSiteSearchContext context = searchContext("trabalho com crianças", 1,
                                List.of("category:educacao"));

                var bean = process(false).search(context);

                assertThat(bean.getResults().getDocument()).hasSize(1);
                verify(plugin).retrieveSearchResults(argThat(c -> c != null
                                && List.of("auxiliar-de-creche", "baba")
                                                .equals(c.getTurSEParameters().getRestrictIds())
                                && "*".equals(c.getTurSEParameters().getQuery())
                                && List.of("category:educacao").equals(c.getTurSEParameters()
                                                .getTurSNFilterParams().getDefaultValues())
                                // a copy: the engine's search rules write into what they get
                                && c.getTurSEParameters().getTurSNFilterParams() != context
                                                .getTurSEParameters().getTurSNFilterParams()));
                verify(plugin, never()).getStoredDocumentsByIds(any(), any());
        }

        // ---- T1105: recalled documents count in their facet buckets ----

        private static TurSEFacetResult facet(String name, Object... valueCounts) {
                TurSEFacetResult result = new TurSEFacetResult();
                result.setFacet(name);
                for (int i = 0; i < valueCounts.length; i += 2) {
                        result.add((String) valueCounts[i],
                                        new TurSEFacetResultAttr((String) valueCounts[i], (Integer) valueCounts[i + 1]));
                }
                return result;
        }

        @Test
        void testRecalledFacetCountsAddToTheLexicalOnes() {
                List<TurSEFacetResult> merged = TurSNSearchProcess.addFacetCounts(
                                List.of(facet("sector", "saude", 4, "educacao", 1)),
                                List.of(facet("sector", "educacao", 2, "domestico", 1),
                                                facet("contract", "clt", 3)));

                assertThat(merged).hasSize(2);
                var sector = merged.get(0).getTurSEFacetResultAttr();
                assertThat(sector.get("saude").getCount()).isEqualTo(4);
                assertThat(sector.get("educacao").getCount()).isEqualTo(3);
                assertThat(sector.get("domestico").getCount()).isEqualTo(1);
                assertThat(merged.get(1).getFacet()).isEqualTo("contract");
        }

        @Test
        void testNoRecalledFacetsLeavesTheLexicalCountsAlone() {
                List<TurSEFacetResult> lexical = List.of(facet("sector", "saude", 4));

                assertThat(TurSNSearchProcess.addFacetCounts(lexical, null)).isSameAs(lexical);
        }

        @Test
        @SuppressWarnings("unchecked")
        void testRecallOnAnEngineThatRestrictsCountsTheRecalledFacets() {
                TurSearchEnginePlugin plugin = org.mockito.Mockito.mock(TurSearchEnginePlugin.class);
                TurSNSite site = site("site-id", "site");
                when(snapshotService.getSnapshot("site", Locale.US)).thenReturn(Optional.of(
                                snapshot(site, Locale.US, List.of(), Map.of(),
                                                List.of(snLocale("loc-en", Locale.US, 0)))));
                when(searchEnginePluginFactory.getPlugin("solr")).thenReturn(plugin);
                when(hybridRankingService.isEnabled(any())).thenReturn(true);
                when(plugin.supportsIdRestriction()).thenReturn(true);
                TurSEResults lexical = TurSEResults.builder().results(List.of()).numFound(0)
                                .facetResults(new java.util.ArrayList<>(List.of(facet("sector", "saude", 2))))
                                .currentPage(1).pageCount(1).limit(10).build();
                when(plugin.retrieveSearchResults(argThat(c -> c != null
                                && c.getTurSEParameters().getRestrictIds() == null)))
                                .thenReturn(Optional.of(lexical));
                when(plugin.retrieveSearchResults(argThat(c -> c != null
                                && c.getTurSEParameters().getRestrictIds() != null)))
                                .thenReturn(Optional.of(TurSEResults.builder()
                                                .results(List.of(TurSEResult.builder()
                                                                .fields(Map.of("id", "auxiliar-de-creche")).build()))
                                                .facetResults(List.of(facet("sector", "educacao", 1)))
                                                .build()));
                when(hybridRankingService.fuse(any(), any(), any(), any(), any())).thenAnswer(inv -> {
                        java.util.function.Function<List<String>, List<TurSEResult>> recall = inv
                                        .getArgument(4);
                        return recall.apply(List.of("auxiliar-de-creche"));
                });

                process(false).search(searchContext("trabalho com crianças", 1, List.of()));

                assertThat(lexical.getFacetResults()).singleElement().satisfies(sector -> {
                        assertThat(sector.getTurSEFacetResultAttr().get("saude").getCount()).isEqualTo(2);
                        assertThat(sector.getTurSEFacetResultAttr().get("educacao").getCount()).isEqualTo(1);
                });
                assertThat(lexical.getNumFound()).isEqualTo(1);
                verify(plugin, never()).getStoredDocumentsByIds(any(), any());
        }

        @Test
        void testHybridSearchOffersNoRecallWhenTheRequestIsFilteredOnAnEngineThatCannotRestrict() {
                List<TurSEResult> page = List.of(TurSEResult.builder().fields(Map.of("id", "A")).build());
                hybridSearch(page, 1);
                when(hybridRankingService.fuse(any(), any(), any(), any(), any())).thenReturn(page);

                process(false).search(searchContext("query", 1, List.of("category:books")));

                verify(hybridRankingService).fuse(any(), any(), eq("query"), eq(page),
                                org.mockito.ArgumentMatchers.isNull());
        }

        /** T1450 — responseTime counts the hybrid stage, not the engine's time alone. */
        @Test
        void testResponseTimeCountsTheHybridStage() {
                List<TurSEResult> page = List.of(TurSEResult.builder().fields(Map.of("id", "A")).build());
                hybridSearch(page, 1);
                when(hybridRankingService.fuse(any(), any(), any(), any(), any())).thenAnswer(inv -> {
                        Thread.sleep(60);
                        return page;
                });

                var bean = process(false).search(searchContext("query", 1, List.of()));

                assertThat(bean.getQueryContext().getResponseTime()).isGreaterThanOrEqualTo(60);
        }

        @Test
        void testHybridSearchOffersNoRecallPastTheFirstPage() {
                List<TurSEResult> page = List.of(TurSEResult.builder().fields(Map.of("id", "A")).build());
                hybridSearch(page, 1);
                when(hybridRankingService.fuse(any(), any(), any(), any(), any())).thenReturn(page);

                process(false).search(searchContext("query", 2, List.of()));

                verify(hybridRankingService).fuse(any(), any(), eq("query"), eq(page),
                                org.mockito.ArgumentMatchers.isNull());
        }

        @Test
        void testSearchBuildsResultsWidgetAndPagination() {
                TurSearchEnginePlugin plugin = org.mockito.Mockito.mock(TurSearchEnginePlugin.class);

                TurSNSite site = site("site-id", "site");
                site.setFacet(1);
                site.setFacetType(TurSNSiteFacetFieldEnum.AND);
                site.setFacetItemType(TurSNSiteFacetFieldEnum.OR);
                site.setItemsPerFacet(10);
                site.setSpotlightWithResults(0);

                TurSNSiteSearchSnapshot.FacetLabelView facetLocale =
                                new TurSNSiteSearchSnapshot.FacetLabelView(
                                                Locale.US, "Localised Category");

                TurSNSiteFieldExt facetField = TurSNSiteFieldExt.builder()
                                .id("field-id")
                                .name("category")
                                .facetName("Category")
                                .snType(TurSNFieldType.SE)
                                .type(com.viglet.turing.commons.se.field.TurSEFieldType.STRING)
                                .enabled(1)
                                .facet(1)
                                .build();

                Map<String, Set<TurSNSiteSearchSnapshot.FacetLabelView>> labels = new HashMap<>();
                labels.put("field-id", Set.of(facetLocale));
                when(snapshotService.getSnapshot("site", Locale.US)).thenReturn(Optional.of(
                                snapshot(site, Locale.US,
                                                List.of(com.viglet.turing.sn.snapshot.TurSNSiteSearchSnapshotService
                                                                .toView(facetField)),
                                                labels, List.of())));
                when(searchEnginePluginFactory.getPlugin("solr")).thenReturn(plugin);
                when(turSNSiteFieldExtRepository.findByTurSNSiteAndFacetAndEnabled(site, 1, 1))
                                .thenReturn(List.of(facetField));
                when(turSNEnabledFacets.facetFieldsInFilterQuery(any())).thenReturn(List.of("category"));
                when(searchEnginePluginFactory.getPluginForSeInstance(any())).thenReturn(plugin);

                TurSEFacetResult facetResult = new TurSEFacetResult();
                facetResult.setFacet("category");
                facetResult.add("books", new TurSEFacetResultAttr("books", 4));

                TurSEResult seResult = TurSEResult.builder().fields(Map.of("title", "Java Book")).build();
                TurSEResults seResults = TurSEResults.builder()
                                .results(List.of(seResult))
                                .facetResults(List.of(facetResult))
                                .spellCheck(new TurSESpellCheckResult())
                                .numFound(40)
                                .start(10)
                                .limit(10)
                                .currentPage(2)
                                .pageCount(4)
                                .queryString("java")
                                .elapsedTime(12L)
                                .build();
                when(plugin.retrieveSearchResults(any())).thenReturn(Optional.of(seResults));

                TurSNSearchParams params = new TurSNSearchParams();
                params.setQ("java");
                params.setP(2);
                params.setRows(10);
                params.setFq(List.of("category:books"));
                TurSNSitePostParamsBean post = new TurSNSitePostParamsBean();
                TurSNSiteSearchContext searchContext = new TurSNSiteSearchContext("site", new TurSNConfig(),
                                new TurSEParameters(params, post), Locale.US,
                                URI.create("http://localhost/search?q=java&fq=category:books"), post);

                var bean = process(false).search(searchContext);

                assertThat(bean.getResults()).isNotNull();
                assertThat(bean.getResults().getDocument()).hasSize(1);
                assertThat(bean.getWidget()).isNotNull();
                assertThat(bean.getWidget().getFacet()).isNotEmpty();
                // T898b/T898 — the group header comes from the snapshot's projected
                // FacetLabelView, through the transient entity facetLocalesFor builds
                // for the TurSNFacetDefinition contract, to TurSNFacetRenderer#groupLabel.
                // Without this the whole record->entity hand-off was untested: dropping
                // the label at that boundary left the suite green.
                assertThat(bean.getWidget().getFacet())
                                .anySatisfy(facet -> assertThat(facet.getLabel().getText())
                                                .isEqualTo("Localised Category"));
                assertThat(bean.getWidget().getFacetToRemove()).isNotNull();
                assertThat(bean.getPagination()).isNotEmpty();
                assertThat(bean.getQueryContext()).isNotNull();
        }

        @Test
        void testSearchBuildsGroupedResponseWhenGroupEnabled() {
                TurSearchEnginePlugin plugin = org.mockito.Mockito.mock(TurSearchEnginePlugin.class);
                TurSNSite site = site("site-id", "site");
                site.setFacet(0);
                site.setSpotlightWithResults(0);

                when(snapshotService.getSnapshot("site", Locale.US)).thenReturn(Optional.of(
                                snapshot(site, Locale.US, List.of(), Map.of(), List.of())));
                when(searchEnginePluginFactory.getPlugin("solr")).thenReturn(plugin);
                when(turSNEnabledFacets.facetFieldsInFilterQuery(any())).thenReturn(List.of());

                TurSEResult groupResult = TurSEResult.builder().fields(Map.of("title", "Grouped Doc")).build();
                TurSEGroup group = TurSEGroup.builder()
                                .name("type:article")
                                .results(List.of(groupResult))
                                .numFound(2)
                                .start(0)
                                .limit(10)
                                .currentPage(1)
                                .pageCount(1)
                                .build();
                TurSEResults seResults = TurSEResults.builder()
                                .groups(List.of(group))
                                .spellCheck(new TurSESpellCheckResult())
                                .queryString("java")
                                .currentPage(1)
                                .pageCount(1)
                                .limit(10)
                                .numFound(2)
                                .build();
                when(plugin.retrieveSearchResults(any())).thenReturn(Optional.of(seResults));

                TurSNSearchParams params = new TurSNSearchParams();
                params.setQ("java");
                params.setRows(10);
                params.setGroup("type");
                TurSNSiteSearchContext searchContext = new TurSNSiteSearchContext("site", new TurSNConfig(),
                                new TurSEParameters(params, new TurSNSitePostParamsBean()), Locale.US,
                                URI.create("http://localhost/search?q=java&group=type"));

                var bean = process(false).search(searchContext);

                assertThat(bean.getGroups()).hasSize(1);
                assertThat(bean.getGroups().getFirst().getName()).isEqualTo("type:article");
                assertThat(bean.getGroups().getFirst().getResults().getDocument()).hasSize(1);
                assertThat(bean.getWidget()).isNotNull();
        }

        @Test
        void testSearchListReturnsMappedObjectsForMultipleFields() {
                TurSearchEnginePlugin plugin = org.mockito.Mockito.mock(TurSearchEnginePlugin.class);
                TurSNSite site = site("site-id", "site");
                when(snapshotService.getSnapshot("site", Locale.US)).thenReturn(Optional.of(
                                snapshot(site, Locale.US, List.of(), Map.of(), List.of())));
                when(searchEnginePluginFactory.getPlugin("solr")).thenReturn(plugin);

                TurSEResult r1 = TurSEResult.builder().fields(Map.of("title", "Java", "url", "/java")).build();
                TurSEResult r2 = TurSEResult.builder().fields(Map.of("title", "Spring", "url", "/spring"))
                                .build();
                TurSEResults seResults = TurSEResults.builder()
                                .results(List.of(r1, r2))
                                .numFound(2)
                                .build();
                when(plugin.retrieveSearchResults(any())).thenReturn(Optional.of(seResults));

                TurSNSearchParams params = new TurSNSearchParams();
                params.setQ("java");
                params.setFl(List.of("title", "url"));
                TurSNSiteSearchContext searchContext = new TurSNSiteSearchContext("site", new TurSNConfig(),
                                new TurSEParameters(params, new TurSNSitePostParamsBean()), Locale.US,
                                URI.create("http://localhost/search?q=java"));

                var list = process(false).searchList(searchContext);

                assertThat(list).hasSize(2);
                assertThat(list.getFirst()).isInstanceOf(Map.class);
                @SuppressWarnings("unchecked")
                Map<String, Object> first = (Map<String, Object>) list.getFirst();
                assertThat(first)
                                .containsEntry("title", "Java")
                                .containsEntry("url", "/java");
        }

        @Test
        void testSearchListUsesDefaultSingleFieldAndSkipsNullValues() {
                TurSearchEnginePlugin plugin = org.mockito.Mockito.mock(TurSearchEnginePlugin.class);
                TurSNSite site = site("site-id", "site");
                when(snapshotService.getSnapshot("site", Locale.US)).thenReturn(Optional.of(
                                snapshot(site, Locale.US, List.of(), Map.of(), List.of())));
                when(searchEnginePluginFactory.getPlugin("solr")).thenReturn(plugin);

                TurSEResult withTitle = TurSEResult.builder().fields(Map.of("title", "OnlyTitle")).build();
                TurSEResult withoutTitle = TurSEResult.builder().fields(Map.of("url", "/x")).build();
                TurSEResults seResults = TurSEResults.builder().results(List.of(withTitle, withoutTitle)).build();
                when(plugin.retrieveSearchResults(any())).thenReturn(Optional.of(seResults));

                TurSNSearchParams params = new TurSNSearchParams();
                params.setQ("java");
                TurSNSiteSearchContext context = new TurSNSiteSearchContext("site", new TurSNConfig(),
                                new TurSEParameters(params, new TurSNSitePostParamsBean()), Locale.US,
                                URI.create("http://localhost/search?q=java"));

                var list = process(false).searchList(context);

                assertThat(list).containsExactly("OnlyTitle");
        }

        @Test
        void testSearchWidgetIncludesSpotlights() {
                TurSearchEnginePlugin plugin = org.mockito.Mockito.mock(TurSearchEnginePlugin.class);
                TurSNSite site = site("site-id", "site");
                site.setFacet(0);
                site.setSpotlightWithResults(1);

                when(snapshotService.getSnapshot("site", Locale.US)).thenReturn(Optional.of(
                                snapshot(site, Locale.US, List.of(), Map.of(), List.of())));
                when(searchEnginePluginFactory.getPlugin("solr")).thenReturn(plugin);
                when(turSNEnabledFacets.facetFieldsInFilterQuery(any())).thenReturn(List.of());

                TurSNSiteSpotlightDocument spotlight = new TurSNSiteSpotlightDocument();
                spotlight.setId("sp1");
                spotlight.setPosition(1);
                spotlight.setTitle("Spotlight");
                spotlight.setContent("Content");
                spotlight.setLink("/spotlight");
                spotlight.setReferenceId("ref-1");
                spotlight.setType("doc");
                // T953 — the snapshot rebuilds the site from its cached view, so the
                // instance the process passes down is not the one this test built.
                // TurSNSite overrides no equals, so eq(site) matched by identity;
                // matching on the id is what the collaborator actually cares about.
                when(turSNSpotlightProcess.getSpotlightsFromQuery(any(),
                                argThat(s -> s != null && "site-id".equals(s.getId()))))
                                .thenReturn(Map.of(1, List.of(spotlight)));
                // T1444 — the title is resolved through the plugin the site's engine names.
                when(turSNSpotlightProcess.displayTitle(any(), org.mockito.ArgumentMatchers.same(plugin), any(),
                                org.mockito.ArgumentMatchers.same(spotlight))).thenReturn("Spotlight");

                TurSEResults seResults = TurSEResults.builder()
                                .results(List.of(TurSEResult.builder().fields(Map.of("title", "Doc")).build()))
                                .spellCheck(new TurSESpellCheckResult())
                                .numFound(1)
                                .start(0)
                                .limit(10)
                                .currentPage(1)
                                .pageCount(1)
                                .queryString("java")
                                .build();
                when(plugin.retrieveSearchResults(any())).thenReturn(Optional.of(seResults));

                TurSNSearchParams params = new TurSNSearchParams();
                params.setQ("java");
                TurSNSiteSearchContext context = new TurSNSiteSearchContext("site", new TurSNConfig(),
                                new TurSEParameters(params, new TurSNSitePostParamsBean()), Locale.US,
                                URI.create("http://localhost/search?q=java"));

                var bean = process(false).search(context);

                assertThat(bean.getWidget().getSpotlights()).hasSize(1);
                assertThat(bean.getWidget().getSpotlights().getFirst().getTitle()).isEqualTo("Spotlight");
        }

        @Test
        void testHasMltReturnsFalseWhenSimilarResultsNull() throws Exception {
                TurSNSite site = new TurSNSite();
                site.setMlt(1);

                TurSEResults seResults = TurSEResults.builder()
                                .similarResults(null)
                                .build();
                var process = process(false);
                var method = TurSNSearchProcess.class.getDeclaredMethod("hasMLT", TurSNSite.class,
                                TurSEResults.class);
                method.setAccessible(true);

                boolean hasMlt = (boolean) method.invoke(process, site, seResults);

                assertThat(hasMlt).isFalse();
        }

        /** T1453 — a hybrid site's search, with MoreLikeThis and duplicate clustering as given. */
        private void clusteringSearch(boolean mlt, boolean clustering) {
                TurSearchEnginePlugin plugin = org.mockito.Mockito.mock(TurSearchEnginePlugin.class);
                TurSNSite site = site("site-id", "site");
                site.setMlt(mlt ? 1 : 0);
                var genAi = new com.viglet.turing.sn.persistence.model.genai.TurSNSiteGenAi();
                genAi.setSnRankingMode(com.viglet.turing.sn.persistence.model.genai.TurSNRankingMode.HYBRID_RRF);
                genAi.setSnDuplicateClustering(clustering);
                site.setTurSNSiteGenAi(genAi);
                when(snapshotService.getSnapshot("site", Locale.US)).thenReturn(Optional.of(
                                snapshot(site, Locale.US, List.of(), Map.of(),
                                                List.of(snLocale("loc-en", Locale.US, 0)))));
                when(searchEnginePluginFactory.getPlugin("solr")).thenReturn(plugin);
                when(plugin.retrieveSearchResults(any())).thenReturn(Optional.of(TurSEResults.builder()
                                .results(List.of(TurSEResult.builder().fields(Map.of("id", "doc-1")).build()))
                                .numFound(1).currentPage(1).pageCount(1).limit(10).build()));
                process(false).search(searchContext("course", 1, List.of()));
        }

        @Test
        void testDuplicateClustersFollowTheirOwnSwitchNotMoreLikeThis() {
                clusteringSearch(true, false);
                verify(duplicateClusteringService, never()).attachClusters(any(), any(), any(), any(),
                                org.mockito.ArgumentMatchers.anyDouble(), org.mockito.ArgumentMatchers.anyInt());

                clusteringSearch(false, true);
                verify(duplicateClusteringService).attachClusters(any(), any(), any(), any(),
                                org.mockito.ArgumentMatchers.anyDouble(), org.mockito.ArgumentMatchers.anyInt());
        }

        /** T1479 — a site folding by {@code work_id,url}, with the repository preferred. */
        private com.viglet.turing.commons.sn.bean.TurSNSiteSearchBean foldSearch(String foldKeyFields) {
                TurSearchEnginePlugin plugin = org.mockito.Mockito.mock(TurSearchEnginePlugin.class);
                TurSNSite site = site("site-id", "site");
                site.setFoldKeyFields(foldKeyFields);
                site.setFoldSourceOrder("repository");
                when(snapshotService.getSnapshot("site", Locale.US)).thenReturn(Optional.of(
                                snapshot(site, Locale.US, List.of(), Map.of(),
                                                List.of(snLocale("loc-en", Locale.US, 0)))));
                when(searchEnginePluginFactory.getPlugin("solr")).thenReturn(plugin);
                String handle = "https://repo.example.org/handle/1/147";
                when(plugin.retrieveSearchResults(any())).thenReturn(Optional.of(TurSEResults.builder()
                                .results(List.of(
                                                TurSEResult.builder().fields(Map.of("id", "page-1",
                                                                "source_apps", "projects", "work_id", handle,
                                                                "url", "https://projects.example.org/report")).build(),
                                                TurSEResult.builder().fields(Map.of("id", "item-147",
                                                                "source_apps", "repository", "url", handle)).build(),
                                                TurSEResult.builder().fields(Map.of("id", "other",
                                                                "source_apps", "projects")).build()))
                                .numFound(3).currentPage(1).pageCount(1).limit(10).build()));
                return process(false).search(searchContext("report", 1, List.of()));
        }

        @Test
        void testAFoldKeyFoldsThePageAndCountsTheWorkOnce() {
                var bean = foldSearch("work_id, url");

                assertThat(bean.getResults().getDocument()).hasSize(2);
                var head = bean.getResults().getDocument().get(0);
                assertThat(head.getDuplicateCluster().canonicalId()).isEqualTo("item-147");
                assertThat(head.getDuplicateCluster().members())
                                .extracting(com.viglet.turing.commons.sn.bean.TurSNDuplicateClusterMember::id)
                                .containsExactly("item-147", "page-1");
                assertThat(bean.getQueryContext().getCount()).isEqualTo(2);
        }

        @Test
        void testWithoutAFoldKeyThePageIsUnchanged() {
                var bean = foldSearch(null);

                assertThat(bean.getResults().getDocument()).hasSize(3);
                assertThat(bean.getResults().getDocument())
                                .allMatch(document -> document.getDuplicateCluster() == null);
                assertThat(bean.getQueryContext().getCount()).isEqualTo(3);
        }

        @Test
        void testAFoldKeyAsksTheEngineToCollapseOnTheIndexedKey() {
                org.mockito.ArgumentCaptor<TurSNSiteSearchContext> asked = org.mockito.ArgumentCaptor
                                .forClass(TurSNSiteSearchContext.class);
                foldSearch("work_id, url");
                verify(searchEnginePluginFactory.getPlugin("solr")).retrieveSearchResults(asked.capture());
                assertThat(asked.getValue().getTurSEParameters().getCollapseField()).isEqualTo(TurSNKeyFold.FIELD);

                TurSNSiteSearchContext plain = searchContext("report", 1, List.of());
                TurSNSearchProcess.requestCollapse(plain, snapshot(site("site-id", "site"), Locale.US, List.of(),
                                Map.of(), List.of(snLocale("loc-en", Locale.US, 0))));
                assertThat(plain.getTurSEParameters().getCollapseField()).isNull();
        }

        /**
         * T1479 — the engine collapsed the repository item under the page copy: the
         * preferred source heads the group at the page copy's place, and the
         * engine's count, already one per work, stands.
         */
        @Test
        void testAGroupTheEngineCollapsedFoldsIntoThePreferredSource() {
                TurSNSite site = site("site-id", "site");
                site.setFoldKeyFields("work_id, url");
                site.setFoldSourceOrder("repository");
                TurSEResult page = TurSEResult.builder().fields(Map.of("id", "page-1", "source_apps", "projects",
                                "work_id", "h")).build();
                page.setCollapsedMembers(List.of(TurSEResult.builder().fields(Map.of("id", "item-147",
                                "source_apps", "repository", "url", "h")).build()));
                TurSEResults results = TurSEResults.builder()
                                .results(new java.util.ArrayList<>(List.of(
                                                TurSEResult.builder().fields(Map.of("id", "first")).build(), page,
                                                TurSEResult.builder().fields(Map.of("id", "last")).build())))
                                .numFound(40).build();

                TurSNSearchProcess.foldByKey(searchContext("report", 1, List.of()), snapshot(site, Locale.US,
                                List.of(), Map.of(), List.of(snLocale("loc-en", Locale.US, 0))), results);

                assertThat(results.getResults()).extracting(result -> result.getFields().get("id"))
                                .containsExactly("first", "item-147", "last");
                assertThat(results.getResults().get(1).getDuplicateCluster().members())
                                .extracting(com.viglet.turing.commons.sn.bean.TurSNDuplicateClusterMember::id)
                                .containsExactly("item-147", "page-1");
                assertThat(results.getResults().get(1).getCollapsedMembers()).isNull();
                assertThat(results.getNumFound()).isEqualTo(40);
        }

        @Test
        void testAGroupedSearchIsNotFolded() {
                TurSNSite site = site("site-id", "site");
                site.setFoldKeyFields("url");
                TurSNSiteSearchContext context = searchContext("report", 1, List.of());
                context.getTurSEParameters().setGroup("type");
                TurSEResults results = TurSEResults.builder()
                                .results(new java.util.ArrayList<>(List.of(
                                                TurSEResult.builder().fields(Map.of("id", "a", "url", "u")).build(),
                                                TurSEResult.builder().fields(Map.of("id", "b", "url", "u")).build())))
                                .numFound(2).build();

                TurSNSearchProcess.foldByKey(context, snapshot(site, Locale.US, List.of(), Map.of(),
                                List.of(snLocale("loc-en", Locale.US, 0))), results);

                assertThat(results.getResults()).hasSize(2);
                assertThat(results.getNumFound()).isEqualTo(2);
        }

        /**
         * T1454 — a hybrid site with a candidate window of 20 over 30 keyword results
         * d00..d29; the engine answers the page it is asked for, and fusion reverses
         * what it is given, so the order depends on which candidates it saw.
         */
        private TurSearchEnginePlugin windowedSearch(int window, List<Integer> askedRows) {
                TurSearchEnginePlugin plugin = org.mockito.Mockito.mock(TurSearchEnginePlugin.class);
                TurSNSite site = site("site-id", "site");
                var genAi = new com.viglet.turing.sn.persistence.model.genai.TurSNSiteGenAi();
                genAi.setSnRankingMode(com.viglet.turing.sn.persistence.model.genai.TurSNRankingMode.HYBRID_RRF);
                genAi.setSnHybridCandidateWindow(window);
                site.setTurSNSiteGenAi(genAi);
                when(snapshotService.getSnapshot("site", Locale.US)).thenReturn(Optional.of(
                                snapshot(site, Locale.US, List.of(), Map.of(),
                                                List.of(snLocale("loc-en", Locale.US, 0)))));
                when(searchEnginePluginFactory.getPlugin("solr")).thenReturn(plugin);
                when(hybridRankingService.isEnabled(any())).thenReturn(true);
                when(plugin.retrieveSearchResults(any())).thenAnswer(inv -> {
                        TurSEParameters params = inv.<TurSNSiteSearchContext>getArgument(0).getTurSEParameters();
                        int rows = params.getRows();
                        askedRows.add(rows);
                        int from = (params.getCurrentPage() - 1) * rows;
                        List<TurSEResult> results = new java.util.ArrayList<>();
                        for (int i = from; i < Math.min(30, from + rows); i++) {
                                results.add(TurSEResult.builder()
                                                .fields(Map.of("id", String.format("d%02d", i))).build());
                        }
                        return Optional.of(TurSEResults.builder().results(results).numFound(30)
                                        .currentPage(params.getCurrentPage()).limit(rows)
                                        .pageCount((int) Math.ceil(30 / (double) rows)).build());
                });
                when(hybridRankingService.fuse(any(), any(), any(), any(), any())).thenAnswer(inv -> {
                        List<TurSEResult> reversed = new java.util.ArrayList<>(inv.<List<TurSEResult>>getArgument(3));
                        java.util.Collections.reverse(reversed);
                        return reversed;
                });
                return plugin;
        }

        private TurSNSiteSearchContext pageOf(int page, int rows) {
                TurSNSiteSearchContext context = searchContext("palestra", page, List.of());
                context.getTurSEParameters().setRows(rows);
                return context;
        }

        private static List<Object> ids(com.viglet.turing.commons.sn.bean.TurSNSiteSearchBean bean) {
                return bean.getResults().getDocument().stream()
                                .map(document -> document.getFields().get("id")).toList();
        }

        @Test
        void testACandidateWindowGivesTheSameFirstResultsWhateverRowsIs() {
                List<Integer> asked = new java.util.ArrayList<>();
                windowedSearch(20, asked);
                TurSNSearchProcess process = process(false);

                List<Object> ten = ids(process.search(pageOf(1, 10)));
                List<Object> twenty = ids(process.search(pageOf(1, 20)));

                assertThat(ten).hasSize(10).first().isEqualTo("d19");
                assertThat(twenty.subList(0, 10)).isEqualTo(ten);
                assertThat(asked).containsExactly(20, 20);
        }

        @Test
        void testTheSecondPageIsTheWindowsNextSliceWithNoDocumentTwice() {
                windowedSearch(20, new java.util.ArrayList<>());
                TurSNSearchProcess process = process(false);

                List<Object> first = ids(process.search(pageOf(1, 10)));
                var secondPage = process.search(pageOf(2, 10));
                List<Object> second = ids(secondPage);

                assertThat(second).hasSize(10).first().isEqualTo("d09");
                assertThat(first).doesNotContainAnyElementsOf(second);
                assertThat(secondPage.getQueryContext().getPage()).isEqualTo(2);
                assertThat(secondPage.getQueryContext().getCount()).isEqualTo(30);
        }

        @Test
        void testAPageStraddlingTheWindowEndsInTheEnginesOrder() {
                List<Integer> asked = new java.util.ArrayList<>();
                windowedSearch(15, asked);

                List<Object> second = ids(process(false).search(pageOf(2, 10)));

                assertThat(asked).containsExactly(20);
                assertThat(second).containsExactly("d04", "d03", "d02", "d01", "d00",
                                "d15", "d16", "d17", "d18", "d19");
        }

        @Test
        void testAPagePastTheWindowKeepsTheEnginesOrder() {
                List<Integer> asked = new java.util.ArrayList<>();
                windowedSearch(20, asked);

                List<Object> third = ids(process(false).search(pageOf(3, 10)));

                assertThat(asked).containsExactly(10);
                assertThat(third).first().isEqualTo("d20");
                verify(hybridRankingService, never()).fuse(any(), any(), any(), any(), any());
        }

        @Test
        void testNoWindowKeepsThePageBoundFusion() {
                List<Integer> asked = new java.util.ArrayList<>();
                windowedSearch(0, asked);

                List<Object> first = ids(process(false).search(pageOf(1, 10)));

                assertThat(asked).containsExactly(10);
                assertThat(first).first().isEqualTo("d09");
        }

    private static com.viglet.turing.sn.snapshot.TurSNSiteSearchSiteView view(
            com.viglet.turing.sn.persistence.model.TurSNSite site) {
        return com.viglet.turing.sn.snapshot.TurSNSiteSearchSiteView.from(site, "solr");
    }
}

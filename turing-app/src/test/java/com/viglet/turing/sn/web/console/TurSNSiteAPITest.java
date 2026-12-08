/*
 * Copyright (C) 2016-2025 the original author or authors.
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

package com.viglet.turing.sn.web.console;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.security.Principal;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;

import com.viglet.turing.sn.bean.TurSNSiteMonitoringStatusBean;
import com.viglet.turing.sn.persistence.dto.TurSNSiteDto;
import com.viglet.turing.sn.persistence.dto.TurSNSiteListDto;
import com.viglet.turing.sn.persistence.mapper.TurSNSiteMapper;
import com.viglet.turing.searchengine.persistence.model.TurSEInstance;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.searchengine.TurSNSiteFacetSortEnum;
import com.viglet.turing.searchengine.TurSNSiteFacetFieldEnum;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteField;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExt;
import com.viglet.turing.sn.persistence.model.genai.TurSNSiteGenAi;
import com.viglet.turing.sn.persistence.model.locale.TurSNSiteLocale;
import com.viglet.turing.sn.persistence.model.merge.TurSNSiteMergeProviders;
import com.viglet.turing.sn.persistence.model.ranking.TurSNRankingExpression;
import com.viglet.turing.sn.persistence.model.spotlight.TurSNSiteSpotlight;
import com.viglet.turing.sn.persistence.repository.TurSNSiteRepository;
import com.viglet.turing.sn.persistence.repository.genai.TurSNSiteGenAiRepository;
import com.viglet.turing.sn.persistence.repository.locale.TurSNSiteLocaleRepository;
import com.viglet.turing.searchengine.TurSearchEnginePlugin;
import com.viglet.turing.searchengine.TurSearchEnginePluginFactory;
import com.viglet.turing.sn.TurSNQueue;
import com.viglet.turing.sn.template.TurSNTemplate;

import com.viglet.turing.sn.api.TurSNSiteRefs;

/**
 * Unit tests for TurSNSiteAPI.
 *
 * @author Alexandre Oliveira
 * @since 2026.1.10
 */
@ExtendWith(MockitoExtension.class)
class TurSNSiteAPITest {

    private final com.viglet.turing.searchengine.InMemorySNSiteSEInstances seInstances =
            new com.viglet.turing.searchengine.InMemorySNSiteSEInstances();

        /** T1436 — a counter in this JVM's memory, with no tenant. */
        @SuppressWarnings("unchecked")
        private static com.viglet.turing.sn.TurSNPendingDocuments pending() {
                return new com.viglet.turing.sn.TurSNPendingDocuments(
                                mock(org.springframework.beans.factory.ObjectProvider.class),
                                mock(com.viglet.turing.tenant.TurTenantContext.class));
        }

        @Test
        void theMonitoringStatusCountsTheSitesOwnDocuments() {
                // T1436 - another site's import is not this site's work.
                TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
                TurSNQueue queue = mock(TurSNQueue.class);
                com.viglet.turing.sn.TurSNPendingDocuments pending = pending();
                TurSNSiteAPI api = new TurSNSiteAPI(siteRepository, mock(TurSNSiteLocaleRepository.class),
                                mock(TurSNSiteGenAiRepository.class),
                                mock(com.viglet.turing.searchengine.persistence.repository.TurSEInstanceRepository.class),
                                mock(TurSNTemplate.class), queue,
                                mock(TurSearchEnginePluginFactory.class), Mappers.getMapper(TurSNSiteMapper.class),
                                mock(org.springframework.context.ApplicationEventPublisher.class),
                                mock(com.viglet.turing.tenant.TurTenantQuotaService.class),
                                mock(com.viglet.turing.sn.api.TurSNSiteAgents.class),
                                new com.viglet.turing.sn.web.queue.TurSNIndexingIssues(),
                                siteId -> java.util.Optional.empty(), pending);
                TurSNSite site = new TurSNSite();
                site.setId("site-1");
                site.setName("Handbook");
                when(siteRepository.findById("site-1")).thenReturn(Optional.of(site));
                when(queue.getQueueSize()).thenReturn(2);
                when(queue.getEmbeddingQueueSize()).thenReturn(0);
                pending.added(com.viglet.turing.sn.TurSNConstants.INDEXING_QUEUE, batch("Handbook", "Handbook", "Catalog"));
                pending.added(com.viglet.turing.sn.TurSNConstants.EMBEDDING_QUEUE, batch("Handbook"));

                TurSNSiteMonitoringStatusBean result = api.turSNSiteMonitoringStatus("site-1");

                assertThat(result.getQueue()).isEqualTo(2);
                assertThat(result.getQueuedDocuments()).isEqualTo(2);
                // The broker reads the embedding queue as empty: what the counter held is reset.
                assertThat(result.getEmbeddingDocuments()).isZero();
        }

        private static com.viglet.turing.client.sn.job.TurSNJobItems batch(String... siteNames) {
                com.viglet.turing.client.sn.job.TurSNJobItems items = new com.viglet.turing.client.sn.job.TurSNJobItems();
                for (String siteName : siteNames) {
                        com.viglet.turing.client.sn.job.TurSNJobItem item = new com.viglet.turing.client.sn.job.TurSNJobItem();
                        item.setSiteNames(List.of(siteName));
                        items.add(item);
                }
                return items;
        }

        private TurSNSiteAPI newApi(TurSNSiteRepository siteRepository,
                        TurSNSiteLocaleRepository localeRepository,
                        TurSNSiteGenAiRepository genAiRepository,
                        TurSNTemplate template,
                        TurSNQueue queue,
                        TurSearchEnginePluginFactory pluginFactory,
                        TurSNSiteMapper siteMapper) {
                return new TurSNSiteAPI(siteRepository, localeRepository, genAiRepository,
                                mock(com.viglet.turing.searchengine.persistence.repository.TurSEInstanceRepository.class),
                                template, queue, pluginFactory, siteMapper,
                                mock(org.springframework.context.ApplicationEventPublisher.class),
                                mock(com.viglet.turing.tenant.TurTenantQuotaService.class),
                                mock(com.viglet.turing.sn.api.TurSNSiteAgents.class),
                                new com.viglet.turing.sn.web.queue.TurSNIndexingIssues(),
                                siteId -> java.util.Optional.empty(), pending());
        }

        @Test
        void testSiteListUsesTenantFilteredListing() {
                // T262: the createdBy pseudo-tenant branch is gone — the list always
                // calls findAllForListing(), which Hibernate tenant-filters via @TenantId.
                TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
                TurSNSiteMapper siteMapper = Mappers.getMapper(TurSNSiteMapper.class);
                TurSNSiteAPI api = newApi(siteRepository, mock(TurSNSiteLocaleRepository.class),
                                mock(TurSNSiteGenAiRepository.class), 
                                mock(TurSNTemplate.class), mock(TurSNQueue.class),
                                mock(TurSearchEnginePluginFactory.class), siteMapper);
                TurSNSite site = new TurSNSite();

                when(siteRepository.findAllForListing()).thenReturn(List.of(site));

                List<TurSNSiteListDto> result = api.turSNSiteList();

                assertThat(result).hasSize(1);
        }

        @Test
        void theListingFlagsASiteWhoseAgentTheSiteAgentsSpiNamesAsRagEnabled() {
                // T1322h — the agents are checked once, through sn's SPI, not by agent's repository.
                TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
                com.viglet.turing.sn.api.TurSNSiteAgents siteAgents =
                                mock(com.viglet.turing.sn.api.TurSNSiteAgents.class);
                TurSNSiteAPI api = new TurSNSiteAPI(siteRepository, mock(TurSNSiteLocaleRepository.class),
                                mock(TurSNSiteGenAiRepository.class),
                                mock(com.viglet.turing.searchengine.persistence.repository.TurSEInstanceRepository.class),
                                mock(TurSNTemplate.class), mock(TurSNQueue.class),
                                mock(TurSearchEnginePluginFactory.class), Mappers.getMapper(TurSNSiteMapper.class),
                                mock(org.springframework.context.ApplicationEventPublisher.class),
                                mock(com.viglet.turing.tenant.TurTenantQuotaService.class), siteAgents,
                                new com.viglet.turing.sn.web.queue.TurSNIndexingIssues(),
                                siteId -> java.util.Optional.empty(), pending());
                TurSNSite ready = siteWithAgent("ready", "agent-rag");
                TurSNSite notReady = siteWithAgent("not-ready", "agent-off");
                TurSNSite noGenAi = new TurSNSite();
                noGenAi.setName("plain");
                // GenAI with no agent: its null id must not reach contains() on the
                // immutable set the SPI returns (NullPointerException, a 500 on GET /api/sn).
                TurSNSite noAgent = siteWithAgent("no-agent", null);
                when(siteRepository.findAllForListing()).thenReturn(List.of(ready, notReady, noGenAi, noAgent));
                when(siteAgents.ragEnabledAgentIds(java.util.Set.of("agent-rag", "agent-off")))
                                .thenReturn(java.util.Set.of("agent-rag"));

                List<TurSNSiteListDto> result = api.turSNSiteList();

                assertThat(result).extracting(TurSNSiteListDto::name, TurSNSiteListDto::genAiEnabled)
                                .containsExactly(org.assertj.core.groups.Tuple.tuple("ready", true),
                                                org.assertj.core.groups.Tuple.tuple("not-ready", false),
                                                org.assertj.core.groups.Tuple.tuple("plain", false),
                                                org.assertj.core.groups.Tuple.tuple("no-agent", false));
        }

        private static TurSNSite siteWithAgent(String name, String agentId) {
                TurSNSite site = new TurSNSite();
                site.setName(name);
                TurSNSiteGenAi genAi = new TurSNSiteGenAi();
                genAi.setTurAIAgentId(agentId);
                site.setTurSNSiteGenAi(genAi);
                return site;
        }

        @Test
        void testSiteStructureHasDefaults() {
                TurSNSiteMapper siteMapper = Mappers.getMapper(TurSNSiteMapper.class);
                TurSNSiteAPI api = newApi(mock(TurSNSiteRepository.class),
                                mock(TurSNSiteLocaleRepository.class), mock(TurSNSiteGenAiRepository.class),
                                mock(TurSNTemplate.class), mock(TurSNQueue.class),
                                mock(TurSearchEnginePluginFactory.class), siteMapper);

                TurSNSiteDto result = api.turSNSiteStructure();

                assertThat(result.getFacetSort()).isEqualTo(TurSNSiteFacetSortEnum.COUNT);
                assertThat(result.getFacetType()).isEqualTo(TurSNSiteFacetFieldEnum.AND);
                assertThat(result.getTurSNSiteGenAi()).isNotNull();
        }

        @Test
        void testSiteGetReturnsDefaultWhenMissing() {
                TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
                TurSNSiteMapper siteMapper = Mappers.getMapper(TurSNSiteMapper.class);
                TurSNSiteAPI api = newApi(siteRepository,
                                mock(TurSNSiteLocaleRepository.class), mock(TurSNSiteGenAiRepository.class),
                                mock(TurSNTemplate.class), mock(TurSNQueue.class),
                                mock(TurSearchEnginePluginFactory.class), siteMapper);

                TurSNSiteDto result = api.turSNSiteGet("site");

                assertThat(result.getId()).isNull();
        }

        @Test
        void testSiteUpdateCopiesFields() {
                TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
                TurSNSiteGenAiRepository genAiRepository = mock(TurSNSiteGenAiRepository.class);
                TurSNSiteMapper siteMapper = Mappers.getMapper(TurSNSiteMapper.class);
                TurSNSiteAPI api = newApi(siteRepository,
                                mock(TurSNSiteLocaleRepository.class), genAiRepository,
                                mock(TurSNTemplate.class), mock(TurSNQueue.class),
                                mock(TurSearchEnginePluginFactory.class), siteMapper);
                TurSNSite existing = new TurSNSite();
                TurSNSiteGenAi genAi = new TurSNSiteGenAi();
                existing.setTurSNSiteGenAi(genAi);
                TurSNSiteDto payload = new TurSNSiteDto();
                payload.setName("New");
                payload.setDescription("Desc");
                payload.setHl(1);
                payload.setTurSNSiteGenAi(new TurSNSiteGenAi());

                when(siteRepository.findByIdWithGenAi("site")).thenReturn(Optional.of(existing));
                when(siteRepository.findByNameIgnoreCase("New")).thenReturn(Optional.empty());

                TurSNSiteDto result = (TurSNSiteDto) api.turSNSiteUpdate("site", payload).getBody();

                assertThat(result).isNotNull();
                assertThat(result.getName()).isEqualTo("New");
                assertThat(result.getDescription()).isEqualTo("Desc");
                verify(siteRepository).saveAndFlush(existing);
                verify(genAiRepository).save(any(TurSNSiteGenAi.class));
        }

        /** T1319 — a save made from an older version is refused, not applied over the newer one. */
        @Test
        void aSiteSaveFromAnOlderVersionIsRefused() {
                TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
                TurSNSiteAPI api = newApi(siteRepository,
                                mock(TurSNSiteLocaleRepository.class), mock(TurSNSiteGenAiRepository.class),
                                mock(TurSNTemplate.class), mock(TurSNQueue.class),
                                mock(TurSearchEnginePluginFactory.class), Mappers.getMapper(TurSNSiteMapper.class));
                TurSNSite existing = new TurSNSite();
                existing.setVersion(7L);
                TurSNSiteDto payload = new TurSNSiteDto();
                payload.setName("New");
                payload.setVersion(6L);
                when(siteRepository.findByIdWithGenAi("site")).thenReturn(Optional.of(existing));
                when(siteRepository.findByNameIgnoreCase("New")).thenReturn(Optional.empty());

                org.assertj.core.api.Assertions.assertThatThrownBy(() -> api.turSNSiteUpdate("site", payload))
                                .isInstanceOf(com.viglet.turing.shared.exception.TurConflictException.class);
                verify(siteRepository, org.mockito.Mockito.never()).saveAndFlush(any());
        }

        @Test
        void testSiteUpdatePersistsRagFlags() {
                // T19/T24/T24b — the update path was previously dropping
                // ragBm25Fallback/ragHybridSearch and never knew about
                // ragBm25Source/ragSeInstance. Lock down that all four
                // round-trip through the controller now.
                TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
                TurSNSiteGenAiRepository genAiRepository = mock(TurSNSiteGenAiRepository.class);
                com.viglet.turing.searchengine.persistence.repository.TurSEInstanceRepository seRepo =
                                mock(com.viglet.turing.searchengine.persistence.repository.TurSEInstanceRepository.class);
                TurSNSiteMapper siteMapper = Mappers.getMapper(TurSNSiteMapper.class);
                TurSNSiteAPI api = new TurSNSiteAPI(siteRepository,
                                mock(TurSNSiteLocaleRepository.class), genAiRepository,
                                seRepo,
                                mock(TurSNTemplate.class), mock(TurSNQueue.class),
                                mock(TurSearchEnginePluginFactory.class), siteMapper,
                                mock(org.springframework.context.ApplicationEventPublisher.class),
                                mock(com.viglet.turing.tenant.TurTenantQuotaService.class),
                                mock(com.viglet.turing.sn.api.TurSNSiteAgents.class),
                                new com.viglet.turing.sn.web.queue.TurSNIndexingIssues(),
                                siteId -> java.util.Optional.empty(), pending());

                TurSNSite existing = new TurSNSite();
                TurSNSiteGenAi existingGenAi = new TurSNSiteGenAi();
                existingGenAi.setRagBm25Fallback(true);
                existingGenAi.setRagHybridSearch(true);
                existingGenAi.setRagBm25Source(
                                com.viglet.turing.sn.persistence.model.genai.TurRagBm25Source.EMBEDDED);
                existing.setTurSNSiteGenAi(existingGenAi);

                TurSEInstance seInstance = new TurSEInstance();
                seInstance.setId("se-1");

                TurSNSiteDto payload = new TurSNSiteDto();
                payload.setName("X");
                TurSNSiteGenAi payloadGenAi = new TurSNSiteGenAi();
                payloadGenAi.setRagBm25Fallback(false);
                payloadGenAi.setRagHybridSearch(false);
                payloadGenAi.setRagBm25Source(
                                com.viglet.turing.sn.persistence.model.genai.TurRagBm25Source.SE_INSTANCE);
                payloadGenAi.setRagSeInstanceId("se-1");
                // T383 — public-search ranking mode round-trips alongside the RAG flags.
                payloadGenAi.setSnRankingMode(
                                com.viglet.turing.sn.persistence.model.genai.TurSNRankingMode.HYBRID_RRF);
                payload.setTurSNSiteGenAi(payloadGenAi);

                when(siteRepository.findByIdWithGenAi("site")).thenReturn(Optional.of(existing));
                when(siteRepository.findByNameIgnoreCase("X")).thenReturn(Optional.empty());
                when(seRepo.existsById("se-1")).thenReturn(true);

                api.turSNSiteUpdate("site", payload);

                assertThat(existingGenAi.isRagBm25Fallback()).isFalse();
                assertThat(existingGenAi.isRagHybridSearch()).isFalse();
                assertThat(existingGenAi.getRagBm25Source())
                                .isEqualTo(com.viglet.turing.sn.persistence.model.genai.TurRagBm25Source.SE_INSTANCE);
                assertThat(existingGenAi.getRagSeInstanceId()).isEqualTo("se-1");
                assertThat(existingGenAi.getSnRankingMode())
                                .isEqualTo(com.viglet.turing.sn.persistence.model.genai.TurSNRankingMode.HYBRID_RRF);
                verify(genAiRepository).save(existingGenAi);
        }

        /**
         * T1407 — every GenAI field but the id survives a site PUT. Each field gets a value
         * other than its default, so a field the controller forgets to copy keeps the default
         * and fails here, including one added after this test was written.
         */
        @Test
        void everyGenAiFieldRoundTripsThroughASiteUpdate() throws Exception {
                TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
                com.viglet.turing.searchengine.persistence.repository.TurSEInstanceRepository seRepo =
                                mock(com.viglet.turing.searchengine.persistence.repository.TurSEInstanceRepository.class);
                com.viglet.turing.sn.api.TurSNSiteAgents siteAgents = mock(com.viglet.turing.sn.api.TurSNSiteAgents.class);
                TurSNSiteAPI api = new TurSNSiteAPI(siteRepository, mock(TurSNSiteLocaleRepository.class),
                                mock(TurSNSiteGenAiRepository.class), seRepo, mock(TurSNTemplate.class),
                                mock(TurSNQueue.class), mock(TurSearchEnginePluginFactory.class),
                                Mappers.getMapper(TurSNSiteMapper.class),
                                mock(org.springframework.context.ApplicationEventPublisher.class),
                                mock(com.viglet.turing.tenant.TurTenantQuotaService.class), siteAgents,
                                new com.viglet.turing.sn.web.queue.TurSNIndexingIssues(),
                                siteId -> java.util.Optional.empty(), pending());
                TurSNSite existing = new TurSNSite();
                TurSNSiteGenAi stored = new TurSNSiteGenAi();
                existing.setTurSNSiteGenAi(stored);
                TurSNSiteGenAi sent = new TurSNSiteGenAi();
                List<java.lang.reflect.Field> fields = new java.util.ArrayList<>();
                for (java.lang.reflect.Field field : TurSNSiteGenAi.class.getDeclaredFields()) {
                        if (java.lang.reflect.Modifier.isStatic(field.getModifiers()) || "id".equals(field.getName())) {
                                continue;
                        }
                        field.setAccessible(true);
                        field.set(sent, valueOtherThan(field.getType(), field.get(sent), field.getName()));
                        fields.add(field);
                }
                TurSNSiteDto payload = new TurSNSiteDto();
                payload.setName("X");
                payload.setTurSNSiteGenAi(sent);
                when(siteRepository.findByIdWithGenAi("site")).thenReturn(Optional.of(existing));
                when(siteRepository.findByNameIgnoreCase("X")).thenReturn(Optional.empty());
                when(seRepo.existsById(any())).thenReturn(true);
                when(siteAgents.agentExists(any())).thenReturn(true);

                api.turSNSiteUpdate("site", payload);

                assertThat(fields).hasSizeGreaterThan(20);
                for (java.lang.reflect.Field field : fields) {
                        assertThat(field.get(stored)).as("TurSNSiteGenAi.%s after PUT", field.getName())
                                        .isEqualTo(field.get(sent));
                }
        }

        private static Object valueOtherThan(Class<?> type, Object current, String name) {
                if (type == boolean.class || type == Boolean.class) {
                        return !Boolean.TRUE.equals(current);
                }
                if (type == int.class || type == Integer.class) {
                        return current == null ? 7 : ((Integer) current) + 7;
                }
                if (type == Double.class || type == double.class) {
                        return current == null ? 0.37 : ((Double) current) + 0.37;
                }
                if (type == String.class) {
                        return name + "-value";
                }
                if (type.isEnum()) {
                        for (Object constant : type.getEnumConstants()) {
                                if (!constant.equals(current)) {
                                        return constant;
                                }
                        }
                }
                throw new IllegalStateException("No test value for TurSNSiteGenAi." + name + " of type " + type);
        }

        @Test
        void testSiteDeleteDoesNotDeleteCores() {
                TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
                TurSNSiteMapper siteMapper = Mappers.getMapper(TurSNSiteMapper.class);
                TurSearchEnginePluginFactory pluginFactory = mock(TurSearchEnginePluginFactory.class);
                TurSNSiteAPI api = newApi(siteRepository, mock(TurSNSiteLocaleRepository.class),
                                mock(TurSNSiteGenAiRepository.class), 
                                mock(TurSNTemplate.class), mock(TurSNQueue.class),
                                pluginFactory, siteMapper);
                TurSNSite site = new TurSNSite();
                TurSEInstance instance = new TurSEInstance();
                instance.setEndpointUrl("http://localhost:8983/solr");
                seInstances.attach(site, instance);

                when(siteRepository.findById("site")).thenReturn(Optional.of(site));

                boolean result = api.turSNSiteDelete("site");

                assertThat(result).isTrue();
                verify(pluginFactory, never()).getPluginForSeInstance(any());
                verify(siteRepository).delete(site);
        }

        @Test
        void testSiteDeleteComplexRemovesReferencedObjectsBeforeDelete() {
                TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
                TurSNSiteGenAiRepository genAiRepository = mock(TurSNSiteGenAiRepository.class);
                TurSearchEnginePluginFactory pluginFactory = mock(TurSearchEnginePluginFactory.class);
                TurSNSiteMapper siteMapper = Mappers.getMapper(TurSNSiteMapper.class);
                TurSNSiteAPI api = newApi(siteRepository, mock(TurSNSiteLocaleRepository.class),
                                genAiRepository, 
                                mock(TurSNTemplate.class), mock(TurSNQueue.class),
                                pluginFactory, siteMapper);

                TurSNSite site = new TurSNSite();
                TurSEInstance instance = new TurSEInstance();
                instance.setEndpointUrl("http://localhost:8983/solr");
                seInstances.attach(site, instance);
                TurSNSiteGenAi genAi = new TurSNSiteGenAi();
                site.setTurSNSiteGenAi(genAi);

                site.getTurSNSiteFields().add(new TurSNSiteField());
                site.getTurSNSiteFieldExts().add(new TurSNSiteFieldExt());
                site.getTurSNSiteSpotlights().add(new TurSNSiteSpotlight());
                site.getTurSNRankingExpressions().add(new TurSNRankingExpression());

                TurSNSiteMergeProviders mergeProvider1 = new TurSNSiteMergeProviders();
                TurSNSiteMergeProviders mergeProvider2 = new TurSNSiteMergeProviders();
                site.getTurSNSiteMergeProviders().add(mergeProvider1);
                site.getTurSNSiteMergeProviders().add(mergeProvider2);

                when(siteRepository.findById("site")).thenReturn(Optional.of(site));

                boolean result = api.turSNSiteDelete("site");

                assertThat(result).isTrue();
                assertThat(site.getTurSNSiteFields()).isEmpty();
                assertThat(site.getTurSNSiteFieldExts()).isEmpty();
                assertThat(site.getTurSNSiteSpotlights()).isEmpty();
                assertThat(site.getTurSNRankingExpressions()).isEmpty();
                assertThat(site.getTurSNSiteMergeProviders()).isEmpty();
                assertThat(site.getTurSNSiteGenAi()).isNull();
                verify(pluginFactory, never()).getPluginForSeInstance(any());

                InOrder inOrder = inOrder(siteRepository);
                inOrder.verify(siteRepository).flush();
                inOrder.verify(siteRepository).delete(site);
                verify(genAiRepository).delete(genAi);
        }

        @Test
        void testSiteAddPersistsAndCreatesTemplate() {
                TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
                TurSNSiteGenAiRepository genAiRepository = mock(TurSNSiteGenAiRepository.class);
                TurSNTemplate template = mock(TurSNTemplate.class);
                TurSNSiteMapper siteMapper = Mappers.getMapper(TurSNSiteMapper.class);
                TurSNSiteAPI api = newApi(siteRepository,
                                mock(TurSNSiteLocaleRepository.class), genAiRepository,
                                template, mock(TurSNQueue.class),
                                mock(TurSearchEnginePluginFactory.class), siteMapper);
                TurSNSiteDto site = new TurSNSiteDto();
                site.setTurSNSiteGenAi(new TurSNSiteGenAi());
                Principal principal = () -> "admin";
                when(siteRepository.findByNameIgnoreCase(any())).thenReturn(Optional.empty());

                TurSNSiteDto result = (TurSNSiteDto) api.turSNSiteAdd(site, principal).getBody();

                assertThat(result).isNotNull();
                assertThat(result.getTurSNSiteGenAi()).isNotNull();
                verify(genAiRepository).save(any(TurSNSiteGenAi.class));
                verify(siteRepository, times(1)).save(any(TurSNSite.class));
                verify(template).createSNSite(any(TurSNSite.class), org.mockito.ArgumentMatchers.eq("admin"),
                                org.mockito.ArgumentMatchers.eq(Locale.US));
        }

        @Test
        void testMonitoringStatusReturnsCounts() {
                TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
                TurSNSiteLocaleRepository localeRepository = mock(TurSNSiteLocaleRepository.class);
                TurSNQueue queue = mock(TurSNQueue.class);
                TurSearchEnginePluginFactory pluginFactory = mock(TurSearchEnginePluginFactory.class);
                TurSearchEnginePlugin plugin = mock(TurSearchEnginePlugin.class);
                TurSNSiteMapper siteMapper = Mappers.getMapper(TurSNSiteMapper.class);
                TurSNSiteAPI api = newApi(siteRepository, localeRepository,
                                mock(TurSNSiteGenAiRepository.class), 
                                mock(TurSNTemplate.class), queue, pluginFactory,
                                siteMapper);
                TurSNSite site = new TurSNSite();
                TurSNSiteLocale locale = new TurSNSiteLocale();

                when(siteRepository.findById("site")).thenReturn(Optional.of(site));
                when(localeRepository.findByTurSNSite(org.mockito.ArgumentMatchers.any(),
                                org.mockito.ArgumentMatchers.eq(site)))
                                .thenReturn(List.of(locale));
                when(queue.getQueueSize()).thenReturn(2);
                when(pluginFactory.getPluginForSeInstance(com.viglet.turing.sn.api.TurSNSites.seInstanceIdOf(site))).thenReturn(plugin);
                when(plugin.getDocumentTotal(TurSNSiteRefs.toSE(locale))).thenReturn(5L);

                TurSNSiteMonitoringStatusBean result = api.turSNSiteMonitoringStatus("site");

                assertThat(result.getQueue()).isEqualTo(2);
                assertThat(result.getDocuments()).isEqualTo(5);
                // T1434 - no count has run, so the missing fields stay absent.
                assertThat(result.getRagMissing()).isNull();
                assertThat(result.getRagMissingCountedAt()).isNull();
        }

        @Test
        void theMonitoringStatusRepeatsTheLastMissingCount() {
                // T1434 - read from the SPI, never counted on a poll.
                TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
                java.time.Instant countedAt = java.time.Instant.parse("2026-12-07T04:37:00Z");
                TurSNSiteAPI api = new TurSNSiteAPI(siteRepository, mock(TurSNSiteLocaleRepository.class),
                                mock(TurSNSiteGenAiRepository.class),
                                mock(com.viglet.turing.searchengine.persistence.repository.TurSEInstanceRepository.class),
                                mock(TurSNTemplate.class), mock(TurSNQueue.class),
                                mock(TurSearchEnginePluginFactory.class), Mappers.getMapper(TurSNSiteMapper.class),
                                mock(org.springframework.context.ApplicationEventPublisher.class),
                                mock(com.viglet.turing.tenant.TurTenantQuotaService.class),
                                mock(com.viglet.turing.sn.api.TurSNSiteAgents.class),
                                new com.viglet.turing.sn.web.queue.TurSNIndexingIssues(),
                                siteId -> "site-1".equals(siteId)
                                                ? Optional.of(new com.viglet.turing.sn.api.TurSNRagMissingCounts.Count(
                                                                70, 3, countedAt))
                                                : Optional.empty(),
                                pending());
                TurSNSite site = new TurSNSite();
                site.setId("site-1");
                when(siteRepository.findById("site-1")).thenReturn(Optional.of(site));

                TurSNSiteMonitoringStatusBean result = api.turSNSiteMonitoringStatus("site-1");

                assertThat(result.getRagMissing()).isEqualTo(70);
                assertThat(result.getRagEmpty()).isEqualTo(3);
                assertThat(result.getRagMissingCountedAt()).isEqualTo(countedAt);
        }
}

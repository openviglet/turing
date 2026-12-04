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

package com.viglet.turing.exchange.onstartup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.env.MockEnvironment;

import com.viglet.turing.answer.exchange.TurSNSiteContentExchangeService;
import com.viglet.turing.llm.provider.llm.TurHuggingFaceEmbeddingModelFactory;
import com.viglet.turing.llm.provider.llm.TurLocalEmbeddingModelFactory;
import com.viglet.turing.agent.persistence.model.TurAIAgent;
import com.viglet.turing.llm.persistence.model.embedding.TurEmbeddingModel;
import com.viglet.turing.llm.persistence.model.store.TurStoreInstance;
import com.viglet.turing.llm.persistence.model.store.TurStoreVendor;
import com.viglet.turing.agent.persistence.repository.TurAIAgentRepository;
import com.viglet.turing.llm.persistence.repository.embedding.TurEmbeddingModelRepository;
import com.viglet.turing.sn.api.TurSNSites;
import com.viglet.turing.llm.persistence.repository.store.TurStoreInstanceRepository;
import com.viglet.turing.llm.persistence.repository.store.TurStoreVendorRepository;
import com.viglet.turing.system.TurGlobalSettingsService;

/**
 * T1088 — the RAG bootstrap converges each piece the default agent lacks, so the
 * seed's own vector store no longer stops the embedding model from being made.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.4
 */
@ExtendWith(MockitoExtension.class)
class TurDefaultRagInfraOnStartupTest {

    @Mock
    private TurEmbeddingModelRepository turEmbeddingModelRepository;
    @Mock
    private TurStoreInstanceRepository turStoreInstanceRepository;
    @Mock
    private TurStoreVendorRepository turStoreVendorRepository;
    @Mock
    private TurAIAgentRepository turAIAgentRepository;
    @Mock
    private TurSNSites turSNSiteRepository;
    @Mock
    private TurGlobalSettingsService settings;
    @Mock
    private TurLocalEmbeddingModelFactory localEmbeddingModelFactory;
    @Mock
    private TurHuggingFaceEmbeddingModelFactory huggingFaceEmbeddingModelFactory;
    @Mock
    private TurSNSiteContentExchangeService contentExchangeService;
    @Mock
    private com.viglet.turing.rag.TurRagContextBuilder ragContextBuilder;

    private TurDefaultRagInfraOnStartup runner;
    private TurAIAgent agent;
    /** The global defaults, as the settings service would hold them across calls. */
    private final String[] defaultModelId = {null};
    private final String[] defaultStoreId = {null};

    @BeforeEach
    void setUp() {
        // No background reindex in a unit test: the warm-up thread only touches mocks.
        MockEnvironment environment = new MockEnvironment()
                .withProperty("turing.startup.default-rag.reindex", "false");
        runner = new TurDefaultRagInfraOnStartup(environment, turEmbeddingModelRepository,
                turStoreInstanceRepository, turStoreVendorRepository, turAIAgentRepository, turSNSiteRepository,
                settings, localEmbeddingModelFactory, huggingFaceEmbeddingModelFactory, contentExchangeService,
                ragContextBuilder,
                new com.viglet.turing.agent.TurAgentRagInfra(ragContextBuilder, turStoreInstanceRepository, settings));
        agent = new TurAIAgent();
        agent.setId("agent-1");
        when(settings.getDefaultAiAgentId()).thenReturn("agent-1");
        when(turAIAgentRepository.findById("agent-1")).thenReturn(Optional.of(agent));
        lenient().when(settings.getDefaultEmbeddingModelId()).thenAnswer(inv -> defaultModelId[0]);
        lenient().when(settings.getDefaultEmbeddingStoreId()).thenAnswer(inv -> defaultStoreId[0]);
        lenient().doAnswer(inv -> defaultModelId[0] = inv.getArgument(0))
                .when(settings).updateDefaultEmbeddingModelId(any());
        lenient().doAnswer(inv -> defaultStoreId[0] = inv.getArgument(0))
                .when(settings).updateDefaultEmbeddingStoreId(any());
        // T1315 — the agent stores ids, so a created row needs the id JPA would assign.
        lenient().when(turEmbeddingModelRepository.save(any(TurEmbeddingModel.class))).thenAnswer(inv -> {
            TurEmbeddingModel saved = inv.getArgument(0);
            if (saved.getId() == null) {
                saved.setId("created-model");
            }
            return saved;
        });
        lenient().when(turStoreInstanceRepository.save(any(TurStoreInstance.class))).thenAnswer(inv -> {
            TurStoreInstance saved = inv.getArgument(0);
            if (saved.getId() == null) {
                saved.setId("created-store");
            }
            return saved;
        });
    }

    private static TurStoreInstance luceneStore(String id) {
        TurStoreVendor vendor = new TurStoreVendor();
        vendor.setId("LUCENE");
        TurStoreInstance store = new TurStoreInstance();
        store.setId(id);
        store.setTitle("Default Vector Store");
        store.setTurStoreVendor(vendor);
        store.setEnabled(1);
        return store;
    }

    @Test
    @DisplayName("The seed's own Lucene store is adopted and the missing embedding model is created")
    void seedStoreIsAdoptedAndTheModelCreated() {
        TurStoreInstance seedStore = luceneStore("seed-store");
        when(turEmbeddingModelRepository.count()).thenReturn(0L);
        when(turStoreInstanceRepository.findAll()).thenReturn(List.of(seedStore));

        runner.run(null);

        // T1417 — both pieces are the global defaults now, so the agent follows them.
        assertThat(defaultModelId[0]).isEqualTo("created-model");
        assertThat(agent.getEmbeddingModelInstanceId()).isNull();
        verify(turEmbeddingModelRepository).save(org.mockito.ArgumentMatchers.<TurEmbeddingModel>argThat(
                m -> TurHuggingFaceEmbeddingModelFactory.PROVIDER_TYPE.equals(m.getProviderType())));
        assertThat(agent.getStoreInstanceId()).isNull();
        assertThat(agent.isRagEnabled()).isTrue();
        verify(turStoreInstanceRepository, never()).save(any());
        verify(settings).updateDefaultEmbeddingStoreId("seed-store");
        verify(turAIAgentRepository).save(agent);
    }

    @Test
    @DisplayName("A fresh install gets both pieces created, and the agent follows them")
    void freshInstallCreatesBoth() {
        TurStoreVendor vendor = new TurStoreVendor();
        vendor.setId("LUCENE");
        when(turEmbeddingModelRepository.count()).thenReturn(0L);
        when(turStoreInstanceRepository.findAll()).thenReturn(List.of());
        when(turStoreInstanceRepository.count()).thenReturn(0L);
        when(turStoreVendorRepository.findById("LUCENE")).thenReturn(Optional.of(vendor));

        runner.run(null);

        // T1417 — the created pieces are the global defaults, and the agent follows
        // them rather than pinning them, so a later change of default moves it too.
        assertThat(defaultModelId[0]).isEqualTo("created-model");
        assertThat(defaultStoreId[0]).isEqualTo("created-store");
        assertThat(agent.getEmbeddingModelInstanceId()).isNull();
        assertThat(agent.getStoreInstanceId()).isNull();
        verify(turStoreInstanceRepository).save(org.mockito.ArgumentMatchers.<TurStoreInstance>argThat(
                s -> s.getTurStoreVendor() == vendor));
        assertThat(agent.isRagEnabled()).isTrue();
    }

    @Test
    @DisplayName("T1417 — a second boot after a fresh install does nothing")
    void aSecondBootDoesNothing() {
        defaultModelId[0] = "created-model";
        defaultStoreId[0] = "created-store";
        agent.setRagEnabled(true);

        runner.run(null);

        verify(turAIAgentRepository, never()).save(any());
        verify(turEmbeddingModelRepository, never()).save(any());
        verify(huggingFaceEmbeddingModelFactory, never()).resolve(any());
        verify(contentExchangeService, never()).reindexVectorStore(any(), any());
    }

    @Test
    @DisplayName("T1417 — an agent that follows the defaults with RAG off keeps RAG off")
    void anAgentFollowingTheDefaultsWithRagOffIsLeftAlone() {
        defaultModelId[0] = "model-1";
        defaultStoreId[0] = "store-1";

        runner.run(null);

        assertThat(agent.isRagEnabled()).isFalse();
        verify(turAIAgentRepository, never()).save(any());
    }

    @Test
    @DisplayName("T1414 — a default that is an LLM instance (no legacy row) is adopted, not skipped")
    void anInstanceBackedDefaultIsAdopted() {
        // The unified resolver adapts an embedding-capable LLM instance; the legacy
        // table never holds it, which is what the old findById missed.
        TurEmbeddingModel instanceModel = new TurEmbeddingModel();
        instanceModel.setId("ollama-1");
        instanceModel.setProviderType("OLLAMA");
        instanceModel.setEnabled(1);
        defaultModelId[0] = "ollama-1";
        when(ragContextBuilder.resolveEmbeddingEntity("ollama-1")).thenReturn(instanceModel);
        when(turStoreInstanceRepository.findAll()).thenReturn(List.of(luceneStore("seed-store")));

        runner.run(null);

        // T1417 — adopting the existing default writes no id onto the agent.
        assertThat(agent.getEmbeddingModelInstanceId()).isNull();
        assertThat(agent.getStoreInstanceId()).isNull();
        assertThat(agent.isRagEnabled()).isTrue();
        verify(turEmbeddingModelRepository, never()).findById(any());
        verify(turEmbeddingModelRepository, never()).save(any());
    }

    @Test
    @DisplayName("T1417 — an agent pinned to a model other than the default keeps it")
    void anAgentPinnedToAnotherModelKeepsIt() {
        TurEmbeddingModel own = new TurEmbeddingModel();
        own.setId("own-model");
        own.setEnabled(1);
        agent.setEmbeddingModelInstanceId("own-model");
        defaultModelId[0] = "model-1";
        when(ragContextBuilder.resolveEmbeddingEntity("own-model")).thenReturn(own);
        when(turStoreInstanceRepository.findAll()).thenReturn(List.of(luceneStore("seed-store")));

        runner.run(null);

        assertThat(agent.getEmbeddingModelInstanceId()).isEqualTo("own-model");
        assertThat(agent.getStoreInstanceId()).isNull();
        assertThat(defaultStoreId[0]).isEqualTo("seed-store");
        assertThat(agent.isRagEnabled()).isTrue();
    }

    @Test
    @DisplayName("Existing models with no default are not picked among, and the agent is left as it was")
    void existingModelsWithoutADefaultAreNotPickedAmong() {
        when(turEmbeddingModelRepository.count()).thenReturn(2L);

        runner.run(null);

        assertThat(agent.getEmbeddingModelInstanceId()).isNull();
        assertThat(agent.isRagEnabled()).isFalse();
        verify(turAIAgentRepository, never()).save(any());
    }

    @Test
    @DisplayName("An agent that already has a model and a store is left alone")
    void wiredAgentIsLeftAlone() {
        agent.setEmbeddingModelInstanceId("mine-model");
        agent.setStoreInstanceId("mine");
        lenient().when(turEmbeddingModelRepository.count()).thenReturn(0L);

        runner.run(null);

        verify(turAIAgentRepository, never()).save(any());
        verify(settings, never()).updateDefaultEmbeddingStoreId(any());
    }
}

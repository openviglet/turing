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
package com.viglet.turing.agent;

import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.viglet.turing.agent.persistence.model.TurAIAgent;
import com.viglet.turing.llm.persistence.model.embedding.TurEmbeddingModel;
import com.viglet.turing.llm.persistence.model.store.TurStoreInstance;
import com.viglet.turing.llm.persistence.repository.store.TurStoreInstanceRepository;
import com.viglet.turing.rag.TurRagContextBuilder;
import com.viglet.turing.system.TurGlobalSettingsService;

/**
 * Resolves an agent's RAG infrastructure (T1315). The agent holds its embedding
 * model and its vector store by id, because they belong to the llm and rag modules;
 * this reads each through the module that owns it, so callers that need the entity
 * ask here rather than walking a cross-module JPA association.
 *
 * <p>The two lookups replace the join-fetch {@code TurAIAgentRepository.findById}
 * used to do on every chat turn: two primary-key reads inside the turn's
 * transaction instead of two joins.
 *
 * <p>T1414 — the embedding model resolves through
 * {@link TurRagContextBuilder#resolveEmbeddingEntity}, the same reader the
 * embedding-model list and the RAG build use: an embedding-capable LLM instance
 * first, then a legacy {@code embedding_model} row. Reading the legacy table alone
 * lost every model the list offers since T757.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
@Component
public class TurAgentRagInfra {

    private final TurRagContextBuilder ragContextBuilder;
    private final TurStoreInstanceRepository storeInstanceRepository;
    private final TurGlobalSettingsService globalSettingsService;

    public TurAgentRagInfra(TurRagContextBuilder ragContextBuilder,
            TurStoreInstanceRepository storeInstanceRepository,
            TurGlobalSettingsService globalSettingsService) {
        this.ragContextBuilder = ragContextBuilder;
        this.storeInstanceRepository = storeInstanceRepository;
        this.globalSettingsService = globalSettingsService;
    }

    /** The agent's embedding model, or empty when it has none or the id resolves to nothing. */
    public Optional<TurEmbeddingModel> embeddingModel(TurAIAgent agent) {
        if (agent == null || agent.getEmbeddingModelInstanceId() == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(ragContextBuilder.resolveEmbeddingEntity(agent.getEmbeddingModelInstanceId()));
    }

    /** The agent's vector store, or empty when it has none or the row is gone. */
    public Optional<TurStoreInstance> store(TurAIAgent agent) {
        if (agent == null || agent.getStoreInstanceId() == null) {
            return Optional.empty();
        }
        return storeInstanceRepository.findById(agent.getStoreInstanceId());
    }

    /**
     * T1414 — the embedding model id the agent runs on: its own, else the global
     * default. Saving an agent already read a null model as "the default"
     * ({@code canEnableRag}); every runtime reader now reads it the same way, so an
     * agent with no model of its own follows a change of default. {@code null} when
     * neither is set. Reads no table.
     */
    public String effectiveEmbeddingModelId(TurAIAgent agent) {
        if (agent == null) {
            return null;
        }
        return ownOrDefault(agent.getEmbeddingModelInstanceId(), globalSettingsService.getDefaultEmbeddingModelId());
    }

    /** T1414 — the store id the agent runs on: its own, else the global default store. */
    public String effectiveStoreId(TurAIAgent agent) {
        if (agent == null) {
            return null;
        }
        return ownOrDefault(agent.getStoreInstanceId(), globalSettingsService.getDefaultEmbeddingStoreId());
    }

    /** T1414 — {@link #effectiveEmbeddingModelId}, resolved; empty when it resolves to nothing. */
    public Optional<TurEmbeddingModel> effectiveEmbeddingModel(TurAIAgent agent) {
        String id = effectiveEmbeddingModelId(agent);
        return id == null ? Optional.empty() : Optional.ofNullable(ragContextBuilder.resolveEmbeddingEntity(id));
    }

    /** T1414 — {@link #effectiveStoreId}, resolved; empty when the row is gone. */
    public Optional<TurStoreInstance> effectiveStore(TurAIAgent agent) {
        String id = effectiveStoreId(agent);
        return id == null ? Optional.empty() : storeInstanceRepository.findById(id);
    }

    private static String ownOrDefault(String own, String fallback) {
        if (StringUtils.hasText(own)) {
            return own;
        }
        return StringUtils.hasText(fallback) ? fallback : null;
    }
}

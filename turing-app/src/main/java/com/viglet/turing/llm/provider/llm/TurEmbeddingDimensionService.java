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
package com.viglet.turing.llm.provider.llm;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.viglet.turing.llm.persistence.model.TurLLMInstance;
import com.viglet.turing.llm.persistence.model.embedding.TurEmbeddingModel;
import com.viglet.turing.llm.persistence.repository.TurLLMInstanceRepository;
import com.viglet.turing.llm.persistence.repository.embedding.TurEmbeddingModelRepository;
import com.viglet.turing.system.TurGlobalSettingsService;

import lombok.extern.slf4j.Slf4j;

/**
 * Detects a candidate embedding model's dimension and warns when it differs
 * from the platform's current default (T627). Embedding dimension is
 * load-bearing: change it and every already-indexed vector is invalid until a
 * reindex, and the vector store's field must match — so the picker surfaces the
 * mismatch <b>before</b> the model is saved.
 *
 * <p>Dimension is probed from the HuggingFace {@code config.json}
 * ({@code hidden_size}) via {@link TurHuggingFaceRepoResolver#probeDimensions}
 * — free, no key, no download. The current default's dimension is probed the
 * same way when the default is itself a {@code HUGGINGFACE} model; otherwise it
 * is unknown ({@code null}) and no mismatch is asserted (remote LLM embedding
 * dimensions would need a billed one-shot embed — out of scope here).
 *
 * @author Alexandre Oliveira
 * @since 2026.3.4
 */
@Slf4j
@Service
public class TurEmbeddingDimensionService {

    /**
     * @param dimensions        the candidate model's embedding dimension (null = unknown)
     * @param defaultDimensions the current default model's dimension (null = unknown)
     * @param differs           both known AND unequal — a save means reindex + matching store
     */
    public record DimensionCheck(Integer dimensions, Integer defaultDimensions, boolean differs) {
    }

    private final TurHuggingFaceRepoResolver repoResolver;
    private final TurGlobalSettingsService globalSettingsService;
    private final TurEmbeddingModelRepository embeddingModelRepository;
    private final TurLLMInstanceRepository llmInstanceRepository;

    public TurEmbeddingDimensionService(TurHuggingFaceRepoResolver repoResolver,
            TurGlobalSettingsService globalSettingsService,
            TurEmbeddingModelRepository embeddingModelRepository,
            TurLLMInstanceRepository llmInstanceRepository) {
        this.repoResolver = repoResolver;
        this.globalSettingsService = globalSettingsService;
        this.embeddingModelRepository = embeddingModelRepository;
        this.llmInstanceRepository = llmInstanceRepository;
    }

    /** Dimension of a HuggingFace repo vs. the current default embedding model. */
    public DimensionCheck checkHuggingFace(String repoId) {
        Integer dimensions = repoResolver.probeDimensions(repoId);
        Integer defaultDimensions = currentDefaultDimensions();
        boolean differs = dimensions != null && defaultDimensions != null
                && !dimensions.equals(defaultDimensions);
        return new DimensionCheck(dimensions, defaultDimensions, differs);
    }

    /**
     * Dimension of the current global default embedding model, or {@code null}
     * when there is none, it is not a {@code HUGGINGFACE} model, or the probe
     * fails. Best-effort — only used to warn, never to block.
     */
    private Integer currentDefaultDimensions() {
        String defaultId = globalSettingsService.getDefaultEmbeddingModelId();
        if (!StringUtils.hasText(defaultId)) {
            return null;
        }
        String repoId = embeddingModelRepository.findById(defaultId)
                .filter(model -> TurHuggingFaceEmbeddingModelFactory.PROVIDER_TYPE
                        .equalsIgnoreCase(model.getProviderType()))
                .map(TurEmbeddingModel::getModelReference)
                .orElseGet(() -> instanceRepoId(defaultId));
        return StringUtils.hasText(repoId) ? repoResolver.probeDimensions(repoId) : null;
    }

    /**
     * T1414 — since T757 the default may be an embedding-capable LLM instance with
     * no legacy row. A HuggingFace one carries its repo id as the embedding model
     * name; any other vendor's dimension stays unknown, as before.
     */
    private String instanceRepoId(String id) {
        return llmInstanceRepository.findById(id)
                .filter(inst -> inst.getTurLLMVendor() != null
                        && TurHuggingFaceEmbeddingModelFactory.PROVIDER_TYPE
                                .equalsIgnoreCase(inst.getTurLLMVendor().getId()))
                .map(TurLLMInstance::getEmbeddingModelName)
                .orElse(null);
    }
}

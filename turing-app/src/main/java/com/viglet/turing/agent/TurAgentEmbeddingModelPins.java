/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.viglet.turing.agent;

import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.viglet.turing.agent.persistence.repository.TurAIAgentRepository;
import com.viglet.turing.system.TurEmbeddingModelPins;

/**
 * T1414 — the agents a change of the default embedding model leaves on another
 * model: those holding a model id of their own. Their vectors were written with
 * that model, so they keep it until someone moves them and reindexes; the global
 * settings answer names them instead of moving them silently.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
@Component
public class TurAgentEmbeddingModelPins implements TurEmbeddingModelPins {

    private final TurAIAgentRepository turAIAgentRepository;

    public TurAgentEmbeddingModelPins(TurAIAgentRepository turAIAgentRepository) {
        this.turAIAgentRepository = turAIAgentRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PinnedAgent> pinnedToAnotherModel(String embeddingModelId) {
        if (!StringUtils.hasText(embeddingModelId)) {
            return List.of();
        }
        return turAIAgentRepository.findAll().stream()
                .filter(agent -> StringUtils.hasText(agent.getEmbeddingModelInstanceId())
                        && !agent.getEmbeddingModelInstanceId().equals(embeddingModelId))
                .map(agent -> new PinnedAgent(agent.getId(), agent.getTitle(),
                        agent.getEmbeddingModelInstanceId()))
                .sorted(Comparator.comparing(PinnedAgent::title,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
    }
}

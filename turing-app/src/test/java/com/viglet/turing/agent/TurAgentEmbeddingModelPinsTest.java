package com.viglet.turing.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.viglet.turing.agent.persistence.model.TurAIAgent;
import com.viglet.turing.agent.persistence.repository.TurAIAgentRepository;
import com.viglet.turing.system.TurEmbeddingModelPins.PinnedAgent;

/**
 * T1414 — the agents a new default embedding model leaves behind are the ones
 * holding another model of their own; an agent with none follows the default.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurAgentEmbeddingModelPinsTest {

    private final TurAIAgentRepository repository = mock(TurAIAgentRepository.class);
    private final TurAgentEmbeddingModelPins pins = new TurAgentEmbeddingModelPins(repository);

    private static TurAIAgent agent(String id, String title, String embeddingModelId) {
        TurAIAgent agent = new TurAIAgent();
        agent.setId(id);
        agent.setTitle(title);
        agent.setEmbeddingModelInstanceId(embeddingModelId);
        return agent;
    }

    @Test
    void namesOnlyTheAgentsPinnedToAnotherModel() {
        when(repository.findAll()).thenReturn(List.of(
                agent("a1", "Support", "minilm"),
                agent("a2", "Default Agent", "minilm"),
                agent("a3", "Follows the default", null),
                agent("a4", "Already moved", "bge-m3")));

        assertThat(pins.pinnedToAnotherModel("bge-m3")).containsExactly(
                new PinnedAgent("a2", "Default Agent", "minilm"),
                new PinnedAgent("a1", "Support", "minilm"));
    }

    @Test
    void aBlankDefaultNamesNobodyAndReadsNothing() {
        assertThat(pins.pinnedToAnotherModel("")).isEmpty();
        verifyNoInteractions(repository);
    }
}

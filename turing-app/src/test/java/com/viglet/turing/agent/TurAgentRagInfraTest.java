package com.viglet.turing.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.viglet.turing.agent.persistence.model.TurAIAgent;
import com.viglet.turing.llm.persistence.model.embedding.TurEmbeddingModel;
import com.viglet.turing.llm.persistence.model.store.TurStoreInstance;
import com.viglet.turing.llm.persistence.repository.store.TurStoreInstanceRepository;
import com.viglet.turing.rag.TurRagContextBuilder;

/**
 * T1315 — an agent's embedding model and store are read by id from their own modules;
 * T1414 — the model through the unified resolver, so an LLM-instance id resolves too.
 */
class TurAgentRagInfraTest {

    private final TurRagContextBuilder ragContextBuilder = mock(TurRagContextBuilder.class);
    private final TurStoreInstanceRepository stores = mock(TurStoreInstanceRepository.class);
    private final com.viglet.turing.system.TurGlobalSettingsService settings =
            mock(com.viglet.turing.system.TurGlobalSettingsService.class);
    private final TurAgentRagInfra infra = new TurAgentRagInfra(ragContextBuilder, stores, settings);

    @Test
    void aNullModelAndStoreFollowTheGlobalDefaults() {
        // T1414 — what a save already meant by null is what the runtime reads.
        TurEmbeddingModel defaultModel = new TurEmbeddingModel();
        TurStoreInstance defaultStore = new TurStoreInstance();
        when(settings.getDefaultEmbeddingModelId()).thenReturn("default-emb");
        when(settings.getDefaultEmbeddingStoreId()).thenReturn("default-store");
        when(ragContextBuilder.resolveEmbeddingEntity("default-emb")).thenReturn(defaultModel);
        when(stores.findById("default-store")).thenReturn(Optional.of(defaultStore));
        TurAIAgent agent = new TurAIAgent();

        assertThat(infra.effectiveEmbeddingModel(agent)).containsSame(defaultModel);
        assertThat(infra.effectiveStore(agent)).containsSame(defaultStore);
        // The agent's own pin is unchanged: exports read it, never the default.
        assertThat(infra.embeddingModel(agent)).isEmpty();
    }

    @Test
    void aPinnedAgentKeepsItsOwnModelOverTheDefault() {
        TurAIAgent agent = new TurAIAgent();
        agent.setEmbeddingModelInstanceId("mine");
        org.mockito.Mockito.lenient().when(settings.getDefaultEmbeddingModelId()).thenReturn("default-emb");

        assertThat(infra.effectiveEmbeddingModelId(agent)).isEqualTo("mine");
    }

    @Test
    void noOwnIdAndNoDefaultIsNone() {
        when(settings.getDefaultEmbeddingModelId()).thenReturn("");
        when(settings.getDefaultEmbeddingStoreId()).thenReturn(null);

        assertThat(infra.effectiveEmbeddingModelId(new TurAIAgent())).isNull();
        assertThat(infra.effectiveStore(new TurAIAgent())).isEmpty();
    }

    @Test
    void resolvesBothByTheIdsTheAgentHolds() {
        TurEmbeddingModel model = new TurEmbeddingModel();
        TurStoreInstance store = new TurStoreInstance();
        when(ragContextBuilder.resolveEmbeddingEntity("emb-1")).thenReturn(model);
        when(stores.findById("store-1")).thenReturn(Optional.of(store));
        TurAIAgent agent = new TurAIAgent();
        agent.setEmbeddingModelInstanceId("emb-1");
        agent.setStoreInstanceId("store-1");

        assertThat(infra.embeddingModel(agent)).containsSame(model);
        assertThat(infra.store(agent)).containsSame(store);
    }

    @Test
    void anIdNeitherTableHoldsReadsEmpty() {
        TurAIAgent agent = new TurAIAgent();
        agent.setEmbeddingModelInstanceId("gone");

        assertThat(infra.embeddingModel(agent)).isEmpty();
    }

    @Test
    void anAgentWithoutIdsOrNoAgentReadsNothing() {
        assertThat(infra.embeddingModel(new TurAIAgent())).isEmpty();
        assertThat(infra.store(null)).isEmpty();
        verifyNoInteractions(ragContextBuilder, stores);
    }
}

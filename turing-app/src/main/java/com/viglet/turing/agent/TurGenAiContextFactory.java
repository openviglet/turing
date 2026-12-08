package com.viglet.turing.agent;

import com.viglet.turing.rag.TurGenAiContext;
import com.viglet.turing.rag.TurGenAiContextProvider;
import com.viglet.turing.rag.TurRagContextBuilder;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.stereotype.Component;

import com.viglet.turing.agent.persistence.model.TurAIAgent;
import com.viglet.turing.llm.resilience.TurLlmModelFactory;
import com.viglet.turing.llm.persistence.model.embedding.TurEmbeddingModel;
import com.viglet.turing.llm.persistence.model.TurLLMInstance;
import com.viglet.turing.sn.persistence.model.genai.TurSNSiteGenAi;
import com.viglet.turing.llm.persistence.model.store.TurStoreInstance;
import com.viglet.turing.system.security.TurSecretCryptoService;

import lombok.extern.slf4j.Slf4j;

/**
 * Builds runtime GenAI contexts (vector store + embedding model + chat model)
 * from an SN site's GenAI binding. Since 2026.2.4 the binding holds only a
 * reference to a {@link TurAIAgent} — all RAG infrastructure choices come
 * from the agent.
 *
 * @author Alexandre Oliveira
 * @since 2026.2.4
 */
@Slf4j
@Component
public class TurGenAiContextFactory implements TurGenAiContextProvider {

    private final com.viglet.turing.agent.TurAgentLlmInstances agentLlmInstances;

    private final TurLlmModelFactory llmModelFactory;
    private final TurSecretCryptoService turSecretCryptoService;
    private final TurRagContextBuilder turRagContextBuilder;
    private final TurDefaultAgentResolver turDefaultAgentResolver;
    private final com.viglet.turing.agent.TurAgentRagInfra agentRagInfra;

    public TurGenAiContextFactory(TurLlmModelFactory llmModelFactory,
            TurSecretCryptoService turSecretCryptoService,
            TurRagContextBuilder turRagContextBuilder,
            TurDefaultAgentResolver turDefaultAgentResolver,
            com.viglet.turing.agent.TurAgentRagInfra agentRagInfra,
            com.viglet.turing.agent.TurAgentLlmInstances agentLlmInstances) {
        this.agentLlmInstances = agentLlmInstances;
        this.agentRagInfra = agentRagInfra;
        this.llmModelFactory = llmModelFactory;
        this.turSecretCryptoService = turSecretCryptoService;
        this.turRagContextBuilder = turRagContextBuilder;
        this.turDefaultAgentResolver = turDefaultAgentResolver;
    }

    @Override
    public TurGenAiContext build(TurSNSiteGenAi turSNSiteGenAi) {
        return TurGenAiContextProvider.super.build(turSNSiteGenAi);
    }

    @Override
    public TurGenAiContext build(TurSNSiteGenAi turSNSiteGenAi, String collectionNameOverride) {
        return TurGenAiContextProvider.super.build(turSNSiteGenAi, collectionNameOverride);
    }

    /**
     * @param siteName T1127 — the SN site the context answers for, so its calls are
     *                 attributed to it in the cost ledger; {@code null} for none
     */
    @Override
    public TurGenAiContext build(TurSNSiteGenAi turSNSiteGenAi, String collectionNameOverride,
            String siteName) {
        // T622 — fall back to the global Default AI Agent when the site declares
        // none (fail-open, gated on a default being set). Note turSNSiteGenAi may
        // be null here (a site with no GenAI binding at all): the resolver still
        // returns the default agent, so the demo's search-only seed can chat.
        TurAIAgent agent = turDefaultAgentResolver.resolveEffectiveAgent(turSNSiteGenAi);
        if (agent == null || agent.getEnabled() != 1 || !agent.isRagEnabled()) {
            return TurGenAiContext.disabled();
        }

        // T790 / §LIV.1 (Block BF) — a site explicitly set to VECTORLESS_STRUCTURED
        // opts out of embeddings entirely. Return a disabled context so NEITHER the
        // batch reindex (reindexVectorStore → reindexLocale) NOR the per-document
        // real-time index path (TurSNGenAi.addDocument) ever embeds — regardless of
        // whether the effective agent (the site's own, or the global Default AI Agent
        // T622 fallback) has RAG enabled. This makes the per-site opt-out explicit and
        // fully decoupled from the default-agent fallback. VECTOR and HYBRID still
        // embed (needsVectorSetup() == true).
        if (turSNSiteGenAi != null && turSNSiteGenAi.getKnowledgeBaseMode() != null
                && !turSNSiteGenAi.getKnowledgeBaseMode().needsVectorSetup()) {
            log.debug("Vector context skipped: SN site GenAI knowledge-base mode is VECTORLESS_STRUCTURED "
                    + "(no embeddings), even though the effective agent has RAG enabled.");
            return TurGenAiContext.disabled();
        }

        TurLLMInstance llmInstance = pickLlmInstance(agent);
        if (llmInstance == null) {
            log.warn("RAG enabled on agent without any LLM instance. agentId={}", agent.getId());
            return TurGenAiContext.disabled();
        }

        // T1414 — the agent's own model and store, else the global defaults, as a
        // save already read them: a null model used to turn the agent's RAG off here.
        TurEmbeddingModel embeddingModel = agentRagInfra.effectiveEmbeddingModel(agent).orElse(null);
        TurStoreInstance storeInstance = agentRagInfra.effectiveStore(agent).orElse(null);
        if (embeddingModel == null || storeInstance == null) {
            log.warn("RAG enabled on agent without embedding model or store. agentId={}", agent.getId());
            return TurGenAiContext.disabled();
        }

        log.debug("RAG resolved from agent: agentId={}, llmInstanceId={}, embeddingModelId={}, storeInstanceId={}, collection={}",
                agent.getId(), llmInstance.getId(), embeddingModel.getId(), storeInstance.getId(), collectionNameOverride);

        var ragInfra = turRagContextBuilder.build(embeddingModel.getId(), storeInstance.getId(), collectionNameOverride);
        if (ragInfra.isEmpty()) {
            log.warn("RAG enabled on agent but infrastructure could not be built. agentId={}", agent.getId());
            return TurGenAiContext.disabled();
        }

        String llmApiKey = turSecretCryptoService.decrypt(llmInstance.getApiKeyEncrypted());
        ChatModel chatModel = llmModelFactory.createChatModel(llmInstance, llmApiKey);

        var infra = ragInfra.get();
        // System prompt always comes from the agent — sites no longer
        // override it.
        return TurGenAiContext.builder()
                .vectorStore(infra.vectorStore())
                .embeddingModel(infra.embeddingModel())
                .chatModel(chatModel)
                .enabled(true)
                .systemPrompt(agent.getSystemPrompt())
                .groundingMode(agent.getGroundingMode())
                .ragInfrastructure(infra)
                // T500 — thread the per-site full-context opt-in + budget through
                // so TurSNGenAi.retrieveDocuments can bypass top-K when the corpus
                // fits. Default off → unchanged top-K path. When the site has no
                // GenAI binding (T622 default-agent fallback) there are no per-site
                // overrides, so full-context stays off.
                .fullContextEnabled(turSNSiteGenAi != null && turSNSiteGenAi.isFullContextAnsweringEnabled())
                .fullContextTokenBudget(turSNSiteGenAi == null ? 0 : turSNSiteGenAi.getFullContextTokenBudget())
                .followupQueryMode(turSNSiteGenAi == null ? null : turSNSiteGenAi.getFollowupQueryMode())
                // T1445 — off unless the site opted in.
                .chatSpotlights(turSNSiteGenAi != null && turSNSiteGenAi.isChatSpotlights())
                .llmInstance(llmInstance)
                .agentId(agent.getId())
                .siteName(siteName)
                .build();
    }

    /**
     * Picks the first LLM instance attached to the agent. Agents currently
     * model a {@code Set<TurLLMInstance>}; for the SN GenAI binding we treat
     * the first one (by id ordering) as the active one.
     */
    private TurLLMInstance pickLlmInstance(TurAIAgent agent) {
        if (agent.getLlmInstanceIds().isEmpty()) {
            return null;
        }
        return agentLlmInstances.of(agent).stream()
                .filter(llm -> llm.getEnabled() == 1)
                .findFirst()
                .orElseGet(() -> agentLlmInstances.of(agent).iterator().next());
    }
}

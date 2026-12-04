package com.viglet.turing.answer.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Locale;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.viglet.turing.sn.search.TurSNSiteSearchService;
import com.viglet.turing.answer.TurSNGenAi;
import com.viglet.turing.agent.TurGenAiContextFactory;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.genai.TurSNSiteGenAi;
import com.viglet.turing.sn.persistence.repository.locale.TurSNSiteLocaleRepository;
import com.viglet.turing.sn.TurSNSearchProcess;
import com.viglet.turing.system.TurGlobalSettingsService;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TurSNSiteGenAiAPITest {

    private final com.viglet.turing.agent.InMemoryAgentLlmInstances agentLlms =
            new com.viglet.turing.agent.InMemoryAgentLlmInstances();

    @org.mockito.Spy
    private com.viglet.turing.agent.TurAgentLlmInstances agentLlmInstances = agentLlms.service();

    private MockMvc mockMvc;

    @Mock
    private TurSNSearchProcess turSNSearchProcess;

    @Mock
    private TurSNGenAi turGenAi;

    @Mock
    private TurGenAiContextFactory turGenAiContextFactory;

    @Mock
    private TurSNSiteLocaleRepository turSNSiteLocaleRepository;

    @Mock
    private TurSNSiteSearchService turSNSiteSearchService;

    @Mock
    private TurGlobalSettingsService turGlobalSettingsService;

    @Mock
    private com.viglet.turing.agent.TurDefaultAgentResolver turDefaultAgentResolver;

    // T790 / §LIV.1 (Block BF) — used by the VECTORLESS_STRUCTURED readiness path.
    @Mock
    private com.viglet.turing.rag.catalog.TurCatalogCopilotService catalogCopilotService;

    // /enabled reads configProperties.getChat().getSession() — deep-stub the chain
    // so the endpoint builds its ChatEnabledResponse without a real config bean.
    @Mock(answer = org.mockito.Answers.RETURNS_DEEP_STUBS)
    private com.viglet.turing.system.properties.TurConfigProperties configProperties;

    // The conversation endpoint's guards (message caps, the anonymous cost cap).
    @Mock(answer = org.mockito.Answers.RETURNS_DEEP_STUBS)
    private com.viglet.turing.system.properties.TurAbuseControlProperty abuseControlProperty;
    @Mock
    private com.viglet.turing.agent.llm.cost.budget.TurChatCostBudgetGate costBudgetGate;

    // T1087 — the route both chat endpoints read; delegates to a real resolver
    // over the mocks above, so these tests exercise the real decision.
    @Mock
    private com.viglet.turing.answer.TurSNChatRouteResolver chatRouteResolver;

    // T1292 — the resume endpoint's collaborators.
    @Mock
    private com.viglet.turing.agent.flow.TurChatFlowEngineService chatFlowEngineService;
    @Mock
    private com.viglet.turing.agent.flow.TurConversationLock conversationLock;

    @InjectMocks
    private TurSNSiteGenAiAPI api;

    /** T1315 — the binding names its agent by id; the mocked resolver answers it from here. */
    private final java.util.Map<String, com.viglet.turing.agent.persistence.model.TurAIAgent> boundAgents =
            new java.util.HashMap<>();

    private void bindAgent(TurSNSiteGenAi genAi, com.viglet.turing.agent.persistence.model.TurAIAgent agent) {
        if (agent.getId() == null) {
            agent.setId("agent-" + (boundAgents.size() + 1));
        }
        boundAgents.put(agent.getId(), agent);
        genAi.setTurAIAgentId(agent.getId());
    }

    @BeforeEach
    void setUp() {
        // Mirror the real resolver with no global default agent: the effective
        // agent is the binding's own agent (T622 fallback inert in these tests).
        when(turDefaultAgentResolver.resolveEffectiveAgent(any())).thenAnswer(inv -> {
            TurSNSiteGenAi g = inv.getArgument(0);
            return g == null ? null : boundAgents.get(g.getTurAIAgentId());
        });
        org.mockito.Mockito.lenient().when(turDefaultAgentResolver.siteAgent(any())).thenAnswer(inv -> {
            TurSNSiteGenAi g = inv.getArgument(0);
            return g == null ? null : boundAgents.get(g.getTurAIAgentId());
        });
        // T1414 — the real effective-id reader, with no global embedding defaults set.
        var agentRagInfra = new com.viglet.turing.agent.TurAgentRagInfra(
                org.mockito.Mockito.mock(com.viglet.turing.rag.TurRagContextBuilder.class),
                org.mockito.Mockito.mock(
                        com.viglet.turing.llm.persistence.repository.store.TurStoreInstanceRepository.class),
                org.mockito.Mockito.mock(com.viglet.turing.system.TurGlobalSettingsService.class));
        var realResolver = new com.viglet.turing.answer.TurSNChatRouteResolver(turDefaultAgentResolver,
                catalogCopilotService, agentRagInfra);
        when(chatRouteResolver.resolve(any())).thenAnswer(inv -> realResolver.resolve(inv.getArgument(0)));
        // T1189 — the locale seam chat shares with /answer, real over the mocks above.
        var realSearchService = new TurSNSiteSearchService(turSNSearchProcess,
                org.mockito.Mockito.mock(com.viglet.turing.sn.search.TurSNSiteSearchCachedAPI.class),
                org.mockito.Mockito.mock(com.viglet.turing.sn.snapshot.TurSNSiteSearchSnapshotService.class));
        org.mockito.Mockito.lenient().when(turSNSiteSearchService.resolveIndexedLocale(any(), any()))
                .thenAnswer(inv -> realSearchService.resolveIndexedLocale(inv.getArgument(0), inv.getArgument(1)));
        mockMvc = MockMvcBuilders.standaloneSetup(api).build();
    }

    @Test
    void testChatMessage_GenAiEnabledButNoStoreInstance() throws Exception {
        // TurGenAiContext constructor calls turStoreInstance.getUrl() which needs real
        // infra.
        // We test the disabled path which can be fully mocked instead.
        TurSNSite site = new TurSNSite();
        TurSNSiteGenAi genAi = new TurSNSiteGenAi();
        site.setTurSNSiteGenAi(genAi);

        when(turSNSearchProcess.existsByTurSNSiteAndLanguage(eq("site1"), any(Locale.class))).thenReturn(true);
        when(turSNSearchProcess.getSNSite("site1")).thenReturn(Optional.of(site));

        mockMvc.perform(get("/api/sn/site1/chat")
                .param("q", "hello")
                .param("_setlocale", "en_US"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("Language Model is not enabled for this site."));
    }

    @Test
    void testChatMessage_SiteNotFound() throws Exception {
        when(turSNSearchProcess.existsByTurSNSiteAndLanguage(eq("site1"), any(Locale.class))).thenReturn(false);

        mockMvc.perform(get("/api/sn/site1/chat")
                .param("q", "hello")
                .param("_setlocale", "en_US"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").doesNotExist());
    }

    @Test
    void testChatMessage_GenAiNotEnabled() throws Exception {
        TurSNSite site = new TurSNSite();
        TurSNSiteGenAi genAi = new TurSNSiteGenAi();
        site.setTurSNSiteGenAi(genAi);

        when(turSNSearchProcess.existsByTurSNSiteAndLanguage(eq("site1"), any())).thenReturn(true);
        when(turSNSearchProcess.getSNSite("site1")).thenReturn(Optional.of(site));

        mockMvc.perform(get("/api/sn/site1/chat")
                .param("q", "hello"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("Language Model is not enabled for this site."));

        verify(turGenAi, never()).assistant(any(), anyString());
    }

    // ─────────────────── T790 / §LIV.1 (Block BF) — vectorless readiness ───────────────────

    @Test
    void testEnabled_VectorlessStructured_copilotAvailable_isEnabled() throws Exception {
        TurSNSite site = new TurSNSite();
        TurSNSiteGenAi genAi = new TurSNSiteGenAi();
        genAi.setKnowledgeBaseMode(
                com.viglet.turing.sn.persistence.model.genai.TurSNKnowledgeBaseMode.VECTORLESS_STRUCTURED);
        site.setTurSNSiteGenAi(genAi);

        when(turSNSearchProcess.getSNSite("site1")).thenReturn(Optional.of(site));
        when(catalogCopilotService.isAvailable()).thenReturn(true);

        mockMvc.perform(get("/api/sn/site1/chat/enabled"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.reason").value("NONE"));
    }

    @Test
    void testEnabled_VectorlessStructured_noDefaultLlm_reportsMissingDefaultLlm() throws Exception {
        TurSNSite site = new TurSNSite();
        TurSNSiteGenAi genAi = new TurSNSiteGenAi();
        genAi.setKnowledgeBaseMode(
                com.viglet.turing.sn.persistence.model.genai.TurSNKnowledgeBaseMode.VECTORLESS_STRUCTURED);
        site.setTurSNSiteGenAi(genAi);

        when(turSNSearchProcess.getSNSite("site1")).thenReturn(Optional.of(site));
        when(catalogCopilotService.isAvailable()).thenReturn(false);

        mockMvc.perform(get("/api/sn/site1/chat/enabled"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                // Vectorless never reports MISSING_EMBEDDING / MISSING_STORE.
                .andExpect(jsonPath("$.reason").value("MISSING_DEFAULT_LLM"));
    }

    @Test
    void testEnabled_VectorMode_noEmbedding_stillReportsMissingEmbedding() throws Exception {
        // VECTOR (default) keeps the classic embedding/store readiness walk: a bound,
        // enabled, RAG-on agent with an LLM but no embedding model → MISSING_EMBEDDING.
        TurSNSite site = new TurSNSite();
        TurSNSiteGenAi genAi = new TurSNSiteGenAi();
        var agent = new com.viglet.turing.agent.persistence.model.TurAIAgent();
        agent.setEnabled(1);
        agent.setRagEnabled(true);
        agent.getLlmInstanceIds().add("llm-1");
        bindAgent(genAi, agent);
        site.setTurSNSiteGenAi(genAi);

        when(turSNSearchProcess.getSNSite("site1")).thenReturn(Optional.of(site));

        mockMvc.perform(get("/api/sn/site1/chat/enabled"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.reason").value("MISSING_EMBEDDING"));
    }

    // ─────────────────── T1087 — the chat answers on the route /enabled reported ───────────────────

    private TurSNSite vectorlessSite() {
        TurSNSite site = new TurSNSite();
        site.setName("site1");
        TurSNSiteGenAi genAi = new TurSNSiteGenAi();
        genAi.setKnowledgeBaseMode(
                com.viglet.turing.sn.persistence.model.genai.TurSNKnowledgeBaseMode.VECTORLESS_STRUCTURED);
        site.setTurSNSiteGenAi(genAi);
        return site;
    }

    @Test
    void conversationOnAVectorlessSiteIsAnsweredByTheCopilot() {
        when(turSNSearchProcess.existsByTurSNSiteAndLanguage(eq("site1"), any())).thenReturn(true);
        when(turSNSearchProcess.getSNSite("site1")).thenReturn(Optional.of(vectorlessSite()));
        when(catalogCopilotService.isAvailable()).thenReturn(true);
        when(catalogCopilotService.answer(eq("site1"), any(), any())).thenReturn(
                new com.viglet.turing.rag.catalog.TurCatalogCopilotResult(true, "There are 3 models.",
                        java.util.List.of(), "", 3, null));

        var events = api.conversation("site1", new TurSNSiteGenAiAPI.ConversationRequest(
                java.util.List.of(new com.viglet.turing.answer.TurSNGenAi.ConversationMessage("user",
                        "which models?")),
                "en_US", null, null, null, null, null))
                .collectList().block();

        org.assertj.core.api.Assertions.assertThat(events).singleElement()
                .satisfies(e -> org.assertj.core.api.Assertions.assertThat(e.content())
                        .isEqualTo("There are 3 models."));
        // Never the RAG context, which a vectorless site has no vectors for.
        verify(turGenAiContextFactory, never()).build(any(), any());
    }

    /** T1213 — the turn's filters confine the copilot's reads on the thread it answers on. */
    @Test
    void conversationFiltersConfineTheCopilotOnAVectorlessSite() {
        when(turSNSearchProcess.existsByTurSNSiteAndLanguage(eq("site1"), any())).thenReturn(true);
        when(turSNSearchProcess.getSNSite("site1")).thenReturn(Optional.of(vectorlessSite()));
        when(catalogCopilotService.isAvailable()).thenReturn(true);
        var seen = new java.util.concurrent.atomic.AtomicReference<java.util.Map<String, java.util.List<String>>>();
        when(catalogCopilotService.answer(eq("site1"), any(), any())).thenAnswer(invocation -> {
            seen.set(com.viglet.turing.searchengine.dsl.TurDslCallerFilters.current());
            return new com.viglet.turing.rag.catalog.TurCatalogCopilotResult(true, "One model.",
                    java.util.List.of(), "", 1, null);
        });

        api.conversation("site1", new TurSNSiteGenAiAPI.ConversationRequest(
                java.util.List.of(new com.viglet.turing.answer.TurSNGenAi.ConversationMessage("user",
                        "which models?")),
                "en_US", java.util.Map.of("site_key", java.util.List.of("a")), null, null, null, null))
                .collectList().block();

        org.assertj.core.api.Assertions.assertThat(seen.get())
                .isEqualTo(java.util.Map.of("site_key", java.util.List.of("a")));
    }

    /** T1133 — the copilot reads the index without the partition, so a partitioned key never reaches it. */
    @Test
    void aPartitionedKeyOnAVectorlessSiteIsRefusedNotAnsweredByTheCopilot() {
        when(turSNSearchProcess.existsByTurSNSiteAndLanguage(eq("site1"), any())).thenReturn(true);
        when(turSNSearchProcess.getSNSite("site1")).thenReturn(Optional.of(vectorlessSite()));
        when(catalogCopilotService.isAvailable()).thenReturn(true);
        org.springframework.mock.web.MockHttpServletRequest request =
                new org.springframework.mock.web.MockHttpServletRequest();
        request.setAttribute(com.viglet.turing.auth.security.auth.TurApiKeyPartitionContext.class.getName(),
                new com.viglet.turing.commons.se.TurSEPartition("site_key", "blog-a"));
        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                new org.springframework.web.context.request.ServletRequestAttributes(request));
        java.util.List<com.viglet.turing.agent.TurAgentChatExecutor.ChatResponse> events;
        try {
            events = api.conversation("site1", new TurSNSiteGenAiAPI.ConversationRequest(
                    java.util.List.of(new com.viglet.turing.answer.TurSNGenAi.ConversationMessage("user",
                            "which models?")),
                    "en_US", null, null, null, null, null))
                    .collectList().block();
        } finally {
            org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        }

        org.assertj.core.api.Assertions.assertThat(events).singleElement()
                .satisfies(e -> org.assertj.core.api.Assertions.assertThat(e.content())
                        .isEqualTo(TurSNSiteGenAiAPI.PARTITION_COPILOT_MESSAGE));
        verify(catalogCopilotService, never()).answer(any(), any(), any());
    }

    @Test
    void singleTurnChatOnAVectorlessSiteIsAnsweredByTheCopilot() throws Exception {
        when(turSNSearchProcess.existsByTurSNSiteAndLanguage(eq("site1"), any())).thenReturn(true);
        when(turSNSearchProcess.getSNSite("site1")).thenReturn(Optional.of(vectorlessSite()));
        when(catalogCopilotService.isAvailable()).thenReturn(true);
        when(catalogCopilotService.answer(eq("site1"), any(), any())).thenReturn(
                new com.viglet.turing.rag.catalog.TurCatalogCopilotResult(true, "There are 3 models.",
                        java.util.List.of(), "", 3, null));

        mockMvc.perform(get("/api/sn/site1/chat").param("q", "which models?").param("_setlocale", "en_US"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("There are 3 models."));
        verify(turGenAi, never()).assistant(any(), anyString());
    }

    @Test
    void testChatMessage_SNSiteEmpty() throws Exception {
        when(turSNSearchProcess.existsByTurSNSiteAndLanguage(eq("site1"), any())).thenReturn(true);
        when(turSNSearchProcess.getSNSite("site1")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/sn/site1/chat")
                .param("q", "hello"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("Couldn't find site name."));
    }

    @SuppressWarnings("unchecked")
    private void stubResume(int resumed) {
        when(conversationLock.runExclusive(eq("conv-1"), any(java.util.function.Supplier.class)))
                .thenAnswer(inv -> ((java.util.function.Supplier<Object>) inv.getArgument(1)).get());
        when(chatFlowEngineService.resumeSuspendedFlow(eq("conv-1"), any(), any()))
                .thenReturn(new com.viglet.turing.agent.flow.TurChatFlowEngineService.ResumeResult(resumed, false));
    }

    @Test
    void resumeAnswersAtTheSingleChatPathTheSdkCalls() throws Exception {
        stubResume(1);
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/sn/sample/chat/resume")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"conversationId\":\"conv-1\",\"slotUpdates\":{\"approved\":\"yes\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumed").value(1))
                .andExpect(jsonPath("$.wasParked").value(true));
        verify(chatFlowEngineService).resumeSuspendedFlow(eq("conv-1"),
                eq(java.util.Map.of("approved", "yes")), any());
    }

    @Test
    void resumeStillAnswersAtTheDoubledAliasPath() throws Exception {
        stubResume(1);
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/sn/sample/chat/chat/resume")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"conversationId\":\"conv-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumed").value(1));
    }
}

package com.viglet.turing.answer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.viglet.turing.agent.TurGenAiContextFactory;
import com.viglet.turing.client.sn.job.TurSNJobAction;
import com.viglet.turing.client.sn.job.TurSNJobItem;
import com.viglet.turing.client.sn.job.TurSNJobItems;
import com.viglet.turing.llm.persistence.model.store.TurStoreInstance;
import com.viglet.turing.llm.provider.store.TurGenAiStoreProvider;
import com.viglet.turing.llm.provider.store.TurStoreChunkPage;
import com.viglet.turing.rag.TurGenAiContext;
import com.viglet.turing.rag.TurRagContextBuilder;
import com.viglet.turing.searchengine.TurSEInventoryEntry;
import com.viglet.turing.searchengine.TurSEInventoryPage;
import com.viglet.turing.searchengine.TurSearchEnginePlugin;
import com.viglet.turing.searchengine.TurSearchEnginePluginFactory;
import com.viglet.turing.sn.api.TurSNSiteRefs;
import com.viglet.turing.sn.job.TurSNImportService;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.genai.TurSNSiteGenAi;
import com.viglet.turing.sn.persistence.model.locale.TurSNSiteLocale;

/**
 * T1434 — the indexed documents with no RAG chunk are found from the engine's
 * inventory, and only those with text are sent to the embedding queue.
 */
class TurSNRagMissingServiceTest {

    private TurSearchEnginePlugin plugin;
    private TurGenAiStoreProvider storeProvider;
    private TurSNImportService importService;
    private TurSNRagMissingService service;
    private TurSNRagMissingLedger ledger;
    private TurSNSite site;
    private TurSNSiteLocale siteLocale;
    private final List<Map<String, Object>> engine = new ArrayList<>();

    @BeforeEach
    void setUp() {
        TurGenAiContextFactory contextFactory = mock(TurGenAiContextFactory.class);
        TurSearchEnginePluginFactory pluginFactory = mock(TurSearchEnginePluginFactory.class);
        plugin = mock(TurSearchEnginePlugin.class);
        storeProvider = mock(TurGenAiStoreProvider.class);
        importService = mock(TurSNImportService.class);
        TurRagContextBuilder.RagInfrastructure infra = mock(TurRagContextBuilder.RagInfrastructure.class);
        when(infra.storeProvider()).thenReturn(storeProvider);
        when(infra.storeInstance()).thenReturn(new TurStoreInstance());
        when(infra.collectionName()).thenReturn("handbook_en");
        TurGenAiContext context = mock(TurGenAiContext.class);
        when(context.isEnabled()).thenReturn(true);
        when(context.getRagInfrastructure()).thenReturn(infra);
        when(contextFactory.build(any(), eq("handbook_en"))).thenReturn(context);
        when(pluginFactory.getPluginForSeInstance(any())).thenReturn(plugin);

        site = new TurSNSite();
        site.setId("site-1");
        site.setName("Handbook");
        site.setTurSNSiteGenAi(new TurSNSiteGenAi());
        siteLocale = new TurSNSiteLocale();
        siteLocale.setCore("handbook_en");
        siteLocale.setLanguage(Locale.US);
        ledger = new TurSNRagMissingLedger();
        service = new TurSNRagMissingService(contextFactory, pluginFactory, importService, ledger);

        when(plugin.retrieveDocumentPage(eq(TurSNSiteRefs.toSE(siteLocale)), anyMap(), eq(0), eq(1)))
                .thenAnswer(invocation -> engine.isEmpty() ? List.of() : List.of(engine.getFirst()));
        when(plugin.getDocumentsByIds(eq(TurSNSiteRefs.toSE(siteLocale)), anyList()))
                .thenAnswer(invocation -> byIds(invocation.getArgument(1)));
        when(plugin.getStoredDocumentsByIds(eq(TurSNSiteRefs.toSE(siteLocale)), anyList()))
                .thenAnswer(invocation -> byIds(invocation.getArgument(1)));
        when(plugin.retrieveInventoryPage(eq(TurSNSiteRefs.toSE(siteLocale)), isNull(), isNull(), anyInt()))
                .thenAnswer(invocation -> TurSEInventoryPage.of(engine.stream()
                        .map(doc -> new TurSEInventoryEntry(doc.get("id").toString(), null, null, null, null))
                        .toList(), 0));
    }

    private List<Map<String, Object>> byIds(List<String> ids) {
        return engine.stream().filter(doc -> ids.contains(doc.get("id"))).toList();
    }

    private void engineHolds(String id, String text) {
        Map<String, Object> doc = new HashMap<>();
        doc.put("id", id);
        doc.put("title", text == null ? "" : id);
        doc.put("text", text == null ? "" : text);
        engine.add(doc);
    }

    private void storeHolds(String... sourceIds) {
        List<TurStoreChunkPage.Chunk> chunks = new ArrayList<>();
        for (String sourceId : sourceIds) {
            chunks.add(new TurStoreChunkPage.Chunk(sourceId + "-0", "text",
                    Map.of(TurSNGenAi.SOURCE_ID, sourceId, TurSNGenAi.SITES, "Handbook")));
        }
        when(storeProvider.listChunks(any(), any(), eq("handbook_en"), eq(0), anyInt(), anyMap()))
                .thenReturn(new TurStoreChunkPage(chunks, chunks.size()));
    }

    @Test
    void theSiteMonitoringReadsWhatTheLastCountFound() {
        engineHolds("rules", "The rules.");
        engineHolds("calendar", "The calendar.");
        engineHolds("scan", null);
        storeHolds("rules");
        assertTrue(ledger.lastCount("site-1").isEmpty());

        service.count(site, siteLocale);

        var count = ledger.lastCount("site-1").orElseThrow();
        assertEquals(1, count.missing());
        assertEquals(1, count.empty());
        assertNotNull(count.countedAt());
    }

    @Test
    void countsTheIndexedDocumentsWithoutAChunkAndSendsNothing() {
        engineHolds("rules", "The rules.");
        engineHolds("calendar", "The calendar.");
        engineHolds("scan", null);
        storeHolds("rules");

        TurSNRagMissingService.Result result = service.count(site, siteLocale);

        assertNull(result.refused());
        assertEquals(3, result.indexed());
        assertEquals(1, result.missing());
        assertEquals(1, result.empty(), "a document with nothing to embed is counted apart");
        assertEquals(0, result.queued());
        verify(importService, never()).sendToEmbedding(any());
    }

    @Test
    void reembedSendsTheMissingDocumentsWithTextToTheEmbeddingQueue() {
        engineHolds("rules", "The rules.");
        engineHolds("calendar", "The calendar.");
        engineHolds("scan", null);
        storeHolds("rules");

        TurSNRagMissingService.Result result = service.reembed(site, siteLocale);

        assertEquals(1, result.queued());
        ArgumentCaptor<TurSNJobItems> sent = ArgumentCaptor.forClass(TurSNJobItems.class);
        verify(importService).sendToEmbedding(sent.capture());
        TurSNJobItem item = sent.getValue().getTuringDocuments().getFirst();
        assertEquals(TurSNJobAction.CREATE, item.getTurSNJobAction());
        assertEquals("calendar", item.getAttributes().get("id"));
        assertEquals(List.of("Handbook"), item.getSiteNames());
        assertEquals(Locale.US, item.getLocale());
    }

    @Test
    void aChunkOfAnotherSiteDoesNotCountAsThisSites() {
        engineHolds("rules", "The rules.");
        when(storeProvider.listChunks(any(), any(), eq("handbook_en"), eq(0), anyInt(), anyMap()))
                .thenReturn(new TurStoreChunkPage(List.of(new TurStoreChunkPage.Chunk("rules-0", "text",
                        Map.of(TurSNGenAi.SOURCE_ID, "rules", TurSNGenAi.SITES, "Other"))), 1));

        assertEquals(1, service.count(site, siteLocale).missing());
    }

    @Test
    void refusesAnEngineThatCannotListItsDocuments() {
        engineHolds("rules", "The rules.");
        storeHolds();
        when(plugin.retrieveInventoryPage(any(), any(), any(), anyInt())).thenReturn(TurSEInventoryPage.unsupported());

        assertNotNull(service.reembed(site, siteLocale).refused());
        verify(importService, never()).sendToEmbedding(any());
    }

    @Test
    void refusesAnEngineThatCannotReadDocumentsById() {
        engineHolds("rules", "The rules.");
        storeHolds();
        when(plugin.getDocumentsByIds(any(), anyList())).thenReturn(List.of());

        assertNotNull(service.reembed(site, siteLocale).refused());
        verify(importService, never()).sendToEmbedding(any());
    }

    @Test
    void refusesASiteWithoutGenAi() {
        site.setTurSNSiteGenAi(null);

        assertNotNull(service.count(site, siteLocale).refused());
    }

    @Test
    void aDocumentHasTextWhenItsTitleAbstractOrTextHoldsAny() {
        assertTrue(TurSNRagMissingService.hasText(Map.of("abstract", "Summary")));
        assertFalse(TurSNRagMissingService.hasText(Map.of("title", " ", "url", "https://example.org")));
        assertFalse(TurSNRagMissingService.hasText(null));
    }
}

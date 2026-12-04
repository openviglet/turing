/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.answer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.viglet.turing.answer.TurSNSiteVectorProbe.Presence;
import com.viglet.turing.llm.provider.store.TurGenAiStoreProvider;
import com.viglet.turing.llm.provider.store.TurGenAiStoreProviderFactory;
import com.viglet.turing.llm.provider.store.TurStoreChunkPage;
import com.viglet.turing.agent.persistence.model.TurAIAgent;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.locale.TurSNSiteLocale;
import com.viglet.turing.llm.persistence.model.store.TurStoreInstance;
import com.viglet.turing.sn.api.TurSNSiteLocales;
import com.viglet.turing.system.security.TurSecretCryptoService;

/**
 * T1151 — the probe says whether a site's locale collections hold any vector,
 * without calling a model, and never claims absence it could not check.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.6
 */
class TurSNSiteVectorProbeTest {

    private final TurSNSiteLocales localeRepository = mock(TurSNSiteLocales.class);
    private final TurGenAiStoreProviderFactory providerFactory = mock(TurGenAiStoreProviderFactory.class);
    private final TurGenAiStoreProvider provider = mock(TurGenAiStoreProvider.class);
    private final com.viglet.turing.llm.persistence.repository.store.TurStoreInstanceRepository storeRepository =
            mock(com.viglet.turing.llm.persistence.repository.store.TurStoreInstanceRepository.class);
    private final com.viglet.turing.system.TurGlobalSettingsService settings =
            mock(com.viglet.turing.system.TurGlobalSettingsService.class);
    private final TurSNSiteVectorProbe probe = new TurSNSiteVectorProbe(localeRepository, providerFactory,
            mock(TurSecretCryptoService.class), new com.viglet.turing.agent.TurAgentRagInfra(
                    mock(com.viglet.turing.rag.TurRagContextBuilder.class), storeRepository, settings));
    private final TurSNSite site = new TurSNSite();
    private final TurAIAgent agent = new TurAIAgent();
    private final TurStoreInstance store = new TurStoreInstance();

    @BeforeEach
    void setUp() {
        site.setId("site-1");
        site.setName("Sample");
        store.setId("store-1");
        agent.setStoreInstanceId(store.getId());
        org.mockito.Mockito.lenient().when(storeRepository.findById("store-1"))
                .thenReturn(java.util.Optional.of(store));
        when(localeRepository.findByTurSNSite(site)).thenReturn(List.of(locale("sample_en"), locale("sample_pt")));
        when(providerFactory.getProvider(store)).thenReturn(provider);
    }

    private static TurSNSiteLocale locale(String core) {
        TurSNSiteLocale locale = new TurSNSiteLocale();
        locale.setCore(core);
        return locale;
    }

    private static TurStoreChunkPage page(long total) {
        return new TurStoreChunkPage(List.of(), total);
    }

    @Test
    void aPartitionIsPresentOnlyWhereAChunkCarriesIt() {
        var partition = new com.viglet.turing.commons.se.TurSEPartition("site_key", "blog-a");
        Map<String, List<String>> filter = Map.of("site_key", List.of("blog-a"));
        when(provider.listChunks(eq(store), any(), eq("sample_en"), eq(0), eq(1), eq(filter))).thenReturn(page(3));
        when(provider.listChunks(eq(store), any(), eq("sample_pt"), eq(0), eq(1), eq(filter))).thenReturn(page(0));

        assertThat(probe.probePartition(agent, "sample_en", partition)).isEqualTo(Presence.PRESENT);
        assertThat(probe.probePartition(agent, "sample_pt", partition)).isEqualTo(Presence.ABSENT);
        assertThat(probe.probePartition(null, "sample_en", partition)).isEqualTo(Presence.UNKNOWN);
    }

    @Test
    void emptyCollectionsReadAbsent() {
        when(provider.listChunks(eq(store), any(), any(), eq(0), eq(1), anyMap())).thenReturn(page(0));

        assertThat(probe.probe(site, agent)).isEqualTo(Presence.ABSENT);
    }

    @Test
    void anyLocaleWithAChunkReadsPresent() {
        when(provider.listChunks(eq(store), any(), eq("sample_en"), anyInt(), anyInt(), anyMap()))
                .thenReturn(page(0));
        when(provider.listChunks(eq(store), any(), eq("sample_pt"), anyInt(), anyInt(), anyMap()))
                .thenReturn(page(12));

        assertThat(probe.probe(site, agent)).isEqualTo(Presence.PRESENT);
    }

    @Test
    void aStoreThatCannotListIsUnknownNotAbsent() {
        when(provider.listChunks(any(), any(), any(), anyInt(), anyInt(), anyMap()))
                .thenThrow(new UnsupportedOperationException("no listing"));

        assertThat(probe.probe(site, agent)).isEqualTo(Presence.UNKNOWN);
    }

    @Test
    void anAgentWithoutAStoreIsUnknown() {
        assertThat(probe.probe(site, new TurAIAgent())).isEqualTo(Presence.UNKNOWN);
        assertThat(probe.probe(site, null)).isEqualTo(Presence.UNKNOWN);
    }

    @Test
    void anAgentWithoutAStoreOfItsOwnIsProbedOnTheDefaultStore() {
        // T1414 — the global default store stands in, as it does for the chat.
        when(settings.getDefaultEmbeddingStoreId()).thenReturn("store-1");
        when(provider.listChunks(eq(store), any(), any(), anyInt(), anyInt(), anyMap())).thenReturn(page(2));

        assertThat(probe.probe(site, new TurAIAgent())).isEqualTo(Presence.PRESENT);
    }

    @Test
    void aFoundAnswerIsKeptForItsTtl() {
        when(provider.listChunks(any(), any(), any(), anyInt(), anyInt(), anyMap())).thenReturn(page(3));
        Instant start = Instant.parse("2026-10-27T10:00:00Z");
        probe.setClockForTest(Clock.fixed(start, ZoneOffset.UTC));
        probe.probe(site, agent);
        probe.probe(site, agent);
        // The first locale answers, and the second call is served from the cache.
        verify(provider, times(1)).listChunks(any(), any(), any(), anyInt(), anyInt(), anyMap());

        probe.setClockForTest(Clock.fixed(start.plus(TurSNSiteVectorProbe.TTL), ZoneOffset.UTC));
        probe.probe(site, agent);
        verify(provider, times(2)).listChunks(any(), any(), any(), anyInt(), anyInt(), any(Map.class));
    }

    @Test
    void anEmptyAnswerIsNotKeptSoAReindexShowsAtOnce() {
        when(provider.listChunks(any(), any(), any(), anyInt(), anyInt(), anyMap()))
                .thenReturn(page(0), page(0), page(5));

        assertThat(probe.probe(site, agent)).isEqualTo(Presence.ABSENT);
        assertThat(probe.probe(site, agent)).isEqualTo(Presence.PRESENT);
    }
}

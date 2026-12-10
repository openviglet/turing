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

package com.viglet.turing.sn.manifest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.viglet.turing.agent.persistence.model.TurAIAgent;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.genai.TurSNKnowledgeBaseMode;
import com.viglet.turing.sn.persistence.model.genai.TurSNSiteGenAi;
import com.viglet.turing.sn.api.TurSNSiteAgents;
import com.viglet.turing.sn.persistence.repository.genai.TurSNSiteGenAiRepository;

/**
 * T1116 — the manifest's {@code genAi} block turns a site's GenAI on, and a
 * re-post of the same block changes nothing.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.6
 */
@ExtendWith(MockitoExtension.class)
class TurSNManifestGenAiConvergerTest {

    @Mock
    private TurSNSiteAgents siteAgents;
    @Mock
    private TurSNSiteGenAiRepository turSNSiteGenAiRepository;
    @InjectMocks
    private TurSNManifestGenAiConverger converger;

    private TurSNSite site;

    @BeforeEach
    void setUp() {
        site = new TurSNSite();
        site.setName("Sample");
    }

    private static TurAIAgent agent(String id) {
        TurAIAgent agent = new TurAIAgent();
        agent.setId(id);
        return agent;
    }

    @Test
    void anAbsentBlockLeavesTheSiteAlone() {
        assertThat(converger.plan(site, null)).isFalse();
        assertThat(converger.converge(site, null)).isFalse();
        verify(turSNSiteGenAiRepository, never()).save(any());
    }

    @Test
    void theDefaultAgentCreatesABindingWithNoAgentOfItsOwn() {
        when(turSNSiteGenAiRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        TurSNManifestGenAi genAi = new TurSNManifestGenAi("default", null);

        assertThat(converger.plan(site, genAi)).isTrue();
        assertThat(converger.converge(site, genAi)).isTrue();

        assertThat(site.getTurSNSiteGenAi()).isNotNull();
        assertThat(site.getTurSNSiteGenAi().getTurAIAgentId()).isNull();
        assertThat(site.getTurSNSiteGenAi().getKnowledgeBaseMode()).isEqualTo(TurSNKnowledgeBaseMode.VECTOR);
    }

    @Test
    void aNamedAgentAndModeAreBound() {
        when(siteAgents.agentExists("a1")).thenReturn(true);
        when(turSNSiteGenAiRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        converger.converge(site, new TurSNManifestGenAi("a1", TurSNKnowledgeBaseMode.HYBRID));

        assertThat(site.getTurSNSiteGenAi().getTurAIAgentId()).isEqualTo("a1");
        assertThat(site.getTurSNSiteGenAi().getKnowledgeBaseMode()).isEqualTo(TurSNKnowledgeBaseMode.HYBRID);
    }

    /** T1228 — entity extraction is set when declared, and left as it is when not. */
    @Test
    void entityExtractionIsSetOnlyWhenDeclared() {
        TurSNSiteGenAi live = new TurSNSiteGenAi();
        live.setTurAIAgentId("a1");
        site.setTurSNSiteGenAi(live);
        when(turSNSiteGenAiRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThat(converger.plan(site, new TurSNManifestGenAi(null, null, true))).isTrue();
        assertThat(converger.converge(site, new TurSNManifestGenAi(null, null, true))).isTrue();
        assertThat(live.isEntityExtraction()).isTrue();

        assertThat(converger.converge(site, new TurSNManifestGenAi(null, null))).isFalse();
        assertThat(converger.converge(site, new TurSNManifestGenAi(null, null, true))).isFalse();
        assertThat(live.isEntityExtraction()).isTrue();
    }

    /** T1453 — duplicate clustering is written only when declared, and a match is a no-op. */
    @Test
    void duplicateClusteringIsSetOnlyWhenDeclared() {
        TurSNSiteGenAi live = new TurSNSiteGenAi();
        live.setTurAIAgentId("a1");
        site.setTurSNSiteGenAi(live);
        when(turSNSiteGenAiRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThat(converger.plan(site, new TurSNManifestGenAi(null, null, null, true))).isTrue();
        assertThat(converger.converge(site, new TurSNManifestGenAi(null, null, null, true))).isTrue();
        assertThat(live.isSnDuplicateClustering()).isTrue();

        assertThat(converger.converge(site, new TurSNManifestGenAi(null, null, true))).isTrue();
        assertThat(live.isSnDuplicateClustering()).as("left out, so kept").isTrue();
        assertThat(converger.converge(site, new TurSNManifestGenAi(null, null, null, true))).isFalse();

        assertThat(converger.converge(site, new TurSNManifestGenAi(null, null, null, false))).isTrue();
        assertThat(live.isSnDuplicateClustering()).isFalse();
    }

    @Test
    void theHybridCandidateWindowIsSetOnlyWhenDeclared() {
        TurSNSiteGenAi live = new TurSNSiteGenAi();
        live.setTurAIAgentId("a1");
        site.setTurSNSiteGenAi(live);
        when(turSNSiteGenAiRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThat(converger.plan(site, new TurSNManifestGenAi(null, null, null, null, 100))).isTrue();
        assertThat(converger.converge(site, new TurSNManifestGenAi(null, null, null, null, 100))).isTrue();
        assertThat(live.getSnHybridCandidateWindow()).isEqualTo(100);

        assertThat(converger.converge(site, new TurSNManifestGenAi(null, null, null, true))).isTrue();
        assertThat(live.getSnHybridCandidateWindow()).as("left out, so kept").isEqualTo(100);
        assertThat(converger.converge(site, new TurSNManifestGenAi(null, null, null, null, 100))).isFalse();

        assertThat(converger.converge(site, new TurSNManifestGenAi(null, null, null, null, 0))).isTrue();
        assertThat(live.getSnHybridCandidateWindow()).isZero();
    }

    @Test
    void aHybridCandidateWindowOutsideItsRangeIsRefused() {
        org.assertj.core.api.Assertions.assertThatIllegalArgumentException()
                .isThrownBy(() -> new TurSNManifestGenAi(null, null, null, null, -1));
        int tooWide = TurSNManifestGenAi.MAX_HYBRID_CANDIDATE_WINDOW + 1;
        org.assertj.core.api.Assertions.assertThatIllegalArgumentException()
                .isThrownBy(() -> new TurSNManifestGenAi(null, null, null, null, tooWide));
    }

    @Test
    void aNewBindingStartsWithDuplicateClusteringOff() {
        when(turSNSiteGenAiRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThat(converger.converge(site, new TurSNManifestGenAi(null, null))).isTrue();

        assertThat(site.getTurSNSiteGenAi().isSnDuplicateClustering()).isFalse();
    }

    @Test
    void aMatchingBindingIsANoOp() {
        TurSNSiteGenAi live = new TurSNSiteGenAi();
        live.setTurAIAgentId("a1");
        live.setKnowledgeBaseMode(TurSNKnowledgeBaseMode.HYBRID);
        site.setTurSNSiteGenAi(live);
        TurSNManifestGenAi genAi = new TurSNManifestGenAi("a1", null);

        assertThat(converger.plan(site, genAi)).isFalse();
        assertThat(converger.converge(site, genAi)).isFalse();
        verify(turSNSiteGenAiRepository, never()).save(any());
    }

    @Test
    void switchingToTheDefaultAgentDropsTheSitesOwnAgentAndKeepsTheRest() {
        TurSNSiteGenAi live = new TurSNSiteGenAi();
        live.setTurAIAgentId("a1");
        live.setSitePrompt("kept");
        site.setTurSNSiteGenAi(live);
        when(turSNSiteGenAiRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThat(converger.converge(site, new TurSNManifestGenAi("default", null))).isTrue();

        assertThat(site.getTurSNSiteGenAi()).isSameAs(live);
        assertThat(live.getTurAIAgentId()).isNull();
        assertThat(live.getSitePrompt()).isEqualTo("kept");
    }

    @Test
    void anOmittedAgentKeepsTheLiveBindingsAgent() {
        TurSNSiteGenAi live = new TurSNSiteGenAi();
        live.setTurAIAgentId("a1");
        site.setTurSNSiteGenAi(live);
        TurSNManifestGenAi genAi = new TurSNManifestGenAi(null, null);

        assertThat(converger.plan(site, genAi)).isFalse();
        assertThat(converger.converge(site, genAi)).isFalse();
        assertThat(live.getTurAIAgentId()).isEqualTo("a1");
        verify(turSNSiteGenAiRepository, never()).save(any());
    }

    @Test
    void anOmittedAgentStillChangesADifferingModeAndKeepsTheAgent() {
        TurSNSiteGenAi live = new TurSNSiteGenAi();
        live.setTurAIAgentId("a1");
        live.setKnowledgeBaseMode(TurSNKnowledgeBaseMode.VECTOR);
        site.setTurSNSiteGenAi(live);
        when(turSNSiteGenAiRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        TurSNManifestGenAi genAi = new TurSNManifestGenAi(" ", TurSNKnowledgeBaseMode.HYBRID);

        assertThat(converger.plan(site, genAi)).isTrue();
        assertThat(converger.converge(site, genAi)).isTrue();
        assertThat(live.getTurAIAgentId()).isEqualTo("a1");
        assertThat(live.getKnowledgeBaseMode()).isEqualTo(TurSNKnowledgeBaseMode.HYBRID);
    }

    @Test
    void anOmittedAgentCreatesABindingOnTheDefaultAgentWhenTheSiteHasNone() {
        when(turSNSiteGenAiRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        TurSNManifestGenAi genAi = new TurSNManifestGenAi(null, null);

        assertThat(converger.plan(site, genAi)).isTrue();
        assertThat(converger.converge(site, genAi)).isTrue();
        assertThat(site.getTurSNSiteGenAi().getTurAIAgentId()).isNull();
    }

    @Test
    void anUnknownAgentIsRefused() {
        when(siteAgents.agentExists("ghost")).thenReturn(false);

        assertThatThrownBy(() -> converger.validate(new TurSNManifestGenAi("ghost", null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ghost");
    }
}

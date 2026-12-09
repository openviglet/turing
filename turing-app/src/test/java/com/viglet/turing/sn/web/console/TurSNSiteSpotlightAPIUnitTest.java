/*
 * Copyright (C) 2016-2025 the original author or authors.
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

package com.viglet.turing.sn.web.console;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.mapstruct.factory.Mappers;

import com.viglet.turing.sn.persistence.dto.spotlight.TurSNSiteSpotlightDto;
import com.viglet.turing.sn.persistence.mapper.spotlight.TurSNSiteSpotlightMapper;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.spotlight.TurSNSiteSpotlight;
import com.viglet.turing.system.cache.TurCacheEvictionScheduler;
import com.viglet.turing.sn.persistence.model.spotlight.TurSNSiteSpotlightDocument;
import com.viglet.turing.sn.persistence.model.spotlight.TurSNSiteSpotlightTerm;
import com.viglet.turing.sn.persistence.repository.TurSNSiteRepository;
import com.viglet.turing.sn.persistence.repository.spotlight.TurSNSiteSpotlightDocumentRepository;
import com.viglet.turing.sn.persistence.repository.spotlight.TurSNSiteSpotlightRepository;
import com.viglet.turing.sn.persistence.repository.spotlight.TurSNSiteSpotlightTermRepository;

/**
 * Unit tests for TurSNSiteSpotlightAPI.
 *
 * @author Alexandre Oliveira
 * @since 2026.1.10
 */
class TurSNSiteSpotlightAPIUnitTest {

    @Test
    void testSpotlightListReturnsEmptyWhenMissing() {
        TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
        TurSNSiteSpotlightRepository spotlightRepository = mock(TurSNSiteSpotlightRepository.class);
        TurSNSiteSpotlightMapper spotlightMapper = Mappers.getMapper(TurSNSiteSpotlightMapper.class);
        TurSNSiteSpotlightAPI api = new TurSNSiteSpotlightAPI(siteRepository, spotlightRepository,
                mock(TurSNSiteSpotlightDocumentRepository.class), mock(TurSNSiteSpotlightTermRepository.class),
                spotlightMapper,
                new TurCacheEvictionScheduler(new ConcurrentMapCacheManager()));

        when(siteRepository.findById("site")).thenReturn(Optional.empty());

        List<TurSNSiteSpotlightDto> result = api.turSNSiteSpotlightList("site");

        assertThat(result).isEmpty();
    }

    @Test
    void testSpotlightGetPopulatesRelations() {
        TurSNSiteSpotlightRepository spotlightRepository = mock(TurSNSiteSpotlightRepository.class);
        TurSNSiteSpotlightDocumentRepository documentRepository = mock(TurSNSiteSpotlightDocumentRepository.class);
        TurSNSiteSpotlightTermRepository termRepository = mock(TurSNSiteSpotlightTermRepository.class);
        TurSNSiteSpotlightMapper spotlightMapper = Mappers.getMapper(TurSNSiteSpotlightMapper.class);
        TurSNSiteSpotlightAPI api = new TurSNSiteSpotlightAPI(mock(TurSNSiteRepository.class), spotlightRepository,
                documentRepository, termRepository, spotlightMapper,
                new TurCacheEvictionScheduler(new ConcurrentMapCacheManager()));
        TurSNSiteSpotlight spotlight = new TurSNSiteSpotlight();
        TurSNSiteSpotlightDocument doc = new TurSNSiteSpotlightDocument();
        TurSNSiteSpotlightTerm term = new TurSNSiteSpotlightTerm();

        when(spotlightRepository.findById("id")).thenReturn(Optional.of(spotlight));
        when(documentRepository.findByTurSNSiteSpotlight(spotlight)).thenReturn(Collections.singleton(doc));
        when(termRepository.findByTurSNSiteSpotlight(spotlight)).thenReturn(Collections.singleton(term));

        TurSNSiteSpotlightDto result = api.turSNSiteSpotlightGet("site", "id");

        assertThat(result.getTurSNSiteSpotlightDocuments()).contains(doc);
        assertThat(result.getTurSNSiteSpotlightTerms()).contains(term);
    }

    /** T1448 — a spotlight on a site whose spotlights are off says it is not applied to search. */
    @Test
    void aSpotlightSavedWhereSpotlightsAreOffSaysItIsNotApplied() {
        TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
        TurSNSiteSpotlightRepository spotlightRepository = mock(TurSNSiteSpotlightRepository.class);
        TurSNSiteSpotlightAPI api = new TurSNSiteSpotlightAPI(siteRepository, spotlightRepository,
                mock(TurSNSiteSpotlightDocumentRepository.class), mock(TurSNSiteSpotlightTermRepository.class),
                Mappers.getMapper(TurSNSiteSpotlightMapper.class),
                new TurCacheEvictionScheduler(new ConcurrentMapCacheManager()));
        TurSNSite site = new TurSNSite();
        site.setId("site");
        when(siteRepository.findById("site")).thenReturn(Optional.of(site));
        TurSNSiteSpotlight saved = new TurSNSiteSpotlight();
        saved.setTurSNSite(site);
        when(spotlightRepository.findByTurSNSite(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.eq(site))).thenReturn(List.of(saved));

        assertThat(api.turSNSiteSpotlightAdd(new TurSNSiteSpotlightDto(), "site").getAppliedToSearch()).isFalse();
        assertThat(api.turSNSiteSpotlightList("site")).extracting(TurSNSiteSpotlightDto::getAppliedToSearch)
                .containsExactly(false);

        site.setSpotlightWithResults(1);
        assertThat(api.turSNSiteSpotlightAdd(new TurSNSiteSpotlightDto(), "site").getAppliedToSearch()).isTrue();
        assertThat(api.turSNSiteSpotlightList("site")).extracting(TurSNSiteSpotlightDto::getAppliedToSearch)
                .containsExactly(true);
    }

    @Test
    void testSpotlightDeleteAlwaysTrue() {
        TurSNSiteSpotlightRepository spotlightRepository = mock(TurSNSiteSpotlightRepository.class);
        TurSNSiteSpotlightMapper spotlightMapper = Mappers.getMapper(TurSNSiteSpotlightMapper.class);
        TurSNSiteSpotlightAPI api = new TurSNSiteSpotlightAPI(mock(TurSNSiteRepository.class), spotlightRepository,
                mock(TurSNSiteSpotlightDocumentRepository.class), mock(TurSNSiteSpotlightTermRepository.class),
                spotlightMapper,
                new TurCacheEvictionScheduler(new ConcurrentMapCacheManager()));

        boolean result = api.turSNSiteSpotlightDelete("id", "site");

        assertThat(result).isTrue();
        verify(spotlightRepository).deleteById("id");
    }

    @Test
    void testSpotlightStructureSetsSite() {
        TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
        TurSNSiteSpotlightMapper spotlightMapper = Mappers.getMapper(TurSNSiteSpotlightMapper.class);
        TurSNSiteSpotlightAPI api = new TurSNSiteSpotlightAPI(siteRepository,
                mock(TurSNSiteSpotlightRepository.class), mock(TurSNSiteSpotlightDocumentRepository.class),
                mock(TurSNSiteSpotlightTermRepository.class), spotlightMapper,
                new TurCacheEvictionScheduler(new ConcurrentMapCacheManager()));
        TurSNSite site = new TurSNSite();

        when(siteRepository.findById("site")).thenReturn(Optional.of(site));

        TurSNSiteSpotlightDto result = api.turSNSiteSpotlightStructure("site");

        assertThat(result.getTurSNSite()).isSameAs(site);
    }
}

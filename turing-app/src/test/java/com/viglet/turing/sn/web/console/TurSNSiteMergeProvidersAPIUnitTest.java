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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import com.viglet.turing.searchengine.TurSearchEnginePlugin;
import com.viglet.turing.searchengine.TurSearchEnginePluginFactory;
import com.viglet.turing.sn.persistence.dto.merge.TurSNSiteMergeProvidersDto;
import com.viglet.turing.sn.persistence.mapper.merge.TurSNSiteMergeProvidersMapper;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.merge.TurSNSiteMergeProviders;
import com.viglet.turing.sn.persistence.model.merge.TurSNSiteMergeProvidersField;
import com.viglet.turing.sn.persistence.repository.TurSNSiteRepository;
import com.viglet.turing.sn.persistence.repository.merge.TurSNSiteMergeProvidersFieldRepository;
import com.viglet.turing.sn.persistence.repository.merge.TurSNSiteMergeProvidersRepository;

/**
 * Unit tests for TurSNSiteMergeProvidersAPI.
 *
 * @author Alexandre Oliveira
 * @since 2026.1.10
 */
class TurSNSiteMergeProvidersAPIUnitTest {

    @Test
    void testMergeListReturnsItemsWhenSiteFound() {
        TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
        TurSNSiteMergeProvidersRepository mergeRepository = mock(TurSNSiteMergeProvidersRepository.class);
        TurSNSiteMergeProvidersFieldRepository fieldRepository = mock(TurSNSiteMergeProvidersFieldRepository.class);
        TurSNSiteMergeProvidersMapper mergeMapper = Mappers.getMapper(TurSNSiteMergeProvidersMapper.class);
        TurSNSiteMergeProvidersAPI api = new TurSNSiteMergeProvidersAPI(siteRepository, mergeRepository,
                fieldRepository, mergeMapper, mock(TurSearchEnginePluginFactory.class));
        TurSNSite site = new TurSNSite();
        TurSNSiteMergeProviders merge = new TurSNSiteMergeProviders();

        when(siteRepository.findById("site")).thenReturn(Optional.of(site));
        when(mergeRepository.findByTurSNSite(site)).thenReturn(List.of(merge));

        List<TurSNSiteMergeProvidersDto> result = api.turSNSiteMergeList("site");

        assertThat(result).hasSize(1);
    }

    @Test
    void testMergeGetPopulatesOverwrittenFields() {
        TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
        TurSNSiteMergeProvidersRepository mergeRepository = mock(TurSNSiteMergeProvidersRepository.class);
        TurSNSiteMergeProvidersFieldRepository fieldRepository = mock(TurSNSiteMergeProvidersFieldRepository.class);
        TurSNSiteMergeProvidersMapper mergeMapper = Mappers.getMapper(TurSNSiteMergeProvidersMapper.class);
        TurSNSiteMergeProvidersAPI api = new TurSNSiteMergeProvidersAPI(siteRepository, mergeRepository,
                fieldRepository, mergeMapper, mock(TurSearchEnginePluginFactory.class));
        TurSNSiteMergeProviders merge = new TurSNSiteMergeProviders();
        TurSNSiteMergeProvidersField field = new TurSNSiteMergeProvidersField();

        when(mergeRepository.findById("id")).thenReturn(Optional.of(merge));
        when(fieldRepository.findByTurSNSiteMergeProviders(merge)).thenReturn(Collections.singleton(field));

        TurSNSiteMergeProvidersDto result = api.turSNSiteFieldExtGet("site", "id");

        assertThat(result.getOverwrittenFields()).containsExactly(field);
    }

    @Test
    void testMergeUpdateSavesFields() {
        TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
        TurSNSiteMergeProvidersRepository mergeRepository = mock(TurSNSiteMergeProvidersRepository.class);
        TurSNSiteMergeProvidersFieldRepository fieldRepository = mock(TurSNSiteMergeProvidersFieldRepository.class);
        TurSNSiteMergeProvidersMapper mergeMapper = Mappers.getMapper(TurSNSiteMergeProvidersMapper.class);
        TurSNSiteMergeProvidersAPI api = new TurSNSiteMergeProvidersAPI(siteRepository, mergeRepository,
                fieldRepository, mergeMapper, mock(TurSearchEnginePluginFactory.class));
        TurSNSiteMergeProviders existing = new TurSNSiteMergeProviders();
        existing.setOverwrittenFields(Collections.emptySet());
        TurSNSiteMergeProvidersDto payload = new TurSNSiteMergeProvidersDto();
        TurSNSiteMergeProvidersField field = new TurSNSiteMergeProvidersField();
        payload.setOverwrittenFields(Collections.singleton(field));

        when(mergeRepository.findById("id")).thenReturn(Optional.of(existing));

        TurSNSiteMergeProvidersDto result = api.turSNSiteMergeUpdate("id", payload, "site");

        assertThat(result).isNotNull();
        verify(fieldRepository).save(field);
    }

    @Test
    void testMergeDeleteAlwaysTrue() {
        TurSNSiteMergeProvidersRepository mergeRepository = mock(TurSNSiteMergeProvidersRepository.class);
        TurSNSiteMergeProvidersMapper mergeMapper = Mappers.getMapper(TurSNSiteMergeProvidersMapper.class);
        TurSNSiteMergeProvidersAPI api = new TurSNSiteMergeProvidersAPI(mock(TurSNSiteRepository.class),
                mergeRepository, mock(TurSNSiteMergeProvidersFieldRepository.class), mergeMapper,
                mock(TurSearchEnginePluginFactory.class));

        boolean result = api.turSNSiteMergeDelete("id", "site");

        assertThat(result).isTrue();
        verify(mergeRepository).deleteById("id");
    }

    @Test
    void testMergeStructureDefaultsLocale() {
        TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
        TurSNSiteMergeProvidersMapper mergeMapper = Mappers.getMapper(TurSNSiteMergeProvidersMapper.class);
        TurSNSiteMergeProvidersAPI api = new TurSNSiteMergeProvidersAPI(siteRepository,
                mock(TurSNSiteMergeProvidersRepository.class), mock(TurSNSiteMergeProvidersFieldRepository.class),
                mergeMapper, mock(TurSearchEnginePluginFactory.class));
        TurSNSite site = new TurSNSite();

        when(siteRepository.findById("site")).thenReturn(Optional.of(site));

        TurSNSiteMergeProvidersDto result = api.turSNSiteMergeStructure("site");

        assertThat(result.getLocale()).isEqualTo(Locale.US);
        assertThat(result.getTurSNSite()).isSameAs(site);
    }

    /** T1451 — a merge provider on an engine that cannot look documents up is refused, naming it. */
    @Test
    void aMergeProviderOnAnEngineWithoutFieldValueLookupIsRefused() {
        TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
        TurSNSiteMergeProvidersRepository mergeRepository = mock(TurSNSiteMergeProvidersRepository.class);
        TurSearchEnginePluginFactory pluginFactory = mock(TurSearchEnginePluginFactory.class);
        TurSearchEnginePlugin plugin = mock(TurSearchEnginePlugin.class);
        TurSNSite site = new TurSNSite();
        site.setTurSEInstanceId("se-1");
        when(siteRepository.findById("site")).thenReturn(Optional.of(site));
        when(pluginFactory.getPluginForSeInstance("se-1")).thenReturn(plugin);
        when(plugin.getPluginType()).thenReturn("contentai");
        TurSNSiteMergeProvidersAPI api = new TurSNSiteMergeProvidersAPI(siteRepository, mergeRepository,
                mock(TurSNSiteMergeProvidersFieldRepository.class),
                Mappers.getMapper(TurSNSiteMergeProvidersMapper.class), pluginFactory);

        TurSNSiteMergeProvidersDto body = new TurSNSiteMergeProvidersDto();
        assertThatThrownBy(() -> api.turSNSiteMergeAdd(body, "site"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("contentai");
        org.mockito.Mockito.verifyNoInteractions(mergeRepository);

        when(plugin.supportsFindByFieldValues()).thenReturn(true);
        api.turSNSiteMergeAdd(new TurSNSiteMergeProvidersDto(), "site");
        verify(mergeRepository).save(org.mockito.ArgumentMatchers.any());
    }
}

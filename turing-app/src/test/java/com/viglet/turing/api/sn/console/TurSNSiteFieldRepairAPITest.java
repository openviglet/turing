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

package com.viglet.turing.api.sn.console;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.viglet.turing.api.exception.TurValidationException;
import com.viglet.turing.api.sn.bean.TurSNFieldRepairPayload;
import com.viglet.turing.api.sn.bean.TurSNFieldRepairType;
import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.persistence.model.se.TurSEInstance;
import com.viglet.turing.persistence.model.sn.TurSNSite;
import com.viglet.turing.persistence.model.sn.field.TurSNSiteFieldExt;
import com.viglet.turing.persistence.repository.se.TurSEInstanceRepository;
import com.viglet.turing.persistence.repository.sn.TurSNSiteRepository;
import com.viglet.turing.persistence.repository.sn.field.TurSNSiteFieldExtRepository;
import com.viglet.turing.solr.TurSolrFieldAction;
import com.viglet.turing.solr.TurSolrUtils;
import com.viglet.turing.solr.bean.TurSolrFieldBean;

/**
 * Unit tests for TurSNSiteFieldRepairAPI.
 *
 * @author Alexandre Oliveira
 * @since 2026.1.10
 */
class TurSNSiteFieldRepairAPITest {

    @Test
    void testFieldRepairReturnsOkWhenSiteMissing() {
        TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
        TurSNSiteFieldExtRepository fieldExtRepository = mock(TurSNSiteFieldExtRepository.class);
        TurSEInstanceRepository instanceRepository = mock(TurSEInstanceRepository.class);
        TurSNSiteFieldRepairAPI api = new TurSNSiteFieldRepairAPI(siteRepository, fieldExtRepository,
                instanceRepository);

        TurSNFieldRepairPayload payload = new TurSNFieldRepairPayload();
        payload.setId("field");
        payload.setCore("core");
        payload.setRepairType(TurSNFieldRepairType.SE_CREATE_FIELD);

        try (org.mockito.MockedStatic<TurSolrUtils> utils = org.mockito.Mockito.mockStatic(TurSolrUtils.class)) {
            String result = api.turSNSiteFieldRepair("site", payload);

            assertThat(result).isEqualTo("ok");
            utils.verifyNoInteractions();
        }
    }

    @Test
    void testFieldRepairCreatesFieldWhenRequested() {
        TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
        TurSNSiteFieldExtRepository fieldExtRepository = mock(TurSNSiteFieldExtRepository.class);
        TurSEInstanceRepository instanceRepository = mock(TurSEInstanceRepository.class);
        TurSNSiteFieldRepairAPI api = new TurSNSiteFieldRepairAPI(siteRepository, fieldExtRepository,
                instanceRepository);

        TurSEInstance instance = new TurSEInstance();
        instance.setId("se");
        TurSNSite site = new TurSNSite();
        site.setTurSEInstance(instance);
        TurSNSiteFieldExt fieldExt = new TurSNSiteFieldExt();
        fieldExt.setName("title");
        fieldExt.setType(TurSEFieldType.STRING);
        fieldExt.setMultiValued(1);

        when(siteRepository.findById("site")).thenReturn(Optional.of(site));
        when(fieldExtRepository.findById("field")).thenReturn(Optional.of(fieldExt));
        when(instanceRepository.findById("se")).thenReturn(Optional.of(instance));

        TurSNFieldRepairPayload payload = new TurSNFieldRepairPayload();
        payload.setId("field");
        payload.setCore("core");
        payload.setRepairType(TurSNFieldRepairType.SE_CREATE_FIELD);

        try (org.mockito.MockedStatic<TurSolrUtils> utils = org.mockito.Mockito.mockStatic(TurSolrUtils.class)) {
            String result = api.turSNSiteFieldRepair("site", payload);

            assertThat(result).isEqualTo("ok");
            utils.verify(() -> TurSolrUtils.addOrUpdateField(TurSolrFieldAction.ADD, instance,
                    "core", "title", TurSEFieldType.STRING, true, true));
        }
    }

    @Test
    void testSnChangeTypeIsRefusedForDateRangeField() {
        Fixture fixture = new Fixture(TurSEFieldType.DATE_RANGE);

        try (org.mockito.MockedStatic<TurSolrUtils> utils = org.mockito.Mockito.mockStatic(TurSolrUtils.class)) {
            assertThatThrownBy(() -> fixture.repair(TurSNFieldRepairType.SN_CHANGE_TYPE))
                    .isInstanceOf(TurValidationException.class)
                    .hasMessageContaining("DATE_RANGE")
                    .hasMessageContaining("Create a new field instead");

            assertThat(fixture.fieldExt.getType()).isEqualTo(TurSEFieldType.DATE_RANGE);
            verify(fixture.fieldExtRepository, never()).save(any());
            utils.verifyNoInteractions();
        }
    }

    @Test
    void testSnChangeTypeStillTurnsFacetTextFieldIntoString() {
        Fixture fixture = new Fixture(TurSEFieldType.TEXT);
        fixture.fieldExt.setFacet(1);

        try (org.mockito.MockedStatic<TurSolrUtils> utils = org.mockito.Mockito.mockStatic(TurSolrUtils.class)) {
            String result = fixture.repair(TurSNFieldRepairType.SN_CHANGE_TYPE);

            assertThat(result).isEqualTo("ok");
            assertThat(fixture.fieldExt.getType()).isEqualTo(TurSEFieldType.STRING);
            verify(fixture.fieldExtRepository).save(fixture.fieldExt);
            utils.verifyNoInteractions();
        }
    }

    @Test
    void testRepairAllStillTurnsFacetTextFieldIntoString() {
        Fixture fixture = new Fixture(TurSEFieldType.TEXT);
        fixture.fieldExt.setFacet(1);

        try (org.mockito.MockedStatic<TurSolrUtils> utils = org.mockito.Mockito.mockStatic(TurSolrUtils.class)) {
            utils.when(() -> TurSolrUtils.existsField(fixture.instance, "core", "periodo")).thenReturn(false);

            fixture.repair(TurSNFieldRepairType.REPAIR_ALL);

            assertThat(fixture.fieldExt.getType()).isEqualTo(TurSEFieldType.STRING);
            utils.verify(() -> TurSolrUtils.addOrUpdateField(TurSolrFieldAction.ADD, fixture.instance,
                    "core", "periodo", TurSEFieldType.STRING, true, false));
        }
    }

    @Test
    void testSeChangeTypeKeepsDateRangeOnSolr() {
        Fixture fixture = new Fixture(TurSEFieldType.DATE_RANGE);

        try (org.mockito.MockedStatic<TurSolrUtils> utils = org.mockito.Mockito.mockStatic(TurSolrUtils.class)) {
            utils.when(() -> TurSolrUtils.existsField(fixture.instance, "core", "periodo")).thenReturn(false);

            fixture.repair(TurSNFieldRepairType.SE_CHANGE_TYPE);

            assertThat(fixture.fieldExt.getType()).isEqualTo(TurSEFieldType.DATE_RANGE);
            utils.verify(() -> TurSolrUtils.addOrUpdateField(TurSolrFieldAction.REPLACE, fixture.instance,
                    "core", "periodo", TurSEFieldType.DATE_RANGE, true, false));
            verify(fixture.fieldExtRepository, never()).save(any());
        }
    }

    @Test
    void testSeCreateFieldKeepsDateRangeOnSolr() {
        Fixture fixture = new Fixture(TurSEFieldType.DATE_RANGE);

        try (org.mockito.MockedStatic<TurSolrUtils> utils = org.mockito.Mockito.mockStatic(TurSolrUtils.class)) {
            fixture.repair(TurSNFieldRepairType.SE_CREATE_FIELD);

            utils.verify(() -> TurSolrUtils.addOrUpdateField(TurSolrFieldAction.ADD, fixture.instance,
                    "core", "periodo", TurSEFieldType.DATE_RANGE, true, false));
        }
    }

    @Test
    void testSeEnableMultiValueKeepsDateRangeOnSolr() {
        Fixture fixture = new Fixture(TurSEFieldType.DATE_RANGE);
        fixture.fieldExt.setMultiValued(1);

        try (org.mockito.MockedStatic<TurSolrUtils> utils = org.mockito.Mockito.mockStatic(TurSolrUtils.class)) {
            stubSolrField(utils, fixture, false);

            fixture.repair(TurSNFieldRepairType.SE_ENABLE_MULTI_VALUE);

            utils.verify(() -> TurSolrUtils.addOrUpdateField(TurSolrFieldAction.REPLACE, fixture.instance,
                    "core", "periodo", TurSEFieldType.DATE_RANGE, true, true));
        }
    }

    @Test
    void testRepairAllKeepsDateRangeOnSolrWhenOnlyMultiValuedDiffers() {
        Fixture fixture = new Fixture(TurSEFieldType.DATE_RANGE);
        fixture.fieldExt.setMultiValued(1);

        try (org.mockito.MockedStatic<TurSolrUtils> utils = org.mockito.Mockito.mockStatic(TurSolrUtils.class)) {
            stubSolrField(utils, fixture, false);

            fixture.repair(TurSNFieldRepairType.REPAIR_ALL);

            assertThat(fixture.fieldExt.getType()).isEqualTo(TurSEFieldType.DATE_RANGE);
            utils.verify(() -> TurSolrUtils.addOrUpdateField(TurSolrFieldAction.REPLACE, fixture.instance,
                    "core", "periodo", TurSEFieldType.DATE_RANGE, true, true));
            verify(fixture.fieldExtRepository, never()).save(any());
        }
    }

    /** Stubs a Solr field named {@code periodo} that already exists with the {@code daterange} type. */
    private static void stubSolrField(org.mockito.MockedStatic<TurSolrUtils> utils, Fixture fixture,
            boolean solrMultiValued) {
        utils.when(() -> TurSolrUtils.existsField(fixture.instance, "core", "periodo")).thenReturn(true);
        utils.when(() -> TurSolrUtils.getField(fixture.instance, "core", "periodo"))
                .thenReturn(TurSolrFieldBean.builder().name("periodo").type("daterange")
                        .multiValued(solrMultiValued).build());
        utils.when(() -> TurSolrUtils.getSolrFieldType(TurSEFieldType.DATE_RANGE)).thenReturn("daterange");
    }

    private static final class Fixture {
        final TurSNSiteFieldExtRepository fieldExtRepository = mock(TurSNSiteFieldExtRepository.class);
        final TurSNSiteFieldExt fieldExt = new TurSNSiteFieldExt();
        final TurSEInstance instance = new TurSEInstance();
        final TurSNSiteFieldRepairAPI api;

        Fixture(TurSEFieldType type) {
            TurSNSiteRepository siteRepository = mock(TurSNSiteRepository.class);
            TurSEInstanceRepository instanceRepository = mock(TurSEInstanceRepository.class);
            api = new TurSNSiteFieldRepairAPI(siteRepository, fieldExtRepository, instanceRepository);

            instance.setId("se");
            TurSNSite site = new TurSNSite();
            site.setTurSEInstance(instance);
            fieldExt.setName("periodo");
            fieldExt.setType(type);
            fieldExt.setMultiValued(0);

            when(siteRepository.findById("site")).thenReturn(Optional.of(site));
            when(fieldExtRepository.findById("field")).thenReturn(Optional.of(fieldExt));
            when(instanceRepository.findById("se")).thenReturn(Optional.of(instance));
        }

        String repair(TurSNFieldRepairType repairType) {
            TurSNFieldRepairPayload payload = new TurSNFieldRepairPayload();
            payload.setId("field");
            payload.setCore("core");
            payload.setRepairType(repairType);
            return api.turSNSiteFieldRepair("site", payload);
        }
    }
}

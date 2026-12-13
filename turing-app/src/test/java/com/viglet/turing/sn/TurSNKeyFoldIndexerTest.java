/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed to the Apache Software Foundation (ASF) under one or more contributor license
 * agreements. See the NOTICE file distributed with this work for additional information regarding
 * copyright ownership. The ASF licenses this file to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance with the License. You may obtain a
 * copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package com.viglet.turing.sn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.sn.field.TurSNFieldProvisioner;
import com.viglet.turing.sn.persistence.model.TurSNSite;

/**
 * T1479 — the fold key is written only for a site that names key fields, and a
 * failure to write it never costs the document its place in the index.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurSNKeyFoldIndexerTest {

    private final TurSNFieldProvisioner provisioner = mock(TurSNFieldProvisioner.class);
    private final TurSNKeyFoldIndexer indexer = new TurSNKeyFoldIndexer(provisioner);

    private static TurSNSite site(String foldKeyFields) {
        TurSNSite site = new TurSNSite();
        site.setName("works");
        site.setFoldKeyFields(foldKeyFields);
        return site;
    }

    private static Map<String, Object> document(String id, String workId) {
        Map<String, Object> attributes = new HashMap<>();
        attributes.put("id", id);
        if (workId != null) {
            attributes.put("work_id", workId);
        }
        return attributes;
    }

    @Test
    void aSiteThatFoldsByKeyIndexesTheKeyInOneStringField() {
        Map<String, Object> attributes = document("page-1", "https://repo.example.org/handle/1");

        indexer.enrich(site("work_id, url"), attributes);

        assertThat(attributes).containsEntry(TurSNKeyFold.FIELD, "https://repo.example.org/handle/1");
        verify(provisioner).ensureField(any(), argThat(spec -> TurSNKeyFold.FIELD.equals(spec.getName())
                && spec.getType() == TurSEFieldType.STRING && !spec.isMultiValued()));
    }

    @Test
    void aDocumentWithNoKeyValueIsIndexedUnderItsOwnId() {
        Map<String, Object> attributes = document("lonely", null);

        indexer.enrich(site("work_id"), attributes);

        assertThat(attributes).containsEntry(TurSNKeyFold.FIELD, "lonely");
    }

    @Test
    void aSiteWithNoKeyFieldsIsLeftAsItWas() {
        Map<String, Object> attributes = document("page-1", "https://repo.example.org/handle/1");

        indexer.enrich(site(null), attributes);

        assertThat(attributes).doesNotContainKey(TurSNKeyFold.FIELD);
        verify(provisioner, never()).ensureField(any(), any());
    }

    @Test
    void aProvisioningFailureLeavesTheDocumentWithoutTheKey() {
        doThrow(new IllegalStateException("engine down")).when(provisioner).ensureField(any(), any());
        Map<String, Object> attributes = document("page-1", "w");

        indexer.enrich(site("work_id"), attributes);

        assertThat(attributes).doesNotContainKey(TurSNKeyFold.FIELD).containsEntry("id", "page-1");
    }
}

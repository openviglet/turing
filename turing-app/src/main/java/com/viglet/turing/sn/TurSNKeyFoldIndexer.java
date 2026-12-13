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

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.viglet.turing.client.sn.job.TurSNJobAttributeSpec;
import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.sn.field.TurSNFieldProvisioner;
import com.viglet.turing.sn.persistence.model.TurSNSite;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * T1479 — writes a document's fold key into {@link TurSNKeyFold#FIELD} while the
 * site names key fields, so Solr and Elasticsearch can collapse the whole result
 * set on one keyword field instead of the page alone.
 *
 * <p>The value is the first non-blank key field, else the document's id (see
 * {@link TurSNKeyFold#indexKey}). A site with no key fields is the legacy path:
 * no field is provisioned and nothing is written. A change to the key fields
 * reaches a document only when it is indexed again. Any failure is logged and
 * swallowed, as for the other enrichers, so the document is still indexed.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TurSNKeyFoldIndexer {

    private final TurSNFieldProvisioner fieldProvisioner;

    /**
     * Puts the fold key on the document's fields when the site folds by key.
     *
     * @param turSNSite  the site the document is indexed in
     * @param attributes the document's fields, written in place
     */
    public void enrich(TurSNSite turSNSite, Map<String, Object> attributes) {
        if (turSNSite == null || attributes == null) {
            return;
        }
        List<String> keyFields = TurSNKeyFold.parseList(turSNSite.getFoldKeyFields());
        if (keyFields.isEmpty()) {
            return;
        }
        String key = TurSNKeyFold.indexKey(attributes, keyFields);
        if (key == null) {
            return;
        }
        try {
            ensureField(turSNSite);
            attributes.put(TurSNKeyFold.FIELD, key);
        } catch (Exception e) {
            log.warn("[T1479] Could not index the fold key on site '{}': {}", turSNSite.getName(),
                    e.getMessage());
        }
    }

    private void ensureField(TurSNSite turSNSite) {
        fieldProvisioner.ensureField(turSNSite, TurSNJobAttributeSpec.builder()
                .name(TurSNKeyFold.FIELD)
                .type(TurSEFieldType.STRING)
                .description("T1479 the work a document stands for: the first of the site's "
                        + "key fields with a value, else the document's id. Solr and "
                        + "Elasticsearch collapse the results on it.")
                .mandatory(false)
                .multiValued(false)
                .facet(false)
                .build());
    }
}

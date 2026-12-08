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

package com.viglet.turing.sn.job;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.context.annotation.Lazy;
import org.springframework.jms.annotation.JmsListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.viglet.turing.client.sn.job.TurSNJobAction;
import com.viglet.turing.client.sn.job.TurSNJobItem;
import com.viglet.turing.client.sn.job.TurSNJobItems;
import com.viglet.turing.commons.sn.field.TurSNFieldName;
import com.viglet.turing.sn.TurSNConstants;
import com.viglet.turing.sn.api.TurSNSiteEmbeddings;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.repository.TurSNSiteRepository;
import com.viglet.turing.tenant.TurJmsTenantPropagation;

import lombok.extern.slf4j.Slf4j;

/**
 * Writes the RAG side of an import off the request thread: the batches
 * {@link TurSNImportService} sends to {@link TurSNConstants#EMBEDDING_QUEUE}
 * are embedded here, one at a time and in the order they were sent.
 *
 * <p>A batch's items are applied in order: consecutive CREATEs are embedded
 * together, and a DELETE removes the chunks of the documents it names before
 * the next item runs. The indexing queue removes them too when the engine
 * deletes the document (T1158); doing it again here is what keeps a document
 * created in one batch and deleted in the next out of the RAG collection when
 * its embedding finishes after the engine delete. The listener stays at one
 * consumer, because that order is the contract.
 *
 * <p>Fail-open, as the import was before (T1089): an embedding or removal
 * failure is logged and never reaches the search index.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
@Slf4j
@Component
public class TurSNEmbeddingQueue {

    private final TurSNSiteEmbeddings siteEmbeddings;
    private final TurSNSiteRepository turSNSiteRepository;
    private final TurJmsTenantPropagation turJmsTenantPropagation;
    private final TurSNEmbeddingQueue self;
    private final com.viglet.turing.sn.TurSNPendingDocuments pendingDocuments;

    public TurSNEmbeddingQueue(@Lazy TurSNSiteEmbeddings siteEmbeddings,
            TurSNSiteRepository turSNSiteRepository,
            TurJmsTenantPropagation turJmsTenantPropagation,
            @Lazy TurSNEmbeddingQueue self,
            com.viglet.turing.sn.TurSNPendingDocuments pendingDocuments) {
        this.siteEmbeddings = siteEmbeddings;
        this.turSNSiteRepository = turSNSiteRepository;
        this.turJmsTenantPropagation = turJmsTenantPropagation;
        this.self = self;
        this.pendingDocuments = pendingDocuments;
    }

    /**
     * Restores the tenant from the message header before the transaction opens,
     * then applies the batch through the Spring proxy.
     */
    @JmsListener(destination = TurSNConstants.EMBEDDING_QUEUE,
            id = TurSNConstants.EMBEDDING_QUEUE_LISTENER,
            concurrency = "1-1")
    public void receive(TurSNJobItems turSNJobItems,
            @Header(name = TurJmsTenantPropagation.HEADER, required = false) String tenantId) {
        turJmsTenantPropagation.runForHeader(tenantId, () -> {
            try {
                self.process(turSNJobItems);
            } finally {
                // T1436 — done, a failure included: the site's monitoring stops counting them.
                pendingDocuments.finished(TurSNConstants.EMBEDDING_QUEUE, turSNJobItems);
            }
        });
    }

    @Transactional
    public void process(TurSNJobItems turSNJobItems) {
        if (turSNJobItems == null) {
            return;
        }
        TurSNJobItems creates = new TurSNJobItems();
        for (TurSNJobItem item : turSNJobItems) {
            if (item == null || item.getTurSNJobAction() == null || item.getSiteNames() == null) {
                continue;
            }
            if (item.getTurSNJobAction() == TurSNJobAction.CREATE) {
                creates.add(item);
            } else if (item.getTurSNJobAction() == TurSNJobAction.DELETE) {
                creates = embed(creates);
                remove(item);
            }
        }
        embed(creates);
    }

    /** Embeds the pending CREATEs and returns an empty list for the next run of them. */
    private TurSNJobItems embed(TurSNJobItems creates) {
        if (creates.size() == 0) {
            return creates;
        }
        try {
            siteEmbeddings.addDocuments(creates);
        } catch (RuntimeException e) {
            log.error("RAG embedding of {} document(s) failed; they are still indexed for search: {}",
                    creates.size(), e.getMessage(), e);
        }
        return new TurSNJobItems();
    }

    /** Removes the RAG chunks of what a DELETE names: an id, a type or a set of fields. */
    private void remove(TurSNJobItem item) {
        Map<String, Object> attributes = item.getAttributes();
        if (attributes == null || attributes.isEmpty()) {
            return;
        }
        for (String siteName : item.getSiteNames()) {
            turSNSiteRepository.findByNameIgnoreCase(siteName).ifPresent(site -> {
                try {
                    removeFrom(site, item, attributes);
                } catch (RuntimeException e) {
                    log.error("Removing the RAG chunks of a deleted document from SN Site '{}' failed: {}",
                            siteName, e.getMessage(), e);
                }
            });
        }
    }

    private void removeFrom(TurSNSite site, TurSNJobItem item, Map<String, Object> attributes) {
        if (attributes.containsKey(TurSNFieldName.ID)) {
            siteEmbeddings.removeDocument(site, item.getLocale(), item.getId());
        } else if (attributes.containsKey(TurSNFieldName.TYPE)) {
            siteEmbeddings.removeDocuments(site, item.getLocale(),
                    Map.of(TurSNFieldName.TYPE, String.valueOf(attributes.get(TurSNFieldName.TYPE))));
        } else {
            Map<String, String> fields = new LinkedHashMap<>();
            attributes.forEach((field, value) -> fields.put(field, String.valueOf(value)));
            siteEmbeddings.removeDocuments(site, item.getLocale(), fields);
        }
    }
}

/*
 * Copyright (C) 2016-2024 the original author or authors.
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

package com.viglet.turing.api.sn.queue;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.apache.commons.lang3.LocaleUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.jetbrains.annotations.NotNull;
import org.springframework.jms.annotation.JmsListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.viglet.turing.client.sn.job.TurSNJobAction;
import com.viglet.turing.client.sn.job.TurSNJobAttributeSpec;
import com.viglet.turing.client.sn.job.TurSNJobItem;
import com.viglet.turing.client.sn.job.TurSNJobItems;
import com.viglet.turing.commons.indexing.TurIndexingStatus;
import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.commons.sn.field.TurSNFieldName;
import com.viglet.turing.commons.utils.TurCommonsUtils;
import com.viglet.turing.logging.TurLoggingUtils;
import com.viglet.turing.persistence.model.sn.TurSNSite;
import com.viglet.turing.persistence.model.sn.field.TurSNSiteField;
import com.viglet.turing.persistence.model.sn.field.TurSNSiteFieldExt;
import com.viglet.turing.persistence.model.sn.field.TurSNSiteFieldExtFacet;
import com.viglet.turing.persistence.repository.se.TurSEInstanceRepository;
import com.viglet.turing.persistence.repository.sn.TurSNSiteRepository;
import com.viglet.turing.persistence.repository.sn.field.TurSNSiteFieldExtFacetRepository;
import com.viglet.turing.persistence.repository.sn.field.TurSNSiteFieldExtRepository;
import com.viglet.turing.persistence.repository.sn.field.TurSNSiteFieldRepository;
import com.viglet.turing.persistence.repository.sn.locale.TurSNSiteLocaleRepository;
import com.viglet.turing.plugins.se.TurSearchEnginePlugin;
import com.viglet.turing.plugins.se.TurSearchEnginePluginFactory;
import com.viglet.turing.sn.TurSNConstants;
import com.viglet.turing.sn.TurSNFieldType;
import com.viglet.turing.sn.field.TurSNDateRangeNormalizer;
import com.viglet.turing.sn.spotlight.TurSNSpotlightProcess;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

@Component
@Slf4j
public class TurSNProcessQueue {
    public static final String DEFAULT = "default";
    public static final String INDEXED = "Indexed";
    public static final String DEINDEXED = "Deindexed";
    private final TurSearchEnginePluginFactory pluginFactory;
    private final TurSNSiteRepository turSNSiteRepository;
    private final TurSNSiteLocaleRepository turSNSiteLocaleRepository;
    private final TurSNMergeProvidersProcess turSNMergeProvidersProcess;
    private final TurSNSpotlightProcess turSNSpotlightProcess;
    private final TurSNSiteFieldRepository turSNSiteFieldRepository;
    private final TurSNSiteFieldExtRepository turSNSiteFieldExtRepository;
    private final TurSNSiteFieldExtFacetRepository turSNSiteFieldExtFacetRepository;
    private final TurSEInstanceRepository turSEInstanceRepository;

    /**
     * Tracks (site:core:field) tuples whose Solr multiValued flag has already
     * been reconciled in this JVM run, so the schema is repaired at most once
     * per field instead of on every indexed document.
     */
    private final Set<String> reconciledMultiValuedFields = ConcurrentHashMap.newKeySet();

    public TurSNProcessQueue(TurSearchEnginePluginFactory pluginFactory,
            TurSNSiteRepository turSNSiteRepository,
            TurSNSiteLocaleRepository turSNSiteLocaleRepository,
            TurSNMergeProvidersProcess turSNMergeProvidersProcess,
            TurSNSpotlightProcess turSNSpotlightProcess,
            TurSNSiteFieldRepository turSNSiteFieldRepository,
            TurSNSiteFieldExtRepository turSNSiteFieldExtRepository,
            TurSNSiteFieldExtFacetRepository turSNSiteFieldExtFacetRepository,
            TurSEInstanceRepository turSEInstanceRepository) {
        this.pluginFactory = pluginFactory;
        this.turSNSiteRepository = turSNSiteRepository;
        this.turSNSiteLocaleRepository = turSNSiteLocaleRepository;
        this.turSNMergeProvidersProcess = turSNMergeProvidersProcess;
        this.turSNSpotlightProcess = turSNSpotlightProcess;
        this.turSNSiteFieldRepository = turSNSiteFieldRepository;
        this.turSNSiteFieldExtRepository = turSNSiteFieldExtRepository;
        this.turSNSiteFieldExtFacetRepository = turSNSiteFieldExtFacetRepository;
        this.turSEInstanceRepository = turSEInstanceRepository;
    }

    @JmsListener(destination = TurSNConstants.INDEXING_QUEUE, id = TurSNConstants.INDEXING_QUEUE_LISTENER, concurrency = "${turing.jms.concurrency:1-1}")
    @Transactional
    public void receiveIndexingQueue(TurSNJobItems turSNJobItems) {
        receiveQueueLog(turSNJobItems);
        Optional.of(turSNJobItems).ifPresentOrElse(jobItems -> jobItems.forEach(
                turSNJobItem -> turSNJobItem.getSiteNames().forEach(siteName -> {
                    log.debug("receiveIndexingQueue: looking up site='{}' action={} locale={}",
                            siteName, turSNJobItem.getTurSNJobAction(), turSNJobItem.getLocale());
                    var siteOpt = turSNSiteRepository.findByNameIgnoreCase(siteName);
                    if (siteOpt.isEmpty()) {
                        log.warn("receiveIndexingQueue: site '{}' not found in DB — skipping", siteName);
                        return;
                    }
                    var turSNSite = siteOpt.get();
                    log.debug("receiveIndexingQueue: found site='{}' seInstance={}",
                            turSNSite.getName(),
                            turSNSite.getTurSEInstance() != null ? turSNSite.getTurSEInstance().getId() : "null");
                    if (processJob(turSNSite, turSNJobItem)) {
                        processQueueInfo(turSNSite, turSNJobItem);
                    } else {
                        noProcessedWarning(turSNSite, turSNJobItem);
                    }
                    TurLoggingUtils.setSuccessStatus(turSNJobItem, TurIndexingStatus.FINISHED);
                })),
                () -> log.debug("turSNJob empty or siteId empty"));
    }

    private static void receiveQueueLog(TurSNJobItems turSNJobItems) {
        turSNJobItems.forEach(turSNJobItem -> TurLoggingUtils.setSuccessStatus(turSNJobItem,
                TurIndexingStatus.RECEIVED_FROM_QUEUE));

        if (log.isDebugEnabled()) {
            String json = JsonMapper.builder()
                    .build()
                    .writerWithDefaultPrettyPrinter()
                    .writeValueAsString(turSNJobItems);
            log.debug("receiveQueue turSNJobItems: {}", json);
        }
    }

    private void noProcessedWarning(TurSNSite turSNSite, TurSNJobItem turSNJobItem) {
        log.warn("Object ID '{}' of '{}' SN Site ({}) was not processed",
                turSNJobItem.getAttributes().get(TurSNFieldName.ID), turSNSite.getName(),
                turSNJobItem.getLocale());
        TurLoggingUtils.setSuccessStatus(turSNJobItem, TurIndexingStatus.NOT_PROCESSED);
    }

    private boolean processJob(TurSNSite turSNSite, TurSNJobItem turSNJobItem) {
        log.debug("processJob TurSNJobItem: {}", turSNJobItem);
        return switch (turSNJobItem.getTurSNJobAction()) {
            case CREATE -> createJob(turSNSite, turSNJobItem);
            case DELETE -> deleteJob(turSNSite, turSNJobItem);
            case COMMIT -> commitJob(turSNSite, turSNJobItem);
        };
    }

    private boolean commitJob(TurSNSite turSNSite, TurSNJobItem turSNJobItem) {
        return pluginFactory.getPluginForSite(turSNSite).commit(turSNSite, turSNJobItem.getLocale());
    }

    private boolean deleteJob(TurSNSite turSNSite, TurSNJobItem turSNJobItem) {
        return (turSNSpotlightProcess.isSpotlightJob(turSNJobItem))
                ? turSNSpotlightProcess.deleteUnmanagedSpotlight(turSNJobItem, turSNSite)
                : deIndex(turSNJobItem, turSNSite);
    }

    private boolean createJob(TurSNSite turSNSite, TurSNJobItem turSNJobItem) {
        return turSNSpotlightProcess.isSpotlightJob(turSNJobItem)
                ? turSNSpotlightProcess.createUnmanagedSpotlight(turSNJobItem, turSNSite)
                : index(turSNJobItem, turSNSite);
    }

    private void processQueueInfo(TurSNSite turSNSite, TurSNJobItem turSNJobItem) {
        if (ObjectUtils.allNotNull(turSNSite, turSNJobItem)
                && turSNJobItem.getAttributes() != null) {
            if (Objects.requireNonNull(turSNJobItem.getTurSNJobAction()) == TurSNJobAction.CREATE) {
                logCrudObject(turSNSite, turSNJobItem, INDEXED);
                TurLoggingUtils.setSuccessStatus(turSNJobItem, TurIndexingStatus.INDEXED);
            } else if (turSNJobItem.getTurSNJobAction() == TurSNJobAction.DELETE) {
                logCrudObject(turSNSite, turSNJobItem, DEINDEXED);
                TurLoggingUtils.setSuccessStatus(turSNJobItem, TurIndexingStatus.DEINDEXED);
            }
        }
    }

    private static void logCrudObject(TurSNSite turSNSite, TurSNJobItem turSNJobItem,
            String action) {
        if (turSNJobItem.getAttributes().containsKey(TurSNFieldName.ID))
            logCrudObjectMessage(turSNSite, turSNJobItem, action, TurSNFieldName.ID);
        else if (turSNJobItem.getAttributes().containsKey(TurSNFieldName.TYPE))
            logCrudObjectMessage(turSNSite, turSNJobItem, action, TurSNFieldName.TYPE);
    }

    private static void logCrudObjectMessage(TurSNSite turSNSite, TurSNJobItem turSNJobItem,
            String action, String attribute) {
        log.info("{} the Object ID '{}' of '{}' SN Site ({}).", action,
                turSNJobItem.getAttributes().get(attribute), turSNSite.getName(),
                turSNJobItem.getLocale());
    }

    public boolean deIndex(TurSNJobItem turSNJobItem, TurSNSite turSNSite) {
        log.debug("DeIndex");
        TurSearchEnginePlugin plugin = pluginFactory.getPluginForSite(turSNSite);
        if (turSNJobItem.getAttributes().containsKey(TurSNFieldName.ID)) {
            return plugin.deIndex(turSNSite, turSNJobItem.getLocale(), turSNJobItem.getId());
        } else if (turSNJobItem.getAttributes().containsKey(TurSNFieldName.TYPE)) {
            return plugin.deIndexByType(turSNSite, turSNJobItem.getLocale(),
                    (String) turSNJobItem.getAttributes().get(TurSNFieldName.TYPE));
        }
        return false;
    }

    private boolean index(TurSNJobItem turSNJobItem, TurSNSite turSNSite) {
        // DATE_RANGE values must be normalized BEFORE removeDuplicateTerms, which
        // stringifies list items ({start,end} objects would become "{start=..., end=...}").
        Map<String, Object> attributes = this.removeDuplicateTerms(normalizeDateRanges(turSNSite,
                turSNJobItem.getSpecs(), turSNMergeProvidersProcess.mergeDocuments(turSNSite,
                        getConsolidateResults(turSNJobItem), turSNJobItem.getLocale())));
        createMissingFields(turSNSite, turSNJobItem.getSpecs());
        promoteMultiValuedFromPayload(turSNSite, attributes);
        return pluginFactory.getPluginForSite(turSNSite).indexDocument(turSNSite, turSNJobItem.getLocale(), attributes);
    }

    /**
     * Converts the values of every DATE_RANGE field (known to the site or declared
     * by the job specs) into Solr range strings. Invalid values are dropped; an
     * attribute left without any valid range is removed from the document.
     */
    Map<String, Object> normalizeDateRanges(TurSNSite turSNSite,
            List<TurSNJobAttributeSpec> specs, Map<String, Object> attributes) {
        if (attributes == null || attributes.isEmpty()) {
            return attributes;
        }
        Set<String> dateRangeFields = dateRangeFieldNames(turSNSite, specs);
        if (dateRangeFields.isEmpty()) {
            return attributes;
        }
        Map<String, Object> normalized = new HashMap<>(attributes);
        dateRangeFields.stream().filter(normalized::containsKey).forEach(fieldName -> {
            List<String> ranges = TurSNDateRangeNormalizer.normalize(fieldName, normalized.get(fieldName));
            if (ranges.isEmpty()) {
                normalized.remove(fieldName);
            } else if (ranges.size() == 1) {
                normalized.put(fieldName, ranges.getFirst());
            } else {
                normalized.put(fieldName, new ArrayList<>(ranges));
            }
        });
        return normalized;
    }

    private Set<String> dateRangeFieldNames(TurSNSite turSNSite, List<TurSNJobAttributeSpec> specs) {
        Set<String> names = turSNSiteFieldRepository.findByTurSNSite(turSNSite).stream()
                .filter(field -> field.getType() == TurSEFieldType.DATE_RANGE)
                .map(TurSNSiteField::getName)
                .collect(Collectors.toCollection(HashSet::new));
        Optional.ofNullable(specs).ifPresent(list -> list.stream()
                .filter(spec -> spec.getType() == TurSEFieldType.DATE_RANGE)
                .map(TurSNJobAttributeSpec::getName)
                .forEach(names::add));
        return names;
    }

    private void createMissingFields(TurSNSite turSNSite,
            List<TurSNJobAttributeSpec> turSNAttributeSpecs) {
        turSNAttributeSpecs.forEach(spec -> {
            if (!turSNSiteFieldExtRepository.existsByTurSNSiteAndName(turSNSite, spec.getName())) {
                final TurSNSiteField turSNSiteField = saveSiteField(turSNSite, spec);
                saveFaceLocales(spec, saveSiteFieldExt(turSNSite, spec, turSNSiteField));
                turSNSiteLocaleRepository.findByTurSNSite(turSNSite).stream()
                        .filter(turSNSiteLocale -> !existsFieldInSearchEngine(turSNSite,
                                turSNSiteLocale.getCore(), spec.getName()))
                        .forEach(turSNSiteLocale -> createFieldInSearchEngine(turSNSite,
                                turSNSiteLocale.getCore(), turSNSiteField));
            } else {
                reconcileMultiValuedField(turSNSite, spec.getName());
            }
        });
    }

    /**
     * Self-heals the Solr schema for an already-known field: when the field is
     * multiValued in Turing but the Solr field was created single-valued (the
     * flag changed afterwards), indexing several values fails with
     * "multiple values encountered for non multiValued field". This REPLACEs the
     * Solr field as multiValued. Reconciled at most once per (site, core, field)
     * per JVM run (see {@link #reconciledMultiValuedFields}).
     */
    private void reconcileMultiValuedField(TurSNSite turSNSite, String fieldName) {
        if (turSNSite.getTurSEInstance() == null
                || !reconciledMultiValuedFields.add(turSNSite.getId() + ':' + fieldName)) {
            // Either no engine, or this field was already reconciled in this JVM run.
            return;
        }
        boolean multiValued = turSNSiteFieldRepository.findByTurSNSite(turSNSite).stream()
                .filter(field -> field.getName().equals(fieldName))
                .findFirst().map(field -> field.getMultiValued() == 1).orElse(false);
        if (!multiValued) {
            return;
        }
        turSEInstanceRepository.findById(turSNSite.getTurSEInstance().getId())
                .ifPresent(seInstance -> {
                    TurSearchEnginePlugin plugin = pluginFactory.getPluginForSite(turSNSite);
                    // Make the engine field multiValued WITHOUT changing its type — changing a
                    // numeric/points type (e.g. pdouble->pfloat) corrupts an existing index.
                    turSNSiteLocaleRepository.findByTurSNSite(turSNSite).forEach(turSNSiteLocale ->
                            plugin.reconcileMultiValued(seInstance, turSNSiteLocale.getCore(), fieldName));
                });
    }

    /**
     * Defensive fix for facet fields whose payload carries several values (e.g. a course with
     * many offerings → multiple {@code endOfClasses} dates). When a NON-multiValued field of a
     * non-concatenable type (DATE/numeric/BOOL/CURRENCY) receives multiple values, the document
     * handler concatenates them into a single string that Solr rejects ("Invalid Date Math
     * String" / number format error). This promotes the field to multiValued — in Turing and in
     * the search engine, preserving the type — so each value is indexed separately. Runs at most
     * once per (site, field) per JVM run.
     */
    private void promoteMultiValuedFromPayload(TurSNSite turSNSite, Map<String, Object> attributes) {
        if (turSNSite.getTurSEInstance() == null || attributes == null) {
            return;
        }
        Map<String, TurSNSiteField> fieldsByName = null;
        for (Entry<String, Object> attribute : attributes.entrySet()) {
            if (!hasMultipleValues(attribute.getValue())
                    || !reconciledMultiValuedFields.add(turSNSite.getId() + ":mv:" + attribute.getKey())) {
                continue;
            }
            if (fieldsByName == null) {
                fieldsByName = turSNSiteFieldRepository.findByTurSNSite(turSNSite).stream()
                        .collect(Collectors.toMap(TurSNSiteField::getName, field -> field, (a, b) -> a));
            }
            TurSNSiteField field = fieldsByName.get(attribute.getKey());
            if (field != null && field.getMultiValued() != 1
                    && concatenationBreaksType(field.getType())) {
                promoteFieldToMultiValued(turSNSite, field);
            }
        }
    }

    private void promoteFieldToMultiValued(TurSNSite turSNSite, TurSNSiteField field) {
        log.info("Auto-promoting field '{}' (type {}) to multiValued: document carries multiple "
                + "values for a non-concatenable type.", field.getName(), field.getType());
        field.setMultiValued(1);
        turSNSiteFieldRepository.save(field);
        turSNSiteFieldExtRepository.findByTurSNSiteAndEnabled(turSNSite, 1).stream()
                .filter(fieldExt -> fieldExt.getName().equals(field.getName()))
                .forEach(fieldExt -> {
                    fieldExt.setMultiValued(1);
                    turSNSiteFieldExtRepository.save(fieldExt);
                });
        turSEInstanceRepository.findById(turSNSite.getTurSEInstance().getId())
                .ifPresent(seInstance -> {
                    TurSearchEnginePlugin plugin = pluginFactory.getPluginForSite(turSNSite);
                    turSNSiteLocaleRepository.findByTurSNSite(turSNSite).forEach(turSNSiteLocale ->
                            plugin.reconcileMultiValued(seInstance, turSNSiteLocale.getCore(),
                                    field.getName()));
                });
    }

    private static boolean hasMultipleValues(Object value) {
        if (value instanceof Collection<?> collection) {
            return collection.size() > 1;
        }
        if (value instanceof org.json.JSONArray jsonArray) {
            return jsonArray.length() > 1;
        }
        return false;
    }

    private static boolean concatenationBreaksType(TurSEFieldType type) {
        if (type == null) {
            return false;
        }
        return switch (type) {
            case DATE, INT, LONG, FLOAT, DOUBLE, BOOL, CURRENCY, DATE_RANGE -> true;
            case STRING, TEXT, ARRAY -> false;
        };
    }

    private void saveFaceLocales(TurSNJobAttributeSpec spec, TurSNSiteFieldExt turSNSiteFieldExt) {
        if (spec.getFacetName() == null) return;
        Set<TurSNSiteFieldExtFacet> facetLocales = new HashSet<>();
        spec.getFacetName().forEach((key, value) -> {
            if (!key.equals(DEFAULT)) {
                TurSNSiteFieldExtFacet turSNSiteFieldExtFacet = new TurSNSiteFieldExtFacet();
                turSNSiteFieldExtFacet.setLocale(LocaleUtils.toLocale(key));
                turSNSiteFieldExtFacet.setLabel(value);
                turSNSiteFieldExtFacet.setTurSNSiteFieldExt(turSNSiteFieldExt);
                facetLocales.add(turSNSiteFieldExtFacet);
            }
        });
        turSNSiteFieldExtFacetRepository.saveAll(facetLocales);
    }

    @NotNull
    private TurSNSiteFieldExt saveSiteFieldExt(TurSNSite turSNSite, TurSNJobAttributeSpec spec,
            TurSNSiteField turSNSiteField) {
        Map<String, String> facetName = spec.getFacetName();
        // A DATE_RANGE field cannot be a facet (DateRangeField has no docValues).
        boolean facet = spec.isFacet() && turSNSiteField.getType() != TurSEFieldType.DATE_RANGE;
        if (spec.isFacet() && !facet) {
            log.warn("Field '{}' is DATE_RANGE and cannot be a facet; creating it with facet disabled.",
                    turSNSiteField.getName());
        }
        TurSNSiteFieldExt turSNSiteFieldExt = TurSNSiteFieldExt.builder().enabled(1)
                .name(turSNSiteField.getName()).description(turSNSiteField.getDescription())
                .facet(facet ? 1 : 0)
                .facetName(facetName != null ? facetName.get(DEFAULT) : null).hl(0)
                .multiValued(turSNSiteField.getMultiValued()).mlt(0)
                .externalId(turSNSiteField.getId()).snType(TurSNFieldType.SE)
                .type(turSNSiteField.getType()).turSNSite(turSNSite).build();
        turSNSiteFieldExtRepository.save(turSNSiteFieldExt);
        return turSNSiteFieldExt;
    }

    @NotNull
    private TurSNSiteField saveSiteField(TurSNSite turSNSite, TurSNJobAttributeSpec spec) {
        TurSNSiteField turSNSiteField = TurSNSiteField.builder().name(spec.getName())
                .description(spec.getDescription()).type(spec.getType())
                .multiValued(spec.isMultiValued() ? 1 : 0).turSNSite(turSNSite).build();
        turSNSiteFieldRepository.save(turSNSiteField);
        return turSNSiteField;
    }

    private void createFieldInSearchEngine(TurSNSite turSNSite, String coreName,
            TurSNSiteField turSNSiteField) {
        turSEInstanceRepository.findById(turSNSite.getTurSEInstance().getId())
                .ifPresent(seInstance -> pluginFactory.getPluginForSite(turSNSite)
                        .addOrUpdateField(seInstance, coreName, turSNSiteField.getName(),
                                turSNSiteField.getType(), true, turSNSiteField.getMultiValued() == 1, true));
    }

    private boolean existsFieldInSearchEngine(TurSNSite turSNSite, String coreName, String name) {
        if (turSNSite.getTurSEInstance() == null) return false;
        return turSEInstanceRepository.findById(turSNSite.getTurSEInstance().getId())
                .map(seInstance -> pluginFactory.getPluginForSite(turSNSite).fieldExists(seInstance, coreName, name))
                .orElse(false);
    }

    private Map<String, Object> getConsolidateResults(TurSNJobItem turSNJobItem) {
        Map<String, Object> consolidateResults = new HashMap<>();
        Optional.ofNullable(turSNJobItem.getAttributes())
                .ifPresent(attributes -> attributes.forEach((key, value1) -> {
                    log.debug("SE Consolidate Value: {}", value1);
                    Optional.ofNullable(value1).ifPresent(value -> {
                        log.debug("SE Consolidate Class: {}", value.getClass().getName());
                        consolidateResults.put(key, value);
                    });
                }));
        return consolidateResults;
    }

    public Map<String, Object> removeDuplicateTerms(Map<String, Object> attributes) {
        Map<String, Object> attributesWithUniqueTerms = new HashMap<>();
        Optional.ofNullable(attributes).ifPresent(attr -> attr.entrySet().stream()
                .filter(attribute -> attribute.getValue() != null).forEach(attribute -> {
                    log.debug("removeDuplicateTerms: attribute Value: {}", attribute.getValue());
                    log.debug("removeDuplicateTerms: attribute Class: {}",
                            attribute.getValue().getClass().getName());
                    if (attribute.getValue() instanceof ArrayList) {
                        removeDuplicateTermsFromMultiValue(attributesWithUniqueTerms, attribute);
                    } else {
                        attributesWithUniqueTerms.put(attribute.getKey(), attribute.getValue());
                    }
                }));
        log.debug("removeDuplicateTerms: attributesWithUniqueTerms: {}", attributesWithUniqueTerms);
        return attributesWithUniqueTerms;
    }

    private void removeDuplicateTermsFromMultiValue(Map<String, Object> attributesWithUniqueTerms,
            Entry<String, Object> attribute) {
        List<?> attributeArray = (ArrayList<?>) attribute.getValue();
        if (!attributeArray.isEmpty()) {
            List<String> list = TurCommonsUtils.cloneListOfTermsAsString(attributeArray);
            Set<String> termsUnique = new HashSet<>(list);
            List<Object> arrayValue = new ArrayList<>(termsUnique);
            attributesWithUniqueTerms.put(attribute.getKey(), arrayValue);
            termsUnique.forEach(term -> log.debug(
                    "removeDuplicateTerms: attributesWithUniqueTerms Array Value: {}", term));
        }
    }
}

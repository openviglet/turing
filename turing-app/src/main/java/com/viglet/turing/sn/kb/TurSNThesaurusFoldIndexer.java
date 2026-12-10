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
package com.viglet.turing.sn.kb;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExt;
import com.viglet.turing.sn.persistence.repository.field.TurSNSiteFieldExtRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * T1461 — the index-time enricher that writes the values of each field marked
 * {@code foldByThesaurus} as the site Thesaurus's preferred labels
 * ({@link TurThesaurusFold}), so "Lima, Ana" and "A. Lima" are one facet value with
 * no LLM call: the same fold the entity facets (T1228) take, for a field a source
 * already sends structured. Wired into {@code TurSNProcessQueue} after the entity
 * enricher.
 *
 * <p>A site with no such field, or no Thesaurus selected for the document's locale,
 * indexes byte for byte as before. A list keeps its order with each label once; a
 * value that is not text is left alone. <strong>Defensive</strong>: any failure is
 * logged and the document is indexed as sent.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TurSNThesaurusFoldIndexer {

    private final TurSNSiteFieldExtRepository fieldExtRepository;
    private final TurSNRecognitionDictionaries dictionaries;

    /** Folds the marked fields of {@code attributes} in place; no-op unless one is marked. */
    public void enrich(TurSNSite turSNSite, Locale locale, Map<String, Object> attributes) {
        if (turSNSite == null || attributes == null || attributes.isEmpty()) {
            return;
        }
        try {
            List<String> fields = fieldExtRepository
                    .findByTurSNSiteAndFoldByThesaurusTrueAndEnabled(turSNSite, 1).stream()
                    .map(TurSNSiteFieldExt::getName)
                    .filter(attributes::containsKey)
                    .toList();
            if (fields.isEmpty()) {
                return;
            }
            TurRecognitionDictionary dictionary = dictionaries.getDictionary(turSNSite, locale);
            if (dictionary == null || dictionary.isEmpty()) {
                return;
            }
            for (String field : fields) {
                attributes.computeIfPresent(field, (name, value) -> folded(value, dictionary));
            }
        } catch (Exception e) {
            log.warn("[T1461] thesaurus fold failed on site '{}': {}", turSNSite.getName(), e.getMessage());
        }
    }

    /** A text as its label; a list with each text as its label, once each, in order. */
    static Object folded(Object value, TurRecognitionDictionary dictionary) {
        if (value instanceof CharSequence text) {
            return TurThesaurusFold.fold(text.toString(), dictionary);
        }
        if (value instanceof Collection<?> values) {
            Set<Object> out = new LinkedHashSet<>();
            for (Object item : values) {
                out.add(item instanceof CharSequence text ? TurThesaurusFold.fold(text.toString(), dictionary) : item);
            }
            return new ArrayList<>(out);
        }
        return value;
    }
}

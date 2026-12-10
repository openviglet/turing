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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExt;
import com.viglet.turing.sn.persistence.repository.field.TurSNSiteFieldExtRepository;

/**
 * T1461 — a field marked {@code foldByThesaurus} is indexed as the Thesaurus's
 * preferred labels; every other field, and every site without one, as sent.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
@ExtendWith(MockitoExtension.class)
class TurSNThesaurusFoldIndexerTest {

    private static final TurRecognizedTerm ANA = new TurRecognizedTerm("t1", "Ana Lima", List.of("Ana Lima"));

    @Mock
    private TurSNSiteFieldExtRepository fieldExtRepository;
    @Mock
    private TurSNRecognitionDictionaries dictionaries;
    @InjectMocks
    private TurSNThesaurusFoldIndexer indexer;

    private final TurSNSite site = new TurSNSite();

    private static TurSNSiteFieldExt field(String name) {
        return TurSNSiteFieldExt.builder().name(name).foldByThesaurus(true).enabled(1).build();
    }

    @Test
    void theMarkedFieldIsWrittenAsPreferredLabelsOnceEachInOrder() {
        when(fieldExtRepository.findByTurSNSiteAndFoldByThesaurusTrueAndEnabled(site, 1))
                .thenReturn(List.of(field("author")));
        when(dictionaries.getDictionary(site, Locale.US)).thenReturn(TurRecognitionDictionary.builder()
                .add("Ana Lima", false, false, ANA)
                .add("A. Lima", false, false, ANA)
                .build());
        Map<String, Object> attributes = new HashMap<>(Map.of(
                "author", List.of("Lima, Ana", "Eva Reis", "A. Lima", 7),
                "editor", "Lima, Ana"));

        indexer.enrich(site, Locale.US, attributes);

        assertThat(attributes).containsEntry("author", List.of("Ana Lima", "Eva Reis", 7))
                .containsEntry("editor", "Lima, Ana");
    }

    @Test
    void aSingleValueIsFoldedToo() {
        when(fieldExtRepository.findByTurSNSiteAndFoldByThesaurusTrueAndEnabled(site, 1))
                .thenReturn(List.of(field("author")));
        when(dictionaries.getDictionary(site, Locale.US)).thenReturn(TurRecognitionDictionary.builder()
                .add("Ana Lima", false, false, ANA).build());
        Map<String, Object> attributes = new HashMap<>(Map.of("author", "lima, ana"));

        indexer.enrich(site, Locale.US, attributes);

        assertThat(attributes).containsEntry("author", "Ana Lima");
    }

    @Test
    void aSiteWithNoMarkedFieldNeverReadsTheThesaurus() {
        when(fieldExtRepository.findByTurSNSiteAndFoldByThesaurusTrueAndEnabled(site, 1)).thenReturn(List.of());
        Map<String, Object> attributes = new HashMap<>(Map.of("author", "Lima, Ana"));

        indexer.enrich(site, Locale.US, attributes);

        assertThat(attributes).containsEntry("author", "Lima, Ana");
        verify(dictionaries, never()).getDictionary(any(), any());
    }

    @Test
    void aLocaleWithNoThesaurusIndexesAsSent() {
        when(fieldExtRepository.findByTurSNSiteAndFoldByThesaurusTrueAndEnabled(site, 1))
                .thenReturn(List.of(field("author")));
        when(dictionaries.getDictionary(site, Locale.FRANCE)).thenReturn(TurRecognitionDictionary.builder().build());
        Map<String, Object> attributes = new HashMap<>(Map.of("author", List.of("Lima, Ana")));

        indexer.enrich(site, Locale.FRANCE, attributes);

        assertThat(attributes).containsEntry("author", List.of("Lima, Ana"));
    }

    @Test
    void aFailureLeavesTheDocumentAsSent() {
        when(fieldExtRepository.findByTurSNSiteAndFoldByThesaurusTrueAndEnabled(site, 1))
                .thenThrow(new IllegalStateException("database down"));
        Map<String, Object> attributes = new HashMap<>(Map.of("author", "Lima, Ana"));

        indexer.enrich(site, Locale.US, attributes);

        assertThat(attributes).containsEntry("author", "Lima, Ana");
    }
}

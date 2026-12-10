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

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * T1461 — a value written as the Thesaurus's preferred label: whole matches only,
 * "Surname, Name" retried once, anything else kept as sent.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurThesaurusFoldTest {

    private static final TurRecognizedTerm ANA = new TurRecognizedTerm("t1", "Ana Paula Lima", List.of("Ana Paula Lima"));
    private static final TurRecognizedTerm RUI = new TurRecognizedTerm("t2", "Rui Costa", List.of("Rui Costa"));

    private static TurRecognitionDictionary dictionary() {
        return TurRecognitionDictionary.builder()
                .add("Ana Paula Lima", false, false, ANA)
                .add("A. P. Lima", false, false, ANA)
                .add("Rui Costa", false, false, RUI)
                .build();
    }

    @Test
    void aVariantIsWrittenAsItsPreferredLabelWhateverItsCaseAndAccents() {
        assertThat(TurThesaurusFold.fold("a. p.  lima", dictionary())).isEqualTo("Ana Paula Lima");
        assertThat(TurThesaurusFold.fold("Rúi Costa", dictionary())).isEqualTo("Rui Costa");
    }

    @Test
    void aNameWrittenSurnameFirstIsMatchedWithoutBeingListed() {
        assertThat(TurThesaurusFold.fold("Lima, Ana Paula", dictionary())).isEqualTo("Ana Paula Lima");
        assertThat(TurThesaurusFold.fold("Costa, Rui", dictionary())).isEqualTo("Rui Costa");
    }

    @Test
    void onlyOneCommaIsReadAsSurnameFirst() {
        assertThat(TurThesaurusFold.fold("Lima, Ana Paula, Costa", dictionary())).isEqualTo("Lima, Ana Paula, Costa");
        assertThat(TurThesaurusFold.uninverted("Lima,")).isEmpty();
        assertThat(TurThesaurusFold.uninverted("Costa, Rui")).contains("Rui Costa");
    }

    @Test
    void aTermInsideALongerValueIsNotTheValue() {
        assertThat(TurThesaurusFold.fold("Rui Costa e Eva Reis", dictionary())).isEqualTo("Rui Costa e Eva Reis");
        assertThat(dictionary().recognizeWhole("Rui Costa e Eva Reis")).isEmpty();
        assertThat(dictionary().recognize("Rui Costa e Eva Reis")).containsExactly(RUI);
    }

    @Test
    void withNoTermOrNoDictionaryTheValueIsKeptAsSent() {
        assertThat(TurThesaurusFold.fold(" Eva   Reis ", dictionary())).isEqualTo("Eva Reis");
        assertThat(TurThesaurusFold.fold("Lima, Ana Paula", TurRecognitionDictionary.builder().build()))
                .isEqualTo("Lima, Ana Paula");
        assertThat(TurThesaurusFold.fold("Lima, Ana Paula", null)).isEqualTo("Lima, Ana Paula");
        assertThat(TurThesaurusFold.fold(null, dictionary())).isNull();
    }

    @Test
    void twoTermsSharingTheWholeFormAreNeitherOne() {
        TurRecognizedTerm other = new TurRecognizedTerm("t3", "Rui Costa Neto", List.of("Rui Costa Neto"));
        TurRecognitionDictionary ambiguous = TurRecognitionDictionary.builder()
                .add("Rui Costa", false, false, RUI)
                .add("Rui Costa", false, false, other)
                .build();

        assertThat(TurThesaurusFold.fold("rui costa", ambiguous)).isEqualTo("rui costa");
    }
}

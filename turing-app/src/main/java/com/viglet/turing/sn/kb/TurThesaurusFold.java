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

import java.util.Optional;

import org.apache.commons.lang3.StringUtils;

/**
 * T1461 — one value written as the site Thesaurus's preferred label: the step the
 * entity facets (T1228) and a field with {@code foldByThesaurus} both take, so a
 * name's variants are one facet value.
 *
 * <ol>
 * <li>A value the Thesaurus recognises whole, as exactly one term, is that term's
 * label. A term found inside a longer value is not the value.</li>
 * <li>Otherwise a value with exactly one comma, "Lima, Ana", is tried again as
 * "Ana Lima", the order archive records (Dublin Core, DSpace) write a name in.</li>
 * <li>Still no term: the value as sent, its spaces collapsed.</li>
 * </ol>
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public final class TurThesaurusFold {

    private TurThesaurusFold() {
    }

    /** The value as the Thesaurus names it, else as sent; null stays null. */
    public static String fold(String value, TurRecognitionDictionary dictionary) {
        if (value == null) {
            return null;
        }
        String trimmed = StringUtils.normalizeSpace(value);
        if (dictionary == null || dictionary.isEmpty() || trimmed.isEmpty()) {
            return trimmed;
        }
        return label(trimmed, dictionary)
                .or(() -> uninverted(trimmed).flatMap(name -> label(name, dictionary)))
                .orElse(trimmed);
    }

    private static Optional<String> label(String value, TurRecognitionDictionary dictionary) {
        return dictionary.recognizeWhole(value).map(TurRecognizedTerm::label);
    }

    /** "Lima, Ana" as "Ana Lima"; empty unless the value has exactly one comma with words on both sides. */
    static Optional<String> uninverted(String value) {
        int comma = value.indexOf(',');
        if (comma < 0 || comma != value.lastIndexOf(',')) {
            return Optional.empty();
        }
        String surname = value.substring(0, comma).strip();
        String name = value.substring(comma + 1).strip();
        return surname.isEmpty() || name.isEmpty() ? Optional.empty() : Optional.of(name + " " + surname);
    }
}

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
package com.viglet.turing.searchengine.elasticsearch;

import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.search.HighlightField;
import co.elastic.clients.util.NamedValue;

import com.viglet.turing.commons.se.field.TurSEFieldType;
import com.viglet.turing.commons.sn.field.TurSNFieldName;
import com.viglet.turing.searchengine.TurSEFlags;
import com.viglet.turing.searchengine.result.TurSEHighlightedValues;
import com.viglet.turing.searchengine.spi.TurSESearchField;
import com.viglet.turing.searchengine.spi.TurSESiteSettings;

/**
 * T1485 — highlights an Elasticsearch SN search as Solr and Lucene do: the site's
 * highlighted {@code TEXT} and {@code STRING} fields, marked with its own tags, each value
 * whole ({@code number_of_fragments: 0}, as Solr's {@code hl.fragsize=0}), merged into the
 * result through {@link TurSEHighlightedValues}, so a field stored several times returns
 * its matched values.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
final class TurElasticsearchHighlight {

    private static final Set<TurSEFieldType> HL_FIELD_TYPES = EnumSet.of(TurSEFieldType.TEXT,
            TurSEFieldType.STRING);
    private static final String DEFAULT_PRE = "<em>";
    private static final String DEFAULT_POST = "</em>";

    private TurElasticsearchHighlight() {
    }

    /**
     * The fields to highlight: none when the site or the caller turns highlighting off,
     * else the enabled fields flagged {@code hl} of a type a highlight can mark, never an
     * identifier or a URL (T707).
     */
    static List<TurSESearchField> fields(TurSESiteSettings site, Collection<TurSESearchField> enabled,
            boolean callerEnabled) {
        if (!callerEnabled || site == null || !TurSEFlags.isTrue(site.hl())) {
            return List.of();
        }
        return enabled.stream()
                .filter(field -> TurSEFlags.isTrue(field.hl()))
                .filter(field -> field.type() != null && HL_FIELD_TYPES.contains(field.type()))
                .filter(field -> !TurSNFieldName.isNonHighlightable(field.name()))
                .toList();
    }

    /** Asks the request to highlight {@code fields} whole, in the site's tags. */
    static void apply(SearchRequest.Builder searchBuilder, List<TurSESearchField> fields,
            TurSESiteSettings site) {
        if (fields.isEmpty()) {
            return;
        }
        List<NamedValue<HighlightField>> named = fields.stream()
                .map(field -> NamedValue.of(field.name(), HighlightField.of(h -> h.numberOfFragments(0))))
                .toList();
        String pre = site.hlPre() != null ? site.hlPre() : DEFAULT_PRE;
        String post = site.hlPost() != null ? site.hlPost() : DEFAULT_POST;
        searchBuilder.highlight(h -> h.fields(named).preTags(pre).postTags(post));
    }

    /**
     * A hit's source with each highlighted field in place of its stored value; the source
     * itself when the hit carries no highlight.
     */
    static Map<String, Object> merge(Map<String, Object> source, Map<String, List<String>> highlight,
            List<TurSESearchField> fields) {
        if (highlight == null || highlight.isEmpty() || fields.isEmpty()) {
            return source;
        }
        Map<String, Object> merged = new LinkedHashMap<>(source);
        for (TurSESearchField field : fields) {
            List<String> snippets = highlight.get(field.name());
            if (snippets != null && merged.containsKey(field.name())) {
                merged.put(field.name(),
                        TurSEHighlightedValues.merge(merged.get(field.name()), snippets, field.multiValued()));
            }
        }
        return merged;
    }
}

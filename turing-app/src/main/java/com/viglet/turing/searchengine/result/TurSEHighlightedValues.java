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
package com.viglet.turing.searchengine.result;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * T1483 — puts an engine's highlight into a result field in place of the stored value.
 *
 * <p>A field stored once takes the engine's first snippet, as it always has. A field stored
 * more than once (a document's pages, one value each) returns only the values that matched,
 * each whole and marked, in stored order, at most {@link #MAX_VALUES} of them, as a list:
 * repeating one passage in every value hid which value matched and multiplied the payload.
 *
 * <p>The engines answer a multivalued field in one of two shapes, and both are read here:
 * one snippet per matched value (Lucene's per-value pass, Solr's original highlighter), or
 * one snippet holding every value joined by a one-character separator (a whole-value
 * highlight over the concatenation, which is what Solr's unified highlighter returns for
 * {@code hl.fragsize=0}). Which values matched needs no knowledge of the site's tags: the
 * highlighter only adds markup, so a value matched when its highlighted text differs from
 * the stored one. Snippets that fit neither shape (passages cut from inside a value) are
 * returned as they are, still as a list.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public final class TurSEHighlightedValues {

    /** The most values of one multivalued field a highlighted result carries. */
    public static final int MAX_VALUES = 3;

    private TurSEHighlightedValues() {
    }

    /**
     * The field's value once highlighted.
     *
     * @param stored     the stored value: a scalar, or a collection when the field holds several
     * @param highlights the engine's snippets for the field; {@code null} or empty when none
     * @return the stored value when there is no highlight, the first snippet for a field stored
     *         once, else the list of matched values
     */
    public static Object merge(Object stored, List<String> highlights) {
        return merge(stored, highlights, false);
    }

    /**
     * T1486 — the field's value once highlighted, decided by the field rather than by the
     * document: a field the site declares multivalued answers a list of its matched values on
     * every document, one value stored or many.
     *
     * @param stored      the stored value: a scalar, or a collection when the field holds several
     * @param highlights  the engine's snippets for the field; {@code null} or empty when none
     * @param multiValued whether the site declares the field multivalued
     * @return the stored value when there is no highlight, the first snippet for a field neither
     *         declared multivalued nor stored more than once, else the list of matched values
     */
    public static Object merge(Object stored, List<String> highlights, boolean multiValued) {
        if (highlights == null || highlights.isEmpty()) {
            return stored;
        }
        List<String> values = valuesOf(stored);
        if (!multiValued && values.size() < 2) {
            return highlights.getFirst();
        }
        List<String> matched = perValue(values, highlights);
        if (matched == null && highlights.size() == 1) {
            matched = fromConcatenation(values, highlights.getFirst());
        }
        if (matched == null || matched.isEmpty()) {
            matched = highlights;
        }
        return new ArrayList<>(matched.subList(0, Math.min(MAX_VALUES, matched.size())));
    }

    /** The stored value as a list of strings: a scalar is one value, {@code null} none. */
    private static List<String> valuesOf(Object stored) {
        if (stored instanceof Collection<?> collection) {
            return collection.stream().map(String::valueOf).toList();
        }
        return stored == null ? List.of() : List.of(String.valueOf(stored));
    }

    /**
     * Each snippet is one whole value: map it to the stored value it marks. {@code null} when a
     * snippet's text is no stored value's.
     */
    private static List<String> perValue(List<String> values, List<String> highlights) {
        String[] byValue = new String[values.size()];
        for (String snippet : highlights) {
            String text = plain(snippet);
            int at = -1;
            for (int i = 0; i < values.size(); i++) {
                if (byValue[i] == null && plain(values.get(i)).equals(text)) {
                    at = i;
                    break;
                }
            }
            if (at < 0) {
                return null;
            }
            byValue[at] = snippet;
        }
        List<String> matched = new ArrayList<>();
        for (int i = 0; i < byValue.length; i++) {
            if (byValue[i] != null && !byValue[i].equals(values.get(i))) {
                matched.add(byValue[i]);
            }
        }
        return matched;
    }

    /**
     * One snippet over every value joined by a one-character separator: cut it back at the
     * values' boundaries. A snippet the engine truncated ends inside a value, which is kept if
     * marked. {@code null} when the snippet's text is not the values' concatenation.
     */
    private static List<String> fromConcatenation(List<String> values, String snippet) {
        List<String> matched = new ArrayList<>();
        int p = 0;
        for (int i = 0; i < values.size() && p < snippet.length(); i++) {
            if (i > 0) {
                p = skipTags(snippet, p);
                if (p >= snippet.length()) {
                    break;
                }
                p++; // the separator between two values
            }
            String expected = plain(values.get(i));
            int start = p;
            int consumed = 0;
            while (consumed < expected.length() && p < snippet.length()) {
                int afterTag = tagEnd(snippet, p);
                if (afterTag > p) {
                    p = afterTag;
                    continue;
                }
                if (snippet.charAt(p) != expected.charAt(consumed)) {
                    return null;
                }
                p++;
                consumed++;
            }
            p = skipClosingTags(snippet, p);
            String segment = snippet.substring(start, p);
            boolean whole = consumed == expected.length();
            boolean marked = whole ? !segment.equals(values.get(i)) : !values.get(i).startsWith(segment);
            if (marked) {
                matched.add(segment);
            }
        }
        return matched;
    }

    /** The text without markup: everything between a {@code <} and the next {@code >} dropped. */
    static String plain(String html) {
        StringBuilder text = new StringBuilder(html.length());
        int p = 0;
        while (p < html.length()) {
            int afterTag = tagEnd(html, p);
            if (afterTag > p) {
                p = afterTag;
            } else {
                text.append(html.charAt(p++));
            }
        }
        return text.toString();
    }

    /** Where the tag starting at {@code p} ends, or {@code p} when none starts there. */
    private static int tagEnd(String s, int p) {
        if (s.charAt(p) != '<') {
            return p;
        }
        int close = s.indexOf('>', p);
        return close < 0 ? p : close + 1;
    }

    private static int skipTags(String s, int p) {
        while (p < s.length()) {
            int afterTag = tagEnd(s, p);
            if (afterTag == p) {
                return p;
            }
            p = afterTag;
        }
        return p;
    }

    /** A closing tag right after a value's last character belongs to that value. */
    private static int skipClosingTags(String s, int p) {
        while (p + 1 < s.length() && s.charAt(p + 1) == '/') {
            int afterTag = tagEnd(s, p);
            if (afterTag == p) {
                return p;
            }
            p = afterTag;
        }
        return p;
    }
}

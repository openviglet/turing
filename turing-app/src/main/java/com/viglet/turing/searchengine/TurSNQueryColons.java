/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.searchengine;

import java.util.Collection;
import java.util.function.IntPredicate;

/**
 * T1488 — the colons of a visitor's query that name no field. A title such as
 * {@code Name: Subtitle} holds a colon that Lucene's query parser reads as
 * {@code field:value}, so the search asks a field called {@code Name} that does
 * not exist and finds nothing. Solr's edismax already reads {@code name:} as text
 * when {@code name} is not a field, and this is that rule, for every engine: a
 * colon is syntax only when the word before it is one of the site's fields.
 *
 * <p>A colon inside a quoted phrase, an escaped one, and one with no word before it
 * ({@code *:*}) are left as they are. The word before a colon may stand apart from
 * it ({@code Name : Subtitle}), as Lucene's parser reads it.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public final class TurSNQueryColons {

    private TurSNQueryColons() {
        throw new IllegalStateException("Semantic Navigation query colons utility class");
    }

    /**
     * {@code query} with a backslash before each colon that names no field in
     * {@code fields}, so Lucene's query parser reads it as text.
     */
    public static String escapeTextColons(String query, Collection<String> fields) {
        return rewrite(query, fields, "\\:");
    }

    /**
     * {@code query} with each colon that names no field in {@code fields} turned
     * into a space: the words a check on the query's syntax should see.
     */
    public static String withoutTextColons(String query, Collection<String> fields) {
        return rewrite(query, fields, " ");
    }

    private static String rewrite(String query, Collection<String> fields, String replacement) {
        if (query == null || query.indexOf(':') < 0) {
            return query;
        }
        StringBuilder out = new StringBuilder(query.length() + 4);
        boolean quoted = false;
        for (int i = 0; i < query.length(); i++) {
            char c = query.charAt(i);
            boolean escaped = i > 0 && query.charAt(i - 1) == '\\';
            if (c == '"' && !escaped) {
                quoted = !quoted;
            }
            if (c == ':' && !quoted && !escaped && isTextColon(query, i, fields)) {
                out.append(replacement);
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static boolean isTextColon(String query, int colon, Collection<String> fields) {
        int end = colon;
        while (end > 0 && Character.isWhitespace(query.charAt(end - 1))) {
            end--;
        }
        int start = back(query, end, ch -> Character.isLetterOrDigit(ch) || ch == '_' || ch == '.');
        if (start == end) {
            return false;
        }
        return fields == null || !fields.contains(query.substring(start, end));
    }

    private static int back(String query, int end, IntPredicate wordChar) {
        int start = end;
        while (start > 0 && wordChar.test(query.charAt(start - 1))) {
            start--;
        }
        return start;
    }
}

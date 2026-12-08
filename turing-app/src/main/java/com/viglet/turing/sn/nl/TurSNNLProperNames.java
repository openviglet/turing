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

package com.viglet.turing.sn.nl;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * T1439 — the proper names a request spells: runs of two or more capitalised words,
 * a short connector ("de", "do", "of") allowed between them, as in "Centro Cultural"
 * or "Museu de Arte". A word inside such a run is part of a name, so it is never read
 * as a facet value on its own: "o Centro Cultural" names a place, not the event type
 * {@code Cultural}. The whole run can still be a value, which the longest match decides.
 *
 * <p>Capitals carry the signal only when the request also has words in lower case. A
 * request typed in capitals, or with every word capitalised, says nothing about names,
 * so it has none.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
final class TurSNNLProperNames {

    /** The short words a name keeps in lower case between its capitalised ones. */
    private static final Set<String> CONNECTORS = Set.of("de", "da", "do", "das", "dos", "e", "del", "la", "le",
            "di", "du", "des", "van", "von", "of", "the", "and", "y");

    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{N}'’-]*");

    /** A name's span in the request: {@code [start, end)}. */
    record Run(int start, int end) {
    }

    private record Token(String text, int start, int end) {
        boolean capitalised() {
            return Character.isUpperCase(text.codePointAt(0));
        }

        boolean connector() {
            return CONNECTORS.contains(text.toLowerCase(Locale.ROOT));
        }
    }

    private TurSNNLProperNames() {
    }

    /** The names {@code text} spells, in order. */
    static List<Run> runs(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        List<Token> tokens = new ArrayList<>();
        Matcher matcher = WORD.matcher(text);
        while (matcher.find()) {
            tokens.add(new Token(matcher.group(), matcher.start(), matcher.end()));
        }
        boolean someLower = tokens.stream()
                .anyMatch(token -> !token.capitalised() && !token.connector()
                        && Character.isLetter(token.text().codePointAt(0)));
        if (!someLower) {
            return List.of();
        }
        List<Run> runs = new ArrayList<>();
        int i = 0;
        while (i < tokens.size()) {
            if (!tokens.get(i).capitalised()) {
                i++;
                continue;
            }
            int last = i;
            int capitals = 1;
            int next = i + 1;
            while (next < tokens.size()) {
                int after = next;
                while (after < tokens.size() && tokens.get(after).connector() && !tokens.get(after).capitalised()) {
                    after++;
                }
                if (after < tokens.size() && tokens.get(after).capitalised()) {
                    last = after;
                    capitals++;
                    next = after + 1;
                } else {
                    break;
                }
            }
            if (capitals > 1) {
                runs.add(new Run(tokens.get(i).start(), tokens.get(last).end()));
            }
            i = last + 1;
        }
        return runs;
    }

    /**
     * Whether {@code [start, end)} lies inside a name of {@code text} that is longer
     * than it: a word that is part of a name, never the whole name.
     */
    static boolean insideName(String text, int start, int end) {
        return runs(text).stream()
                .anyMatch(run -> run.start() <= start && end <= run.end() && (run.end() - run.start()) > (end - start));
    }

    /**
     * Whether the words {@code spelled}, everywhere {@code text} spells them, lie
     * inside a longer name of it. Said once outside a name, they are the words.
     */
    static boolean insideName(String text, String spelled) {
        if (text == null || spelled == null || spelled.isBlank()) {
            return false;
        }
        int at = text.indexOf(spelled);
        boolean found = false;
        while (at >= 0) {
            if (!insideName(text, at, at + spelled.length())) {
                return false;
            }
            found = true;
            at = text.indexOf(spelled, at + 1);
        }
        return found;
    }
}

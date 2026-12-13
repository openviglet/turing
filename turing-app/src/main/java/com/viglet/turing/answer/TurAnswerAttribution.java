/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.answer;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.ai.document.Document;

import com.viglet.turing.rag.TurRagSource;
import com.viglet.turing.rag.citation.TurChatCitation;

/**
 * T1431 — the citations of a grounded answer whose text names no source. The
 * answer is asked to cite each passage by its {@code [n]} (T1301), and now and then
 * the model leaves every marker out, so the answer reaches the visitor with no cited
 * source. Asking again is not possible, since the tokens have already been sent, and
 * listing every retrieved source puts unrelated documents under the answer (T1261).
 * So one call reads the finished answer and the numbered passages it was written
 * from and names the passages that support it; those sources become the turn's
 * citations, each marked {@link #LOCATION_TYPE} so a client and the trace can tell
 * them from the ones the text names.
 *
 * <p>This class holds the pure half: the marker test, the prompt, the reply parser
 * and the projection onto {@link TurChatCitation}. The call is made by
 * {@link TurSNGenAi}, which records its cost under its own stage.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public final class TurAnswerAttribution {

    /** The {@link TurChatCitation#locationType()} of a citation this class attributed. */
    public static final String LOCATION_TYPE = "attributed";

    /** The most passages the attribution call reads. */
    static final int MAX_PASSAGES = 20;

    /** The most of one passage the attribution call reads. */
    static final int PASSAGE_CHARS = 1500;

    /** A {@code [n]} or {@code [n, m]} marker, as the plugin and the SDK read them. */
    private static final Pattern MARKER = Pattern.compile("\\[\\d{1,4}(?:\\s*,\\s*\\d{1,4})*\\]");

    private static final Pattern NUMBER = Pattern.compile("\\d{1,4}");

    private TurAnswerAttribution() {
        // stateless helpers
    }

    /** Whether {@code text} names a source by a {@code [n]} marker. */
    public static boolean hasMarker(String text) {
        return text != null && MARKER.matcher(text).find();
    }

    /**
     * The attribution prompt: the question, the answer and the passages it was
     * written from, each after the number the {@code sources} event gives its document.
     */
    static String prompt(String question, String answer, List<Document> documents) {
        List<String> labelled = TurSNGenAi.Pinned.labelled(documents);
        StringBuilder passages = new StringBuilder();
        for (int i = 0; i < Math.min(labelled.size(), MAX_PASSAGES); i++) {
            String passage = labelled.get(i).strip().replaceAll("\\s+", " ");
            passages.append(passage.length() > PASSAGE_CHARS
                    ? passage.substring(0, PASSAGE_CHARS) + "…" : passage).append('\n');
        }
        return """
                The ANSWER below was written from the numbered PASSAGES, but it names none of them.
                Which passages support what the ANSWER says? Each passage starts with its number in \
                square brackets.
                Reply on the first line with those numbers only, separated by commas, for example: 2, 5
                Reply NONE if no passage supports the ANSWER.

                QUESTION: %s

                ANSWER: %s

                PASSAGES:
                %s""".formatted(question, answer, passages);
    }

    /**
     * The passage numbers the reply's first non-blank line names, each once, in
     * order, keeping only {@code 1..max}; empty for a blank reply, NONE, or no number.
     */
    static List<Integer> parseNumbers(String raw, int max) {
        if (raw == null || raw.isBlank() || max < 1) {
            return List.of();
        }
        String firstLine = raw.strip().split("\\R", 2)[0].strip();
        if (firstLine.toUpperCase(Locale.ROOT).startsWith("NONE")) {
            return List.of();
        }
        Set<Integer> numbers = new LinkedHashSet<>();
        Matcher matcher = NUMBER.matcher(firstLine);
        while (matcher.find()) {
            int number = Integer.parseInt(matcher.group());
            if (number >= 1 && number <= max) {
                numbers.add(number);
            }
        }
        return List.copyOf(numbers);
    }

    /**
     * The citations for {@code numbers}, each naming the n-th of {@code sources} (the
     * documents as the {@code sources} event lists them, counted from 1).
     */
    static List<TurChatCitation> citations(List<Integer> numbers, List<TurRagSource> sources) {
        List<TurChatCitation> citations = new ArrayList<>(numbers.size());
        for (int number : numbers) {
            if (number < 1 || number > sources.size()) {
                continue;
            }
            TurRagSource source = sources.get(number - 1);
            citations.add(new TurChatCitation(number - 1, source.sourceId(), source.title(), source.url(),
                    null, null, null, LOCATION_TYPE, null, null));
        }
        return List.copyOf(citations);
    }

    /** The documents as the {@code sources} event lists them: one per document, in first-seen order. */
    static List<TurRagSource> sources(List<Document> documents) {
        // T1479 — keyed as Pinned.labelled numbers them: by the work's fold key first.
        return TurRagSource.dedupeDocuments(documents);
    }
}

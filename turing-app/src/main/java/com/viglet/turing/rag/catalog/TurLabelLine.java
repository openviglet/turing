/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.rag.catalog;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the {@code LABEL: text} lines a prompt asks a model to answer in
 * ({@code SUMMARY:}, {@code STEP:}, {@code SECTION:}, {@code GAP:}), whatever
 * Markdown the model wraps the label in: a list bullet or number, a heading
 * ({@code ## STEP:}), bold or italics on the label alone ({@code **STEP**:}) or
 * across the colon ({@code **STEP:**}), backticks, and any case. A model asked to
 * write its content in Portuguese bolds or decorates the labels often enough that
 * reading only the bare label failed every plan on a pt_BR site (T1422).
 *
 * <p>The label itself is matched as written: a translated label ({@code PASSO:}) is
 * not read, because a table per language stops at the languages someone wrote it
 * for. The prompts say the labels stay in English instead.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public final class TurLabelLine {

    private static final Map<String, Pattern> PATTERNS = new ConcurrentHashMap<>();

    private TurLabelLine() {
    }

    /**
     * The text after {@code label} when {@code line} is that label's line, stripped of
     * the Markdown around it; {@code null} when it is not. An empty string is a label
     * line with nothing after it.
     */
    public static String after(String line, String label) {
        if (line == null || label == null || label.isEmpty()) {
            return null;
        }
        Matcher matcher = PATTERNS.computeIfAbsent(label, TurLabelLine::compile).matcher(line);
        return matcher.matches() ? matcher.group(1).strip() : null;
    }

    /** Whether {@code line} is the line of {@code label}. */
    public static boolean is(String line, String label) {
        return after(line, label) != null;
    }

    /** A model's reply cut to {@code max} characters, for a log line. */
    public static String excerpt(String raw, int max) {
        if (raw == null) {
            return "<no reply>";
        }
        String flat = raw.replaceAll("\\s+", " ").strip();
        return flat.length() > max ? flat.substring(0, max) + "…" : flat;
    }

    private static Pattern compile(String label) {
        String wrap = "[*_`]*";
        return Pattern.compile("^\\s*(?:#{1,6}\\s*)?(?:(?:[-•+]|\\*(?![*])|\\d+[.)])\\s*)?" + wrap + "\\s*"
                + Pattern.quote(label) + "\\s*" + wrap + "\\s*:\\s*" + wrap + "\\s*(.*?)\\s*" + wrap + "\\s*$",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }
}

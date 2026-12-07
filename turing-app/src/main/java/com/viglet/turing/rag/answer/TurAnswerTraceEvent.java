/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.rag.answer;

/**
 * T833 / §LXII.2 + T839 / §LXII.8 — payload of the answer stream's {@code trace}
 * SSE event: the auditable "why this answer" provenance. It reports what the answer
 * engine did — how many sources grounded the answer, how long the answer ran, the
 * knowledge-base mode, and the rerank strategy (when reranking was on) — the
 * signals the {@code TuringAnswerProvenance} panel surfaces, alongside the
 * per-citation {@code rankingExplanation} already carried on the {@code citations}
 * event. T843 (§LXII.12) will fold in the live tool-call timeline.
 *
 * @param sourceCount    number of distinct sources that grounded the answer
 * @param answerLength   character length of the synthesized answer text
 * @param kbMode         the site's {@code TurSNKnowledgeBaseMode} (VECTOR /
 *                       VECTORLESS_STRUCTURED / HYBRID), or {@code null}
 * @param rerankStrategy the rerank strategy applied before synthesis, or
 *                       {@code null} when reranking was off
 * @param rerankEnabled  whether the SN RAG reranker ran for this answer
 * @param cited          T1265 — whether the {@code citations} event lists the answer's own
 *                       sources ({@code true}: named by its {@code [n]} markers or, since
 *                       T1431, attributed after it ended) or, the answer naming none, the
 *                       retrieved sources it fell back to ({@code false})
 * @param retrieval      T1370 — what each retrieval pass returned, or {@code null} when
 *                       the stream did not report it
 * @param citedBy        T1431 — how the citations were found: {@value #CITED_BY_MARKERS},
 *                       {@value #CITED_BY_ATTRIBUTION} (the text named none, and a call
 *                       after it named the sources that support it) or
 *                       {@value #CITED_BY_NONE} (the fallback)
 *
 * @author Alexandre Oliveira
 * @since 2026.3.4
 */
public record TurAnswerTraceEvent(
        int sourceCount,
        int answerLength,
        String kbMode,
        String rerankStrategy,
        boolean rerankEnabled,
        boolean cited,
        TurAnswerRetrieval retrieval,
        String citedBy) {

    /** T1431 — the answer's own {@code [n]} markers name its citations. */
    public static final String CITED_BY_MARKERS = "markers";
    /** T1431 — the answer named none; its citations were attributed after it ended. */
    public static final String CITED_BY_ATTRIBUTION = "attributed";
    /** T1431 — the answer named none and none was attributed: the citations are the fallback. */
    public static final String CITED_BY_NONE = "none";

    /** A trace for an answer whose citations its markers name. */
    public TurAnswerTraceEvent(int sourceCount, int answerLength, String kbMode,
            String rerankStrategy, boolean rerankEnabled) {
        this(sourceCount, answerLength, kbMode, rerankStrategy, rerankEnabled, true, null);
    }

    /** The trace before T1370's retrieval counts. */
    public TurAnswerTraceEvent(int sourceCount, int answerLength, String kbMode,
            String rerankStrategy, boolean rerankEnabled, boolean cited) {
        this(sourceCount, answerLength, kbMode, rerankStrategy, rerankEnabled, cited, null);
    }

    /** The trace before T1431's {@code citedBy}, derived from {@code cited}. */
    public TurAnswerTraceEvent(int sourceCount, int answerLength, String kbMode,
            String rerankStrategy, boolean rerankEnabled, boolean cited, TurAnswerRetrieval retrieval) {
        this(sourceCount, answerLength, kbMode, rerankStrategy, rerankEnabled, cited, retrieval,
                cited ? CITED_BY_MARKERS : CITED_BY_NONE);
    }
}

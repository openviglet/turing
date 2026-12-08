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
 * T1370 — what each retrieval pass of one answer returned, carried on the answer
 * stream's {@code trace} event. An answer with no sources says which pass came back
 * empty: the vector search, the site's lexical search, the lexical documents' chunks,
 * or the STRICT_RAG judge that refused what was retrieved.
 *
 * @param vectorDocuments  distinct documents the vector pass returned
 * @param lexicalHits      document ids the site's lexical search returned, or
 *                         {@code -1} when it did not run (the site has no lexical
 *                         search, or the turn has no locale); since T1411 it runs on
 *                         every turn, not only on a thin vector pass
 * @param lexicalDocuments distinct lexical documents whose chunks the vector store
 *                         returned, or {@code -1} when it did not run
 * @param documents        distinct documents the answer was grounded on, after the
 *                         period, rerank and pinned-document steps
 * @param answerable       the STRICT_RAG judge's verdict, or {@code null} when it did
 *                         not run
 * @param declinedBy       T1403 — the gate that declined the turn before generation,
 *                         {@link #NO_DOCUMENTS} or {@link #STRICT_RAG_JUDGE}; {@code null}
 *                         when the turn was answered
 * @param judgedDocuments  T1411 — the documents whose chunks the STRICT_RAG judge read,
 *                         in the order it read them; {@code null} when it did not run
 * @param spotlit          T1445 — the documents the site's spotlights pinned for the
 *                         question that lead the grounding documents, in that order;
 *                         {@code null} when the site's chat does not honour spotlights
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public record TurAnswerRetrieval(
        int vectorDocuments,
        int lexicalHits,
        int lexicalDocuments,
        int documents,
        Boolean answerable,
        String declinedBy,
        java.util.List<String> judgedDocuments,
        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
        java.util.List<String> spotlit) {

    /** The counts before T1445's {@code spotlit}: a site whose chat reads no spotlights. */
    public TurAnswerRetrieval(int vectorDocuments, int lexicalHits, int lexicalDocuments, int documents,
            Boolean answerable, String declinedBy, java.util.List<String> judgedDocuments) {
        this(vectorDocuments, lexicalHits, lexicalDocuments, documents, answerable, declinedBy, judgedDocuments,
                null);
    }

    /** The counts before T1411's {@code judgedDocuments}. */
    public TurAnswerRetrieval(int vectorDocuments, int lexicalHits, int lexicalDocuments, int documents,
            Boolean answerable, String declinedBy) {
        this(vectorDocuments, lexicalHits, lexicalDocuments, documents, answerable, declinedBy, null);
    }

    /** T1403 — nothing passed the relevance gate, so there was nothing to ground on. */
    public static final String NO_DOCUMENTS = "no-documents";

    /** T1403 — the STRICT_RAG judge read the retrieved content and said it does not answer. */
    public static final String STRICT_RAG_JUDGE = "strict-rag-judge";

    /** The counts before T1403's {@code declinedBy}. */
    public TurAnswerRetrieval(int vectorDocuments, int lexicalHits, int lexicalDocuments, int documents,
            Boolean answerable) {
        this(vectorDocuments, lexicalHits, lexicalDocuments, documents, answerable, null);
    }
}

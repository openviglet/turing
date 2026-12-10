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

package com.viglet.turing.sn.manifest;

import com.viglet.turing.sn.persistence.model.genai.TurSNKnowledgeBaseMode;

/**
 * The GenAI binding an SN manifest declares for its site (T1116). Declaring it
 * at all is what turns the site's GenAI on: the binding is created if the site
 * has none.
 *
 * @param agentId           the AI agent the site answers through;
 *                          {@code "default"} binds no agent of its own, so the
 *                          global Default AI Agent answers (T622). Omitted
 *                          ({@code null} or blank) keeps whichever agent the live
 *                          binding has, and creates a binding on the Default AI
 *                          Agent only when the site has none (T1146; before it,
 *                          an omitted id rebound the site like {@code "default"})
 * @param knowledgeBaseMode how the site retrieves; {@code null} keeps the live
 *                          mode, or {@code VECTOR} on a new binding
 * @param entityExtraction  (T1228) whether indexing finds the people, organisations
 *                          and places each document names into the entity facets;
 *                          {@code null} keeps the live setting, off on a new binding
 * @param duplicateClustering (T1453) whether a hybrid search attaches to each result its
 *                          cluster of near-identical documents; {@code null} keeps the
 *                          live setting, off on a new binding
 * @param hybridCandidateWindow (T1454) how many lexical results a hybrid search
 *                          reorders before the requested page is cut, 0 to
 *                          {@value #MAX_HYBRID_CANDIDATE_WINDOW}; {@code null} keeps
 *                          the live setting, 0 (the page only) on a new binding
 *
 * @author Alexandre Oliveira
 * @since 2026.3.6
 */
public record TurSNManifestGenAi(String agentId, TurSNKnowledgeBaseMode knowledgeBaseMode,
        Boolean entityExtraction, Boolean duplicateClustering, Integer hybridCandidateWindow) {

    /** The largest {@link #hybridCandidateWindow} a site can declare. */
    public static final int MAX_HYBRID_CANDIDATE_WINDOW = 1000;

    public TurSNManifestGenAi {
        if (hybridCandidateWindow != null
                && (hybridCandidateWindow < 0 || hybridCandidateWindow > MAX_HYBRID_CANDIDATE_WINDOW)) {
            throw new IllegalArgumentException("genAi.hybridCandidateWindow must be between 0 and "
                    + MAX_HYBRID_CANDIDATE_WINDOW + ", was " + hybridCandidateWindow);
        }
    }

    /** The binding as it was before {@link #hybridCandidateWindow}, kept for existing callers. */
    public TurSNManifestGenAi(String agentId, TurSNKnowledgeBaseMode knowledgeBaseMode,
            Boolean entityExtraction, Boolean duplicateClustering) {
        this(agentId, knowledgeBaseMode, entityExtraction, duplicateClustering, null);
    }

    /** The binding as it was before {@link #duplicateClustering}, kept for existing callers. */
    public TurSNManifestGenAi(String agentId, TurSNKnowledgeBaseMode knowledgeBaseMode,
            Boolean entityExtraction) {
        this(agentId, knowledgeBaseMode, entityExtraction, null);
    }

    /** The binding as it was before {@link #entityExtraction}, kept for existing callers. */
    public TurSNManifestGenAi(String agentId, TurSNKnowledgeBaseMode knowledgeBaseMode) {
        this(agentId, knowledgeBaseMode, null);
    }

    /** The {@link #agentId} that means "the global Default AI Agent". */
    public static final String DEFAULT_AGENT = "default";

    /**
     * Whether the block names no agent at all, so a live binding keeps its
     * agent (T1146).
     */
    public boolean keepsLiveAgent() {
        return agentId == null || agentId.isBlank();
    }

    /** The agent the site binds as its own, or {@code null} for the Default AI Agent. */
    public String ownAgentId() {
        return agentId == null || agentId.isBlank() || DEFAULT_AGENT.equalsIgnoreCase(agentId.trim())
                ? null
                : agentId.trim();
    }
}

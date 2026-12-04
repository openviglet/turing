/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.agent.flow;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.viglet.turing.agent.persistence.dto.TurChatFlowLintIssueDto;
import com.viglet.turing.persona.authoring.AiAuthoringRequest;
import com.viglet.turing.persona.authoring.AiAuthoringResponse;
import com.viglet.turing.persona.authoring.chatflow.ChatFlowAuthoringSkill;
import com.viglet.turing.persona.authoring.chatflow.ChatFlowEdgeGeneration;
import com.viglet.turing.persona.authoring.chatflow.ChatFlowGeneration;
import com.viglet.turing.persona.authoring.chatflow.ChatFlowNodeGeneration;

import lombok.extern.slf4j.Slf4j;

/**
 * Chat Flow Vibe Coding turn with a lint gate (T1406). Runs the authoring skill's create or
 * revise turn, reads the draft as the graph the engine would run, and lints it with
 * {@link TurChatFlowLinterService#lintDraft}. When the draft has an error (no single Start or
 * End, a condition without its yes/no pair, a switch option with no edge, an empty branch),
 * the findings go back to the model for one repair turn. The repaired draft is returned as it
 * comes, faults included: the editor's own linter shows what is left once it is saved.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
@Slf4j
@Service
public class TurChatFlowDraftService {

    private static final String ERROR = "ERROR";
    private static final tools.jackson.databind.ObjectMapper GRAPH_MAPPER =
            new tools.jackson.databind.ObjectMapper();

    private final ChatFlowAuthoringSkill authoringSkill;
    private final TurChatFlowLinterService linterService;

    public TurChatFlowDraftService(ChatFlowAuthoringSkill authoringSkill,
            TurChatFlowLinterService linterService) {
        this.authoringSkill = authoringSkill;
        this.linterService = linterService;
    }

    /** One authoring turn: draft, lint, and at most one repair. */
    public AiAuthoringResponse<ChatFlowGeneration> chat(AiAuthoringRequest<ChatFlowGeneration> request) {
        AiAuthoringResponse<ChatFlowGeneration> draft = ChatFlowAuthoringSkill.isFirstTurn(request)
                ? authoringSkill.create(request)
                : authoringSkill.revise(request);
        if (draft == null || draft.state() == null) {
            return draft;
        }
        List<String> findings = errors(draft.state());
        if (findings.isEmpty()) {
            return draft;
        }
        log.info("[ChatFlowDraft] Draft has {} lint error(s); asking for one repair turn", findings.size());
        AiAuthoringResponse<ChatFlowGeneration> repaired = authoringSkill.repair(request, draft, findings);
        if (repaired == null || repaired.state() == null) {
            return draft;
        }
        String message = repaired.message() == null || repaired.message().isBlank()
                ? draft.message()
                : repaired.message();
        return new AiAuthoringResponse<>(message, repaired.state());
    }

    /** The draft's lint errors, one line each, worded for the model. */
    List<String> errors(ChatFlowGeneration draft) {
        List<String> out = new ArrayList<>();
        for (TurChatFlowLintIssueDto issue : linterService.lintDraft(toGraph(draft))) {
            if (ERROR.equals(issue.severity())) {
                out.add(issue.message() + ". " + issue.hint());
            }
        }
        return out;
    }

    /**
     * The draft as the graph the engine reads: each node's fields go under {@code data}, as the
     * editor saves them.
     */
    static ChatFlowGraph toGraph(ChatFlowGeneration draft) {
        List<Map<String, Object>> nodes = new ArrayList<>();
        for (ChatFlowNodeGeneration n : draft.nodes() == null ? List.<ChatFlowNodeGeneration>of() : draft.nodes()) {
            if (n == null) continue;
            Map<String, Object> data = new LinkedHashMap<>();
            putIfPresent(data, "label", n.label());
            putIfPresent(data, "type", n.type());
            putIfPresent(data, "aiInstruction", n.aiInstruction());
            putIfPresent(data, "outputVariable", n.outputVariable());
            putIfPresent(data, "validationRule", n.validationRule());
            putIfPresent(data, "conditionExpression", n.conditionExpression());
            putIfPresent(data, "toolSource", n.toolSource());
            putIfPresent(data, "functionName", n.functionName());
            putIfPresent(data, "mcpServerId", n.mcpServerId());
            putIfPresent(data, "switchVariable", n.switchVariable());
            if (n.switchOptions() != null) {
                List<Map<String, Object>> options = new ArrayList<>();
                for (ChatFlowNodeGeneration.Option option : n.switchOptions()) {
                    if (option == null) continue;
                    Map<String, Object> o = new LinkedHashMap<>();
                    putIfPresent(o, "id", option.id());
                    putIfPresent(o, "label", option.label());
                    options.add(o);
                }
                data.put("switchOptions", options);
            }
            Map<String, Object> node = new LinkedHashMap<>();
            putIfPresent(node, "id", n.id());
            putIfPresent(node, "type", n.type());
            node.put("data", data);
            nodes.add(node);
        }
        List<Map<String, Object>> edges = new ArrayList<>();
        int i = 0;
        for (ChatFlowEdgeGeneration e : draft.edges() == null ? List.<ChatFlowEdgeGeneration>of() : draft.edges()) {
            if (e == null) continue;
            Map<String, Object> edge = new LinkedHashMap<>();
            edge.put("id", "e-" + e.source() + "-" + e.target() + "-" + i++);
            putIfPresent(edge, "source", e.source());
            putIfPresent(edge, "target", e.target());
            putIfPresent(edge, "sourceHandle", e.sourceHandle());
            putIfPresent(edge, "label", e.label());
            edges.add(edge);
        }
        return GRAPH_MAPPER.convertValue(Map.of("nodes", nodes, "edges", edges), ChatFlowGraph.class);
    }

    private static void putIfPresent(Map<String, Object> map, String key, String value) {
        if (value != null && !value.isBlank()) {
            map.put(key, value);
        }
    }
}

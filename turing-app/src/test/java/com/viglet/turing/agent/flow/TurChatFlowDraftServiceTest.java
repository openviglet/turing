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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.viglet.turing.agent.persistence.dto.TurChatFlowLintIssueDto;
import com.viglet.turing.persona.authoring.AiAuthoringMessage;
import com.viglet.turing.persona.authoring.AiAuthoringRequest;
import com.viglet.turing.persona.authoring.AiAuthoringResponse;
import com.viglet.turing.persona.authoring.chatflow.ChatFlowAuthoringSkill;
import com.viglet.turing.persona.authoring.chatflow.ChatFlowEdgeGeneration;
import com.viglet.turing.persona.authoring.chatflow.ChatFlowGeneration;
import com.viglet.turing.persona.authoring.chatflow.ChatFlowNodeGeneration;

/**
 * T1406: a Vibe Coding draft is linted as the graph the engine runs, and one that cannot run
 * gets one repair turn with the findings.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurChatFlowDraftServiceTest {

    private final TurChatFlowLinterService linter = new TurChatFlowLinterService(null, null, null, null);
    private final ChatFlowAuthoringSkill skill = mock(ChatFlowAuthoringSkill.class);
    private final TurChatFlowDraftService service = new TurChatFlowDraftService(skill, linter);

    private static ChatFlowNodeGeneration node(String id, String type) {
        return new ChatFlowNodeGeneration(id, type, id.toUpperCase(), null, null, null, null, null, null, null);
    }

    private static ChatFlowNodeGeneration question(String id, String variable) {
        return new ChatFlowNodeGeneration(id, "aiQuestion", id, "Ask it.", variable, null, null, null, null, null);
    }

    private static ChatFlowEdgeGeneration edge(String source, String target, String handle) {
        return new ChatFlowEdgeGeneration(source, target, handle, null);
    }

    private static ChatFlowGeneration flow(List<ChatFlowNodeGeneration> nodes, List<ChatFlowEdgeGeneration> edges) {
        return new ChatFlowGeneration("Where do I start", null, "LLM_JUDGE", null, "ALWAYS", 1, nodes, edges);
    }

    /** The runnable shape: a switch on the goal with content on every branch and one end. */
    private static ChatFlowGeneration runnableSwitchFlow() {
        ChatFlowNodeGeneration route = new ChatFlowNodeGeneration("route-goal", "switch", "ROUTE", null, null,
                null, null, null, null, null, "goal",
                List.of(new ChatFlowNodeGeneration.Option("study", "study"),
                        new ChatFlowNodeGeneration.Option("work", "work")));
        return flow(
                List.of(node("start", "start"), question("ask-goal", "goal"), route,
                        question("guide-study", null), question("guide-work", null),
                        question("guide-other", null), node("end", "end")),
                List.of(edge("start", "ask-goal", null), edge("ask-goal", "route-goal", null),
                        edge("route-goal", "guide-study", "study"), edge("route-goal", "guide-work", "work"),
                        edge("route-goal", "guide-other", null), edge("guide-study", "end", null),
                        edge("guide-work", "end", null), edge("guide-other", "end", null)));
    }

    /** What the FI163 draft looked like: prose conditions without handles, many ends, no content. */
    private static ChatFlowGeneration brokenDraft() {
        List<ChatFlowNodeGeneration> nodes = new ArrayList<>(List.of(node("start", "start"),
                question("ask-goal", "goal")));
        List<ChatFlowEdgeGeneration> edges = new ArrayList<>(List.of(edge("start", "ask-goal", null)));
        for (String goal : List.of("study", "work")) {
            nodes.add(new ChatFlowNodeGeneration("is-" + goal, "condition", goal, null, null, null,
                    "objetivo é " + goal, null, null, null));
            nodes.add(node("end-" + goal, "end"));
            edges.add(edge("ask-goal", "is-" + goal, null));
            edges.add(edge("is-" + goal, "end-" + goal, null));
        }
        return flow(nodes, edges);
    }

    private static List<String> codes(List<TurChatFlowLintIssueDto> issues) {
        return issues.stream().map(TurChatFlowLintIssueDto::code).toList();
    }

    @Test
    void aSwitchWithContentOnEveryBranchAndOneEndHasNoError() {
        assertThat(service.errors(runnableSwitchFlow())).isEmpty();
    }

    @Test
    void theSwitchFieldsReachTheGraphTheEngineRuns() {
        ChatFlowNode route = TurChatFlowDraftService.toGraph(runnableSwitchFlow()).nodeById("route-goal").orElseThrow();

        assertThat(route.type()).isEqualTo("switch");
        assertThat(route.switchVariable()).isEqualTo("goal");
        assertThat(route.switchOptions()).extracting(ChatFlowNode.SwitchOption::id).containsExactly("study", "work");
    }

    @Test
    void aDraftWithManyEndsAndBranchesWithoutHandlesOrContentIsFlagged() {
        List<TurChatFlowLintIssueDto> issues = linter.lintDraft(TurChatFlowDraftService.toGraph(brokenDraft()));

        assertThat(codes(issues)).contains("end_count", "condition_branches", "empty_branch");
    }

    @Test
    void noStartAndASwitchOptionWithoutAnEdgeAreFlagged() {
        ChatFlowNodeGeneration route = new ChatFlowNodeGeneration("route", "switch", "ROUTE", null, null, null,
                null, null, null, null, "goal", List.of(new ChatFlowNodeGeneration.Option("study", "study")));
        ChatFlowGeneration draft = flow(List.of(route, question("guide", null), node("end", "end")),
                List.of(edge("route", "guide", null), edge("guide", "end", null)));

        assertThat(codes(linter.lintDraft(TurChatFlowDraftService.toGraph(draft))))
                .contains("start_count", "switch_options");
    }

    @Test
    void aCleanDraftIsReturnedWithoutARepairTurn() {
        AiAuthoringRequest<ChatFlowGeneration> request = new AiAuthoringRequest<>(
                List.of(new AiAuthoringMessage("user", "a flow for people who do not know where to start")), null);
        AiAuthoringResponse<ChatFlowGeneration> draft = new AiAuthoringResponse<>("Built it.", runnableSwitchFlow());
        when(skill.create(request)).thenReturn(draft);

        assertThat(service.chat(request)).isSameAs(draft);
        verify(skill, never()).repair(any(), any(), anyList());
    }

    @Test
    @SuppressWarnings("unchecked")
    void aDraftThatCannotRunGetsOneRepairTurnWithTheFindings() {
        AiAuthoringRequest<ChatFlowGeneration> request = new AiAuthoringRequest<>(
                List.of(new AiAuthoringMessage("user", "a flow for people who do not know where to start")), null);
        AiAuthoringResponse<ChatFlowGeneration> draft = new AiAuthoringResponse<>("Built it.", brokenDraft());
        AiAuthoringResponse<ChatFlowGeneration> repaired = new AiAuthoringResponse<>("Fixed.", runnableSwitchFlow());
        when(skill.create(request)).thenReturn(draft);
        when(skill.repair(any(), any(), anyList())).thenReturn(repaired);

        AiAuthoringResponse<ChatFlowGeneration> result = service.chat(request);

        assertThat(result.state()).isSameAs(repaired.state());
        assertThat(result.message()).isEqualTo("Fixed.");
        ArgumentCaptor<List<String>> findings = ArgumentCaptor.forClass(List.class);
        verify(skill).repair(org.mockito.ArgumentMatchers.same(request), org.mockito.ArgumentMatchers.same(draft),
                findings.capture());
        assertThat(findings.getValue()).anyMatch(f -> f.contains("end nodes"))
                .anyMatch(f -> f.contains("'yes' and one 'no'"))
                .anyMatch(f -> f.contains("straight to the end"));
    }
}

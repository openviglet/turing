/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.persona.authoring.chatflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.ParameterizedTypeReference;

import com.viglet.turing.persona.authoring.AiAuthoringMessage;
import com.viglet.turing.persona.authoring.AiAuthoringRequest;
import com.viglet.turing.persona.authoring.AiAuthoringResponse;
import com.viglet.turing.persona.authoring.TurAiAuthoringService;

/**
 * T1406: the repair turn hands the draft and the linter's findings back to the model.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class ChatFlowAuthoringSkillTest {

    @Test
    @SuppressWarnings({ "unchecked", "rawtypes" })
    void theRepairTurnSendsTheDraftAndTheFindings() {
        TurAiAuthoringService authoring = mock(TurAiAuthoringService.class);
        ChatFlowGeneration draft = new ChatFlowGeneration("Flow", null, null, null, null, 1, List.of(), List.of());
        ChatFlowGeneration fixed = new ChatFlowGeneration("Flow", null, null, null, null, 1,
                List.of(new ChatFlowNodeGeneration("start", "start", "START", null, null, null, null, null, null,
                        null)),
                List.of(new ChatFlowEdgeGeneration("start", "ghost", null, null)));
        when(authoring.chat(any(AiAuthoringRequest.class), anyString(), any(ParameterizedTypeReference.class)))
                .thenReturn(new AiAuthoringResponse<>("Fixed.", fixed));
        AiAuthoringRequest<ChatFlowGeneration> request = new AiAuthoringRequest<>(
                List.of(new AiAuthoringMessage("user", "build a flow")), null);

        AiAuthoringResponse<ChatFlowGeneration> result = new ChatFlowAuthoringSkill(authoring).repair(request,
                new AiAuthoringResponse<>("Built.", draft),
                List.of("The flow has 0 start nodes; it needs exactly one. Keep one."));

        ArgumentCaptor<AiAuthoringRequest> sent = ArgumentCaptor.forClass(AiAuthoringRequest.class);
        verify(authoring).chat(sent.capture(), anyString(), any(ParameterizedTypeReference.class));
        assertThat(sent.getValue().currentState()).isSameAs(draft);
        List<AiAuthoringMessage> messages = sent.getValue().messages();
        assertThat(messages).extracting(AiAuthoringMessage::role).containsExactly("user", "assistant", "user");
        assertThat(messages.get(2).content()).contains("FULL corrected state")
                .contains("- The flow has 0 start nodes");
        assertThat(result.state().edges()).as("the repaired draft is normalized too").isEmpty();
    }
}

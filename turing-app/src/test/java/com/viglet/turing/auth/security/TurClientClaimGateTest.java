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

package com.viglet.turing.auth.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;

/**
 * Unit tests for {@link TurClientClaimGate}.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurClientClaimGateTest {

    private static final String REQUIRED = "educacao";

    @Test
    void admitsWhenTheListContainsTheRequiredClient() {
        assertThatCode(() -> TurClientClaimGate.enforce(REQUIRED, null, List.of("noticias", "educacao")))
                .doesNotThrowAnyException();
    }

    @Test
    void theListWinsOverTheSingleClaimWhenPresent() {
        assertThatThrownBy(() -> TurClientClaimGate.enforce(REQUIRED, "educacao", List.of("noticias")))
                .isInstanceOfSatisfying(OAuth2AuthenticationException.class, e -> {
                    assertThat(e.getError().getErrorCode()).isEqualTo(OAuth2ErrorCodes.ACCESS_DENIED);
                    assertThat(e.getMessage()).contains(TurClientClaimGate.VIGLET_CLIENTS_CLAIM);
                });
    }

    @Test
    void emptyListIsDenied() {
        assertThatThrownBy(() -> TurClientClaimGate.enforce(REQUIRED, "educacao", List.of()))
                .isInstanceOf(OAuth2AuthenticationException.class);
    }

    @Test
    void singleStringListClaimIsReadAsOneElement() {
        assertThatCode(() -> TurClientClaimGate.enforce(REQUIRED, null, "educacao"))
                .doesNotThrowAnyException();
    }

    @Test
    void arrayListClaimIsRead() {
        assertThatCode(() -> TurClientClaimGate.enforce(REQUIRED, null, new String[] { "noticias", "educacao" }))
                .doesNotThrowAnyException();
    }

    @Test
    void fallsBackToTheSingleClaimWithoutTheList() {
        assertThatCode(() -> TurClientClaimGate.enforce(REQUIRED, "educacao", null))
                .doesNotThrowAnyException();
        assertThatCode(() -> TurClientClaimGate.enforce(REQUIRED, "educacao"))
                .doesNotThrowAnyException();
    }

    @Test
    void singleClaimMismatchIsDeniedNamingThatClaim() {
        assertThatThrownBy(() -> TurClientClaimGate.enforce(REQUIRED, "noticias", null))
                .isInstanceOfSatisfying(OAuth2AuthenticationException.class, e -> {
                    assertThat(e.getError().getErrorCode()).isEqualTo(OAuth2ErrorCodes.ACCESS_DENIED);
                    assertThat(e.getMessage()).contains("viglet_client claim 'noticias'");
                });
    }

    @Test
    void noClaimAtAllIsDenied() {
        assertThatThrownBy(() -> TurClientClaimGate.enforce(REQUIRED, null, null))
                .isInstanceOf(OAuth2AuthenticationException.class);
    }

    @Test
    void blankRequiredClientAdmitsAnything() {
        assertThatCode(() -> TurClientClaimGate.enforce("", null, null)).doesNotThrowAnyException();
        assertThatCode(() -> TurClientClaimGate.enforce(null, "noticias", List.of("noticias")))
                .doesNotThrowAnyException();
    }
}

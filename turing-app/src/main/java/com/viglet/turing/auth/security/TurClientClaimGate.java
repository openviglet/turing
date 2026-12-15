/*
 * Copyright (C) 2016-2023 the original author or authors.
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

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;

/**
 * Client Silos isolation gate (Viglet Cloud C051). Enforces, at login time, that
 * the authenticated user's {@code viglet_client} claim matches the client this
 * instance is dedicated to (see {@code turing.required-viglet-client}).
 *
 * <p>This closes the browser (OAuth2 authorization-code) hole that the nginx
 * bearer-token gate cannot cover: browser navigation carries an app session
 * cookie, not a JWT, so a non-member could otherwise complete an interactive
 * login at another client's dedicated host. Rejecting here denies that login.
 *
 * <p>No-op when the required client is blank/unset (a shared instance).
 *
 * @since 2026.1
 */
public final class TurClientClaimGate {

    public static final String VIGLET_CLIENT_CLAIM = "viglet_client";

    /**
     * Every client the person belongs to, as a list. When present it decides
     * alone; when absent the gate falls back to {@link #VIGLET_CLIENT_CLAIM}.
     */
    public static final String VIGLET_CLIENTS_CLAIM = "viglet_clients";

    private TurClientClaimGate() {
    }

    /**
     * Same as {@link #enforce(String, Object, Object)} with no
     * {@code viglet_clients} claim.
     */
    public static void enforce(String requiredClient, Object actualClaim) {
        enforce(requiredClient, actualClaim, null);
    }

    /**
     * Admits when the required client is an element of {@code viglet_clients}
     * (a collection, an array or a single string). Without that claim, admits
     * when {@code viglet_client} equals the required client.
     *
     * @param requiredClient the client this instance is restricted to (blank = no restriction)
     * @param actualClaim    the {@code viglet_client} claim from the token (may be null)
     * @param clientsClaim   the {@code viglet_clients} claim from the token (may be null)
     * @throws OAuth2AuthenticationException (access_denied) when a restriction is set and the claims do not match
     * @since 2026.3.8
     */
    public static void enforce(String requiredClient, Object actualClaim, Object clientsClaim) {
        if (requiredClient == null || requiredClient.isBlank()) {
            return;
        }
        if (clientsClaim != null) {
            List<String> clients = toList(clientsClaim);
            if (!clients.contains(requiredClient)) {
                throw denied(requiredClient,
                        VIGLET_CLIENTS_CLAIM + " claim " + clients + " does not contain required '"
                                + requiredClient + "'");
            }
            return;
        }
        String actual = actualClaim == null ? null : actualClaim.toString();
        if (!requiredClient.equals(actual)) {
            throw denied(requiredClient,
                    VIGLET_CLIENT_CLAIM + " claim '" + actual + "' does not match required '" + requiredClient + "'");
        }
    }

    private static List<String> toList(Object claim) {
        if (claim instanceof Collection<?> collection) {
            return collection.stream().filter(Objects::nonNull).map(Object::toString).toList();
        }
        if (claim instanceof Object[] array) {
            return Arrays.stream(array).filter(Objects::nonNull).map(Object::toString).toList();
        }
        return List.of(claim.toString());
    }

    private static OAuth2AuthenticationException denied(String requiredClient, String detail) {
        return new OAuth2AuthenticationException(
                new OAuth2Error(
                        OAuth2ErrorCodes.ACCESS_DENIED,
                        "This instance is restricted to the '" + requiredClient + "' client.",
                        null),
                detail);
    }
}

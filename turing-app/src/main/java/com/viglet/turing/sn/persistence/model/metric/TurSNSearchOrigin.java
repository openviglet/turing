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

package com.viglet.turing.sn.persistence.model.metric;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Where a search came from (T1388): a short tag the page that started it sends,
 * such as {@code 404} for a 404 page searching what its broken address said, so
 * Insights can read those searches apart from the ones people typed. The tag is
 * anonymous visitors' input, so only a short slug is kept.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public final class TurSNSearchOrigin {

    /** The request parameter, and the field of the POST body, that carries it. */
    public static final String PARAMETER = "origin";
    public static final int MAX_LENGTH = 64;
    private static final Pattern SLUG = Pattern.compile("[a-z0-9][a-z0-9_-]{0," + (MAX_LENGTH - 1) + "}");

    private TurSNSearchOrigin() {
    }

    /**
     * The origin as stored: trimmed and lower-cased, or {@code null} when it is
     * absent or not a slug of letters, digits, {@code -} and {@code _} up to
     * {@value #MAX_LENGTH} characters. A refused tag never fails the search.
     */
    public static String clean(String origin) {
        if (origin == null) {
            return null;
        }
        String tag = origin.trim().toLowerCase(Locale.ROOT);
        return SLUG.matcher(tag).matches() ? tag : null;
    }
}

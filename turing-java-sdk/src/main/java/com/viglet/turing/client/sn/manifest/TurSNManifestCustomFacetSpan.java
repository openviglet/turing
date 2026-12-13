/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.viglet.turing.client.sn.manifest;

import java.util.Map;

/**
 * T1481 — the items a {@link TurSNManifestCustomFacet} generates on a DATE field:
 * one every {@code years} years from the year {@code from} up to the current one,
 * so a decade facet is declared once and gains a new decade's item on its own.
 *
 * @param years  the step in years, {@code 10} for decades (required)
 * @param from   the year the first item starts (required)
 * @param label  an item's label, {@code {start}} and {@code {end}} its first and
 *               last year; {@code null} reads "{start}s" for ten years
 * @param labels {@code label} per locale, such as {@code pt_BR}: "anos {start}"
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public record TurSNManifestCustomFacetSpan(Integer years, Integer from, String label, Map<String, String> labels) {

    /** Decades from {@code from}, labelled "1950s". */
    public static TurSNManifestCustomFacetSpan decades(int from) {
        return new TurSNManifestCustomFacetSpan(10, from, null, null);
    }
}

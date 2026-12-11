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

import java.util.List;

import com.viglet.core.manifest.VigletFieldManifest;
import com.viglet.core.manifest.VigletFieldMigration;
import com.viglet.core.manifest.VigletFieldSpec;

/**
 * What {@code POST /api/sn/manifest} binds (T1084): the neutral
 * {@link VigletFieldManifest}, component for component, plus the Turing-only
 * {@code customFacets}, (T1104) {@code customSorts}, (T1116) {@code genAi} and
 * (T1135) {@code facets}. A manifest without them is the same JSON it always was.
 *
 * <p>T1296 — {@code convergeFields}: {@code true} makes the manifest the whole truth
 * for the fields it declares, so an existing field's {@code facet},
 * {@code mandatory}, {@code description} and facet labels are converged to it
 * instead of kept. Off (absent), an existing field keeps them, as it always has:
 * {@code facet} and {@code mandatory} cannot say "not declared", so converging them
 * by default would switch off a facet someone turned on in the console.
 *
 * <p>T1330 — {@code timeZone}: the site's IANA time zone ({@code America/Sao_Paulo}),
 * which "today" and "tomorrow" in filters read from a sentence are resolved in.
 * Absent, the site keeps the zone it has.
 *
 * <p>T1357 — {@code retiredCustomFacets}: custom facets, by field and name, that
 * the client provisioned before and no longer declares, removed from the site.
 * One the site does not have is skipped; one also declared is refused.
 *
 * <p>T1448 — {@code spotlightWithResults}: whether search applies the site's
 * spotlights. Absent, a new site applies them and an existing one keeps its setting.
 *
 * <p>T1469 — {@code fillFacetLabels}: {@code true} writes the facet labels the manifest
 * declares onto an existing field only where the field has none (the default label
 * where it is blank, a locale label where that locale has none), so a connector that
 * ships labels after its first release reaches the sites it provisioned before without
 * erasing a label set in the console. Nothing else on the field changes. With
 * {@code convergeFields} also set, convergence applies and this is moot.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.4
 */
public record TurSNManifestRequest(String name, String description, String seInstanceId,
        String schemaVersion, List<String> locales, List<VigletFieldSpec> fields,
        List<VigletFieldMigration> migrations, List<TurSNManifestCustomFacet> customFacets,
        List<TurSNManifestCustomSort> customSorts, TurSNManifestGenAi genAi, TurSNManifestFacets facets,
        Boolean convergeFields, String timeZone, List<TurSNManifestRetiredCustomFacet> retiredCustomFacets,
        Boolean spotlightWithResults, Boolean fillFacetLabels) {

    /** The request as it was before {@link #fillFacetLabels}, kept for existing callers. */
    public TurSNManifestRequest(String name, String description, String seInstanceId,
            String schemaVersion, List<String> locales, List<VigletFieldSpec> fields,
            List<VigletFieldMigration> migrations, List<TurSNManifestCustomFacet> customFacets,
            List<TurSNManifestCustomSort> customSorts, TurSNManifestGenAi genAi, TurSNManifestFacets facets,
            Boolean convergeFields, String timeZone, List<TurSNManifestRetiredCustomFacet> retiredCustomFacets,
            Boolean spotlightWithResults) {
        this(name, description, seInstanceId, schemaVersion, locales, fields, migrations,
                customFacets, customSorts, genAi, facets, convergeFields, timeZone, retiredCustomFacets,
                spotlightWithResults, null);
    }

    /** T1469 — whether an existing field gains the declared labels it lacks. */
    public boolean fillsFacetLabels() {
        return Boolean.TRUE.equals(fillFacetLabels);
    }

    /** The request as it was before {@link #spotlightWithResults}, kept for existing callers. */
    public TurSNManifestRequest(String name, String description, String seInstanceId,
            String schemaVersion, List<String> locales, List<VigletFieldSpec> fields,
            List<VigletFieldMigration> migrations, List<TurSNManifestCustomFacet> customFacets,
            List<TurSNManifestCustomSort> customSorts, TurSNManifestGenAi genAi, TurSNManifestFacets facets,
            Boolean convergeFields, String timeZone, List<TurSNManifestRetiredCustomFacet> retiredCustomFacets) {
        this(name, description, seInstanceId, schemaVersion, locales, fields, migrations,
                customFacets, customSorts, genAi, facets, convergeFields, timeZone, retiredCustomFacets, null);
    }

    /** The request as it was before {@link #retiredCustomFacets}, kept for existing callers. */
    public TurSNManifestRequest(String name, String description, String seInstanceId,
            String schemaVersion, List<String> locales, List<VigletFieldSpec> fields,
            List<VigletFieldMigration> migrations, List<TurSNManifestCustomFacet> customFacets,
            List<TurSNManifestCustomSort> customSorts, TurSNManifestGenAi genAi, TurSNManifestFacets facets,
            Boolean convergeFields, String timeZone) {
        this(name, description, seInstanceId, schemaVersion, locales, fields, migrations,
                customFacets, customSorts, genAi, facets, convergeFields, timeZone, null);
    }

    /** The request as it was before {@link #timeZone}, kept for existing callers. */
    public TurSNManifestRequest(String name, String description, String seInstanceId,
            String schemaVersion, List<String> locales, List<VigletFieldSpec> fields,
            List<VigletFieldMigration> migrations, List<TurSNManifestCustomFacet> customFacets,
            List<TurSNManifestCustomSort> customSorts, TurSNManifestGenAi genAi, TurSNManifestFacets facets,
            Boolean convergeFields) {
        this(name, description, seInstanceId, schemaVersion, locales, fields, migrations,
                customFacets, customSorts, genAi, facets, convergeFields, null);
    }

    /** The request as it was before {@link #convergeFields}, kept for existing callers. */
    public TurSNManifestRequest(String name, String description, String seInstanceId,
            String schemaVersion, List<String> locales, List<VigletFieldSpec> fields,
            List<VigletFieldMigration> migrations, List<TurSNManifestCustomFacet> customFacets,
            List<TurSNManifestCustomSort> customSorts, TurSNManifestGenAi genAi, TurSNManifestFacets facets) {
        this(name, description, seInstanceId, schemaVersion, locales, fields, migrations,
                customFacets, customSorts, genAi, facets, null, null);
    }

    /** T1296 — whether existing fields converge to what the manifest declares. */
    public boolean convergesFields() {
        return Boolean.TRUE.equals(convergeFields);
    }

    /** The request as it was before {@link #facets}, kept for existing callers. */
    public TurSNManifestRequest(String name, String description, String seInstanceId,
            String schemaVersion, List<String> locales, List<VigletFieldSpec> fields,
            List<VigletFieldMigration> migrations, List<TurSNManifestCustomFacet> customFacets,
            List<TurSNManifestCustomSort> customSorts, TurSNManifestGenAi genAi) {
        this(name, description, seInstanceId, schemaVersion, locales, fields, migrations,
                customFacets, customSorts, genAi, null);
    }

    /** The request as it was before {@link #genAi}, kept for existing callers. */
    public TurSNManifestRequest(String name, String description, String seInstanceId,
            String schemaVersion, List<String> locales, List<VigletFieldSpec> fields,
            List<VigletFieldMigration> migrations, List<TurSNManifestCustomFacet> customFacets,
            List<TurSNManifestCustomSort> customSorts) {
        this(name, description, seInstanceId, schemaVersion, locales, fields, migrations,
                customFacets, customSorts, null);
    }

    /** The request with no custom facets, sorts or GenAI, for callers that hold a neutral manifest. */
    public static TurSNManifestRequest of(VigletFieldManifest manifest) {
        return new TurSNManifestRequest(manifest.name(), manifest.description(),
                manifest.seInstanceId(), manifest.schemaVersion(), manifest.locales(),
                manifest.fields(), manifest.migrations(), null, null, null, null, null, null);
    }

    public List<TurSNManifestCustomSort> customSortsOrEmpty() {
        return customSorts == null ? List.of() : customSorts;
    }

    public VigletFieldManifest toManifest() {
        return new VigletFieldManifest(name, description, seInstanceId, schemaVersion, locales,
                fields, migrations);
    }

    public List<TurSNManifestCustomFacet> customFacetsOrEmpty() {
        return customFacets == null ? List.of() : customFacets;
    }

    public List<TurSNManifestRetiredCustomFacet> retiredCustomFacetsOrEmpty() {
        return retiredCustomFacets == null ? List.of() : retiredCustomFacets;
    }
}

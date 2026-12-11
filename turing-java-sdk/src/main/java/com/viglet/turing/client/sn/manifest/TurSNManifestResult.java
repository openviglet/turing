/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *          http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.viglet.turing.client.sn.manifest;

import java.util.List;

/**
 * T1030 / §XX.17 — what a {@link TurSNManifest} actually converged.
 *
 * <p>{@link #isNoOp()} is the idempotence signal a connector checks on every
 * start-up: re-posting an unchanged manifest creates nothing, which is the whole
 * point of provisioning up front rather than at index time.
 *
 * @param siteId         the converged site id
 * @param siteName       the converged site name
 * @param siteCreated    {@code true} when the site did not exist and was created
 * @param fieldsCreated  fields newly added by this call
 * @param fieldsSkipped  fields that already existed unchanged
 * @param fieldsMigrated fields recreated to apply a declared breaking change
 * @param localesCreated locales newly provisioned by this call
 * @param schemaVersion  the manifest's declared version, echoed back
 * @param customFacetsChanged custom facets created or rewritten by this call
 *                       (T1084); {@code null} from a server that predates them
 * @param customSortsChanged custom sorts created or rewritten by this call
 *                       (T1104); {@code null} from a server that predates them
 * @param genAiChanged   whether this call created or changed the site's GenAI
 *                       binding (T1116); {@code null} from a server that predates it
 * @param facetSettingsChanged whether this call changed the site's facet behaviour
 *                       (T1135); {@code null} from a server that predates it
 * @param fieldsChanged  existing fields whose facet, mandatory, description or facet
 *                       labels a {@link TurSNManifest#convergeFields() convergeFields}
 *                       manifest changed in place (T1296), or that gained missing
 *                       labels under {@link TurSNManifest#fillFacetLabels()
 *                       fillFacetLabels} (T1469); {@code null} from a server that
 *                       predates it
 *
 * @author Alexandre Oliveira
 * @since 2026.3.4
 */
public record TurSNManifestResult(String siteId, String siteName, boolean siteCreated,
        List<String> fieldsCreated, List<String> fieldsSkipped, List<String> fieldsMigrated,
        List<String> localesCreated, String schemaVersion, List<String> customFacetsChanged,
        List<String> customSortsChanged, Boolean genAiChanged, Boolean facetSettingsChanged,
        List<String> fieldsChanged) {

    /** The constructor this record had before {@link #fieldsChanged}, kept for existing callers. */
    public TurSNManifestResult(String siteId, String siteName, boolean siteCreated,
            List<String> fieldsCreated, List<String> fieldsSkipped, List<String> fieldsMigrated,
            List<String> localesCreated, String schemaVersion, List<String> customFacetsChanged,
            List<String> customSortsChanged, Boolean genAiChanged, Boolean facetSettingsChanged) {
        this(siteId, siteName, siteCreated, fieldsCreated, fieldsSkipped, fieldsMigrated, localesCreated,
                schemaVersion, customFacetsChanged, customSortsChanged, genAiChanged, facetSettingsChanged, null);
    }

    /** The constructor this record had before {@link #facetSettingsChanged}, kept for existing callers. */
    public TurSNManifestResult(String siteId, String siteName, boolean siteCreated,
            List<String> fieldsCreated, List<String> fieldsSkipped, List<String> fieldsMigrated,
            List<String> localesCreated, String schemaVersion, List<String> customFacetsChanged,
            List<String> customSortsChanged, Boolean genAiChanged) {
        this(siteId, siteName, siteCreated, fieldsCreated, fieldsSkipped, fieldsMigrated, localesCreated,
                schemaVersion, customFacetsChanged, customSortsChanged, genAiChanged, null);
    }

    /** The constructor this record had before {@link #genAiChanged}, kept for existing callers. */
    public TurSNManifestResult(String siteId, String siteName, boolean siteCreated,
            List<String> fieldsCreated, List<String> fieldsSkipped, List<String> fieldsMigrated,
            List<String> localesCreated, String schemaVersion, List<String> customFacetsChanged,
            List<String> customSortsChanged) {
        this(siteId, siteName, siteCreated, fieldsCreated, fieldsSkipped, fieldsMigrated, localesCreated,
                schemaVersion, customFacetsChanged, customSortsChanged, null);
    }

    /** The constructor this record had before {@link #customFacetsChanged}, kept for existing callers. */
    public TurSNManifestResult(String siteId, String siteName, boolean siteCreated,
            List<String> fieldsCreated, List<String> fieldsSkipped, List<String> fieldsMigrated,
            List<String> localesCreated, String schemaVersion) {
        this(siteId, siteName, siteCreated, fieldsCreated, fieldsSkipped, fieldsMigrated, localesCreated,
                schemaVersion, null, null, null);
    }

    /** The constructor this record had before {@link #customSortsChanged}, kept for existing callers. */
    public TurSNManifestResult(String siteId, String siteName, boolean siteCreated,
            List<String> fieldsCreated, List<String> fieldsSkipped, List<String> fieldsMigrated,
            List<String> localesCreated, String schemaVersion, List<String> customFacetsChanged) {
        this(siteId, siteName, siteCreated, fieldsCreated, fieldsSkipped, fieldsMigrated, localesCreated,
                schemaVersion, customFacetsChanged, null, null);
    }

    /**
     * True when nothing changed — the site, every declared field, custom facet,
     * custom sort and the GenAI binding already matched.
     */
    public boolean isNoOp() {
        return !siteCreated && isEmpty(fieldsCreated) && isEmpty(fieldsMigrated)
                && isEmpty(localesCreated) && isEmpty(customFacetsChanged) && isEmpty(customSortsChanged)
                && !Boolean.TRUE.equals(genAiChanged) && !Boolean.TRUE.equals(facetSettingsChanged)
                && isEmpty(fieldsChanged);
    }

    private static boolean isEmpty(List<String> values) {
        return values == null || values.isEmpty();
    }
}

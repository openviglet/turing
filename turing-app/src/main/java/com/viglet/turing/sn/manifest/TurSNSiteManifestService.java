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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.apache.commons.lang3.LocaleUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.viglet.core.manifest.VigletFieldManifest;
import com.viglet.core.manifest.VigletFieldSpec;
import com.viglet.core.manifest.VigletManifestDiff;
import com.viglet.core.manifest.VigletManifestFieldChange;
import com.viglet.core.manifest.VigletManifestResult;
import com.viglet.turing.sn.field.TurSNSearchWeight;
import com.viglet.turing.client.sn.job.TurSNJobAttributeSpec;
import com.viglet.turing.sn.domain.SnSiteIndexInvalidatedEvent;
import com.viglet.turing.searchengine.TurSNSiteFacetFieldEnum;
import com.viglet.turing.searchengine.persistence.model.TurSEInstance;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExt;
import com.viglet.turing.searchengine.persistence.repository.TurSEInstanceRepository;
import com.viglet.turing.sn.persistence.repository.TurSNSiteRepository;
import com.viglet.turing.sn.persistence.repository.field.TurSNSiteFieldExtRepository;
import com.viglet.turing.sn.persistence.repository.locale.TurSNSiteLocaleRepository;
import com.viglet.turing.sn.field.TurSNFieldProvisioner;
import com.viglet.turing.sn.template.TurSNTemplate;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Field-manifest site provisioning (T382 / §XX.2).
 *
 * <p>Turns "stand up a structured source" into a single idempotent call: given a
 * {@link VigletFieldManifest} (site + locales + ordered field specs) it
 * creates-or-converges the SN site and its field schema. Re-running with the
 * same manifest is a no-op; adding a field/locale is additive. This is the
 * declarative counterpart to console-clicking each {@code TurSNSiteField}, and
 * the foundation for schema-as-code (T386) and LLM-assisted derivation (T387).</p>
 *
 * <p>The manifest model is the product-neutral viglet-core kernel (T393); this
 * service maps each {@link VigletFieldSpec} to Turing's {@link TurSNJobAttributeSpec}
 * via {@link TurSNManifestMapper} and delegates field creation to the shared
 * {@link TurSNFieldProvisioner} so the manifest path and the indexing-time
 * auto-create path share one implementation.</p>
 *
 * @author Alexandre Oliveira
 * @since 2026.3.4
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TurSNSiteManifestService {

    private static final String PROVISIONER_USERNAME = "manifest";

    private final TurSNSiteRepository turSNSiteRepository;
    private final TurSNSiteLocaleRepository turSNSiteLocaleRepository;
    private final TurSEInstanceRepository turSEInstanceRepository;
    private final TurSNTemplate turSNTemplate;
    private final TurSNFieldProvisioner turSNFieldProvisioner;
    private final TurSNManifestPlanner turSNManifestPlanner;
    private final TurSNSiteFieldExtRepository turSNSiteFieldExtRepository;
    private final TurSNManifestCustomFacetConverger turSNManifestCustomFacetConverger;
    private final TurSNManifestCustomSortConverger turSNManifestCustomSortConverger;
    private final TurSNManifestGenAiConverger turSNManifestGenAiConverger;
    private final TurSNManifestFacetsConverger turSNManifestFacetsConverger;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Computes — without mutating anything — the diff a manifest would apply
     * against the live site (T386 / §XX.6). The dry-run that makes a schema
     * change reviewable in a PR before it is provisioned.
     */
    @Transactional(readOnly = true)
    public VigletManifestDiff plan(VigletFieldManifest manifest) {
        if (manifest == null || !StringUtils.hasText(manifest.name())) {
            throw new IllegalArgumentException("Manifest 'name' is required");
        }
        validateFields(manifest.fields());
        return turSNManifestPlanner.diff(manifest);
    }

    /**
     * {@link #plan(VigletFieldManifest)} plus the custom facets the request
     * declares (T1084): which of them provisioning would create or change.
     */
    @Transactional(readOnly = true)
    public TurSNManifestPlan planRequest(TurSNManifestRequest request) {
        VigletFieldManifest manifest = requireManifest(request);
        VigletManifestDiff diff = plan(manifest);
        TurSNSite site = turSNSiteRepository.findByNameIgnoreCase(manifest.name()).orElse(null);
        turSNManifestCustomFacetConverger.validate(site, manifest, request.customFacetsOrEmpty());
        turSNManifestCustomFacetConverger.validateRetired(request.customFacetsOrEmpty(),
                request.retiredCustomFacetsOrEmpty());
        turSNManifestCustomSortConverger.validate(site, manifest, request.customSortsOrEmpty());
        turSNManifestGenAiConverger.validate(request.genAi());
        turSNManifestFacetsConverger.validate(request.facets());
        com.viglet.turing.sn.nl.TurSiteTimeZone.validated(request.timeZone());
        // T1357 — a facet to remove is a change too, under the same list.
        List<String> customFacetsToChange = new ArrayList<>(
                turSNManifestCustomFacetConverger.plan(site, manifest, request.customFacetsOrEmpty()));
        customFacetsToChange.addAll(
                turSNManifestCustomFacetConverger.planRetired(site, request.retiredCustomFacetsOrEmpty()));
        return new TurSNManifestPlan(diff,
                customFacetsToChange,
                turSNManifestCustomSortConverger.plan(site, request.customSortsOrEmpty()),
                turSNManifestGenAiConverger.plan(site, request.genAi()),
                turSNManifestFacetsConverger.plan(site, request.facets()),
                fieldsToChange(site, manifest, request));
    }

    /**
     * T1296 — each existing field whose non-breaking attributes differ from what the
     * manifest declares, with the attributes that would change. Fields to add or
     * migrate are the diff's, not these. T1469 — under {@code fillFacetLabels} alone,
     * each existing field with the labels it would gain.
     */
    private Map<String, List<String>> fieldsToChange(TurSNSite site, VigletFieldManifest manifest,
            TurSNManifestRequest request) {
        Map<String, List<String>> changes = new java.util.LinkedHashMap<>();
        if (site == null || manifest.fields() == null
                || (!request.convergesFields() && !request.fillsFacetLabels())) {
            return changes;
        }
        for (VigletFieldSpec field : manifest.fields()) {
            TurSNJobAttributeSpec spec = TurSNManifestMapper.toJobSpec(field);
            List<String> differences = request.convergesFields()
                    ? turSNFieldProvisioner.fieldDifferences(site, spec)
                    : turSNFieldProvisioner.missingFacetLabels(site, spec);
            if (!differences.isEmpty()) {
                changes.put(field.name(), differences);
            }
        }
        return changes;
    }

    @Transactional
    public VigletManifestResult provision(VigletFieldManifest manifest) {
        return provisionRequest(manifest == null ? null : TurSNManifestRequest.of(manifest)).result();
    }

    /**
     * {@link #provision(VigletFieldManifest)} plus the custom facets the
     * request declares (T1084), converged after the fields they filter exist.
     */
    @Transactional
    public TurSNManifestProvisionResult provisionRequest(TurSNManifestRequest request) {
        VigletFieldManifest manifest = requireManifest(request);
        validateFields(manifest.fields());
        List<TurSNManifestCustomFacet> customFacets = request.customFacetsOrEmpty();
        List<TurSNManifestCustomSort> customSorts = request.customSortsOrEmpty();
        TurSNSite liveSite = turSNSiteRepository.findByNameIgnoreCase(manifest.name()).orElse(null);
        turSNManifestCustomFacetConverger.validate(liveSite, manifest, customFacets);
        turSNManifestCustomFacetConverger.validateRetired(customFacets, request.retiredCustomFacetsOrEmpty());
        turSNManifestCustomSortConverger.validate(liveSite, manifest, customSorts);
        turSNManifestGenAiConverger.validate(request.genAi());
        turSNManifestFacetsConverger.validate(request.facets());
        String timeZone = com.viglet.turing.sn.nl.TurSiteTimeZone.validated(request.timeZone());

        List<Locale> locales = parseLocales(manifest.locales());
        List<String> localesCreated = new ArrayList<>();

        Optional<TurSNSite> existing = turSNSiteRepository.findByNameIgnoreCase(manifest.name());
        TurSNSite site;
        boolean siteCreated;
        if (existing.isPresent()) {
            // Re-read with the GenAI graph: the converge path mutates and reads
            // lazy associations, fetched here in one query (T488 / §XXVIII.3 —
            // repositories are uncached, so findById is already session-attached).
            site = turSNSiteRepository.findByIdWithGenAi(existing.get().getId())
                    .orElseThrow(() -> new IllegalStateException("Site vanished mid-provision"));
            siteCreated = false;
        } else {
            site = createSite(manifest, locales, localesCreated);
            siteCreated = true;
        }

        ensureLocales(site, locales, localesCreated);

        // Schema-as-code diff (T386): reject undeclared breaking changes before
        // touching anything, so a type/cardinality rewrite is never silent.
        VigletManifestDiff diff = turSNManifestPlanner.diff(manifest, site);
        if (!diff.undeclaredBreakingChanges().isEmpty()) {
            throw new TurSNManifestMigrationRequiredException(diff.undeclaredBreakingChanges());
        }

        // Declared breaking changes: drop + recreate the field (destructive, but
        // explicitly authorized by a migration entry).
        List<String> fieldsMigrated = applyBreakingChanges(site, manifest, diff);

        List<String> fieldsCreated = new ArrayList<>();
        List<String> fieldsSkipped = new ArrayList<>();
        List<String> fieldsChanged = new ArrayList<>();
        applyFieldChanges(site, manifest, request, fieldsMigrated, fieldsCreated, fieldsChanged,
                fieldsSkipped);
        applySearchWeights(site, manifest);
        List<String> customFacetsChanged = new ArrayList<>(
                turSNManifestCustomFacetConverger.converge(site, customFacets));
        // T1357 — the facets the client made before and no longer declares go.
        customFacetsChanged.addAll(
                turSNManifestCustomFacetConverger.retire(site, request.retiredCustomFacetsOrEmpty()));
        List<String> customSortsChanged = turSNManifestCustomSortConverger.converge(site, customSorts);
        boolean genAiChanged = turSNManifestGenAiConverger.converge(site, request.genAi());
        boolean facetSettingsChanged = turSNManifestFacetsConverger.converge(site, request.facets());
        // T1330 — a declared time zone converges; an absent one leaves the site's.
        boolean timeZoneChanged = timeZone != null && !timeZone.equals(site.getTimeZone());
        if (timeZoneChanged) {
            site.setTimeZone(timeZone);
        }
        // T1448 — a declared spotlight setting converges; an absent one leaves the site's
        // (a new site's default, applied by the template, is on).
        Integer spotlights = request.spotlightWithResults() == null ? null
                : Boolean.TRUE.equals(request.spotlightWithResults()) ? 1 : 0;
        boolean spotlightsChanged = spotlights != null && !spotlights.equals(site.getSpotlightWithResults());
        if (spotlightsChanged) {
            site.setSpotlightWithResults(spotlights);
        }
        if (facetSettingsChanged || timeZoneChanged || spotlightsChanged) {
            turSNSiteRepository.save(site);
        }

        eventPublisher.publishEvent(siteCreated
                ? SnSiteIndexInvalidatedEvent.created(site.getId(), site.getName())
                : SnSiteIndexInvalidatedEvent.updated(site.getId(), site.getName()));

        log.info("[T386] Provisioned site '{}' (created={}, schemaVersion={}): {} field(s) added, "
                        + "{} migrated, {} changed, {} skipped, {} locale(s) added, {} custom facet(s) and "
                        + "{} custom sort(s) changed, GenAI changed={}, facets changed={}",
                site.getName(), siteCreated, manifest.schemaVersion(), fieldsCreated.size(),
                fieldsMigrated.size(), fieldsChanged.size(), fieldsSkipped.size(), localesCreated.size(),
                customFacetsChanged.size(), customSortsChanged.size(), genAiChanged, facetSettingsChanged);

        return new TurSNManifestProvisionResult(new VigletManifestResult(site.getId(), site.getName(),
                siteCreated, fieldsCreated, fieldsSkipped, fieldsMigrated, localesCreated,
                manifest.schemaVersion()), customFacetsChanged, customSortsChanged, genAiChanged,
                facetSettingsChanged, fieldsChanged);
    }

    private static VigletFieldManifest requireManifest(TurSNManifestRequest request) {
        if (request == null || !StringUtils.hasText(request.name())) {
            throw new IllegalArgumentException("Manifest 'name' is required");
        }
        return request.toManifest();
    }

    /**
     * Drops + recreates each field declared as a breaking change (destructive,
     * but explicitly authorized by a migration entry). Returns the names
     * actually migrated.
     */
    private List<String> applyBreakingChanges(TurSNSite site, VigletFieldManifest manifest,
            VigletManifestDiff diff) {
        List<String> fieldsMigrated = new ArrayList<>();
        for (VigletManifestFieldChange change : diff.breakingChanges()) {
            TurSNJobAttributeSpec spec = TurSNManifestMapper.toJobSpec(fieldSpec(manifest, change.field()));
            if (spec != null && turSNFieldProvisioner.recreateField(site, spec)) {
                fieldsMigrated.add(change.field());
            }
        }
        return fieldsMigrated;
    }

    /**
     * Converges every manifest field not already handled by a migration,
     * partitioning the outcomes into {@code fieldsCreated} / {@code fieldsChanged} /
     * {@code fieldsSkipped}. T1296 — under the request's {@code convergeFields}, an
     * existing field's non-breaking attributes converge in place; T1469 — under
     * {@code fillFacetLabels} alone, it gains only the labels it lacks; with neither,
     * the field stays as it is.
     */
    private void applyFieldChanges(TurSNSite site, VigletFieldManifest manifest, TurSNManifestRequest request,
            List<String> fieldsMigrated, List<String> fieldsCreated, List<String> fieldsChanged,
            List<String> fieldsSkipped) {
        if (manifest.fields() == null) {
            return;
        }
        for (VigletFieldSpec field : manifest.fields()) {
            if (fieldsMigrated.contains(field.name())) {
                continue; // already converged by the migration above
            }
            TurSNJobAttributeSpec spec = TurSNManifestMapper.toJobSpec(field);
            if (turSNFieldProvisioner.ensureField(site, spec)) {
                fieldsCreated.add(field.name());
            } else if (request.convergesFields() ? turSNFieldProvisioner.convergeField(site, spec)
                    : request.fillsFacetLabels() && turSNFieldProvisioner.fillFacetLabels(site, spec)) {
                fieldsChanged.add(field.name());
            } else {
                fieldsSkipped.add(field.name());
            }
        }
    }

    /**
     * Converges each declared search weight (T1072) and facet item type (T1223)
     * onto the site field. Both act at query time, not on the schema, so neither
     * needs a migration, and both follow the manifest whatever {@code convergeFields}
     * says; a field that declares neither keeps what the console gave it.
     */
    private void applySearchWeights(TurSNSite site, VigletFieldManifest manifest) {
        if (manifest.fields() == null) {
            return;
        }
        for (VigletFieldSpec field : manifest.fields()) {
            TurSNSiteFacetFieldEnum itemType = TurSNManifestMapper.toFacetItemType(field.facetItemType());
            if (field.searchWeight() == null && itemType == null) {
                continue;
            }
            for (TurSNSiteFieldExt ext : turSNSiteFieldExtRepository.findByTurSNSiteAndName(site, field.name())) {
                boolean changed = false;
                if (field.searchWeight() != null && !field.searchWeight().equals(ext.getSearchWeight())) {
                    ext.setSearchWeight(field.searchWeight());
                    changed = true;
                }
                if (itemType != null && itemType != ext.getFacetItemType()) {
                    ext.setFacetItemType(itemType);
                    changed = true;
                }
                if (changed) {
                    turSNSiteFieldExtRepository.save(ext);
                }
            }
        }
    }

    private static VigletFieldSpec fieldSpec(VigletFieldManifest manifest, String name) {
        if (manifest.fields() == null) {
            return null;
        }
        return manifest.fields().stream()
                .filter(spec -> spec != null && name.equals(spec.name()))
                .findFirst().orElse(null);
    }

    private TurSNSite createSite(VigletFieldManifest manifest, List<Locale> locales,
            List<String> localesCreated) {
        TurSEInstance seInstance = turSEInstanceRepository.findById(
                Optional.ofNullable(manifest.seInstanceId())
                        .filter(StringUtils::hasText)
                        .orElseThrow(() -> new IllegalArgumentException(
                                "seInstanceId is required to create a new site")))
                .orElseThrow(() -> new IllegalArgumentException(
                        "Search-engine instance not found: " + manifest.seInstanceId()));

        TurSNSite site = new TurSNSite();
        site.setName(manifest.name());
        site.setDescription(manifest.description());
        site.setTurSEInstanceId(seInstance.getId());
        turSNSiteRepository.save(site);

        // Seeds default UI config + the first locale (core) + the base SE fields.
        Locale seedLocale = locales.isEmpty() ? Locale.US : locales.get(0);
        turSNTemplate.createSNSite(site, PROVISIONER_USERNAME, seedLocale);
        localesCreated.add(seedLocale.toString());
        return site;
    }

    private void ensureLocales(TurSNSite site, List<Locale> locales, List<String> localesCreated) {
        for (Locale locale : locales) {
            if (!turSNSiteLocaleRepository.existsByTurSNSiteAndLanguage(site, locale)) {
                turSNTemplate.createLocale(site, PROVISIONER_USERNAME, locale);
                localesCreated.add(locale.toString());
            }
        }
    }

    private static List<Locale> parseLocales(List<String> codes) {
        if (codes == null) {
            return List.of();
        }
        List<Locale> locales = new ArrayList<>();
        for (String code : codes) {
            if (StringUtils.hasText(code)) {
                locales.add(LocaleUtils.toLocale(code.trim()));
            }
        }
        return locales;
    }

    private static void validateFields(List<VigletFieldSpec> fields) {
        if (fields == null) {
            return;
        }
        for (VigletFieldSpec spec : fields) {
            if (spec == null || !StringUtils.hasText(spec.name())) {
                throw new IllegalArgumentException("Every manifest field must declare a 'name'");
            }
            if (spec.type() == null) {
                throw new IllegalArgumentException(
                        "Manifest field '" + spec.name() + "' must declare a 'type'");
            }
            try {
                TurSNSearchWeight.valid(spec.searchWeight());
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(
                        "Manifest field '" + spec.name() + "': " + e.getMessage(), e);
            }
        }
    }
}

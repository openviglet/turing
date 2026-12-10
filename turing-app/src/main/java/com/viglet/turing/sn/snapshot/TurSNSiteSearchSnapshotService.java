/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed to the Apache Software Foundation (ASF) under one or more contributor license
 * agreements. See the NOTICE file distributed with this work for additional information regarding
 * copyright ownership. The ASF licenses this file to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance with the License. You may obtain a
 * copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package com.viglet.turing.sn.snapshot;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import com.viglet.turing.observability.TurMeterNames;
import com.viglet.turing.observability.TurSearchPipelineObservation;

import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.snapshot.TurSNSiteSearchSnapshot.CustomFacetView;
import com.viglet.turing.sn.snapshot.TurSNSiteSearchSnapshot.FacetLabelView;
import com.viglet.turing.sn.snapshot.TurSNSiteSearchSnapshot.FieldExtView;
import com.viglet.turing.sn.snapshot.TurSNSiteSearchSnapshot.LocaleView;
import com.viglet.turing.sn.snapshot.TurSNSiteSearchSnapshot.CustomSortView;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteCustomFacet;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExt;
import com.viglet.turing.sn.persistence.model.sort.TurSNSiteCustomSort;
import com.viglet.turing.sn.persistence.repository.TurSNSiteRepository;
import com.viglet.turing.sn.persistence.repository.field.TurSNSiteCustomFacetRepository;
import com.viglet.turing.sn.persistence.repository.field.TurSNSiteFieldExtFacetRepository;
import com.viglet.turing.sn.persistence.repository.field.TurSNSiteFieldExtRepository;
import com.viglet.turing.sn.persistence.repository.locale.TurSNSiteLocaleRepository;
import com.viglet.turing.sn.persistence.repository.sort.TurSNSiteCustomSortRepository;

/**
 * Builds and caches {@link TurSNSiteSearchSnapshot} objects keyed by
 * {@code siteName + locale}. The build is lazy: a snapshot for a given pair is
 * materialized only on first call and then served from cache until a write to
 * any of the underlying entities triggers eviction via
 * {@link TurSNSiteSnapshotEvictionListener}.
 *
 * <p>This snapshot is the read-model cache for the search hot path: it caches an
 * immutable {@link TurSNSiteSearchSnapshot} value (not a JPA entity), so reads
 * are safe outside a transaction. The repositories it reads from are themselves
 * uncached (Block AC / T486 — repositories never cache entities).
 *
 * @author Alexandre Oliveira
 * @since 2026.2.4
 */
@Service
public class TurSNSiteSearchSnapshotService {

    public static final String CACHE_NAME = "turSNSiteSearchSnapshot";

    /** T1322h — the agent-side SN field-config cache, named here so sn evicts it without importing agent. */
    public static final String FIELD_CONFIG_CACHE_NAME = "turSNSiteFieldConfig";

    private final TurSNSiteRepository turSNSiteRepository;
    private final TurSNSiteFieldExtRepository turSNSiteFieldExtRepository;
    private final TurSNSiteFieldExtFacetRepository turSNSiteFieldExtFacetRepository;
    private final TurSNSiteCustomFacetRepository turSNSiteCustomFacetRepository;
    private final TurSNSiteLocaleRepository turSNSiteLocaleRepository;
    private final TurSNSiteCustomSortRepository turSNSiteCustomSortRepository;
    private final TurSearchPipelineObservation pipelineObservation;
    private final com.viglet.turing.searchengine.TurSEInstancePluginTypes seInstancePluginTypes;

    public TurSNSiteSearchSnapshotService(TurSNSiteRepository turSNSiteRepository,
            TurSNSiteFieldExtRepository turSNSiteFieldExtRepository,
            TurSNSiteFieldExtFacetRepository turSNSiteFieldExtFacetRepository,
            TurSNSiteCustomFacetRepository turSNSiteCustomFacetRepository,
            TurSNSiteLocaleRepository turSNSiteLocaleRepository,
            TurSNSiteCustomSortRepository turSNSiteCustomSortRepository,
            TurSearchPipelineObservation pipelineObservation,
            com.viglet.turing.searchengine.TurSEInstancePluginTypes seInstancePluginTypes) {
        this.seInstancePluginTypes = seInstancePluginTypes;
        this.turSNSiteRepository = turSNSiteRepository;
        this.turSNSiteFieldExtRepository = turSNSiteFieldExtRepository;
        this.turSNSiteFieldExtFacetRepository = turSNSiteFieldExtFacetRepository;
        this.turSNSiteCustomFacetRepository = turSNSiteCustomFacetRepository;
        this.turSNSiteLocaleRepository = turSNSiteLocaleRepository;
        this.turSNSiteCustomSortRepository = turSNSiteCustomSortRepository;
        this.pipelineObservation = pipelineObservation;
    }

    /**
     * Returns the snapshot for the given site/locale pair, building it on cache
     * miss. Returns {@link Optional#empty()} when the site does not exist; the
     * empty result itself is cached so repeated 404s do not roundtrip the DB.
     */
    @Cacheable(value = CACHE_NAME,
            key = "@turTenantCacheKey.scoped("
                    + "T(com.viglet.turing.sn.snapshot.TurSNSiteSearchSnapshotService)"
                    + ".cacheKey(#siteName, #locale))")
    public Optional<TurSNSiteSearchSnapshot> getSnapshot(String siteName, Locale locale) {
        // Reaching this method means the cache lookup missed — Spring's @Cacheable
        // proxy short-circuits hits before invoking the method.
        pipelineObservation.recordSnapshotOutcome(TurMeterNames.OUTCOME_MISS);
        // findByNameIgnoreCaseWithGenAi (not the plain findByNameIgnoreCase) so the
        // to-one turSNSiteGenAi graph is initialized while the session is open. The
        // snapshot caches the entity, so the T383 hybrid-ranking path that reads
        // turSNSiteGenAi on a cache hit would otherwise hit a detached LAZY proxy
        // (LazyInitializationException).
        return pipelineObservation.record(TurMeterNames.STAGE_SNAPSHOT_BUILD,
                () -> turSNSiteRepository.findByNameIgnoreCaseWithGenAi(siteName)
                        .map(site -> build(site, locale)));
    }

    /**
     * Composite cache key. Centralised here so callers (and the SpEL on
     * {@link #getSnapshot}) share the same shape: {@code lower(siteName):locale}.
     * A null locale collapses to {@code "*"} so endpoints that need only
     * site-level config (no facet labels) reuse the same cache slot.
     *
     * <p>
     * T895 / §LXVIII.4 — this is the <em>site-scoped</em> half of the key only. The
     * SN site name is unique per tenant, not globally, so the SpEL on
     * {@link #getSnapshot} wraps this in {@code @turTenantCacheKey.scoped(...)}; a
     * caller that builds the key itself must do the same.
     * </p>
     */
    public static String cacheKey(String siteName, Locale locale) {
        String name = StringUtils.lowerCase(siteName);
        String loc = locale == null ? "*" : locale.toString();
        return name + ":" + loc;
    }

    private TurSNSiteSearchSnapshot build(TurSNSite site, Locale locale) {
        List<TurSNSiteFieldExt> enabledFields = turSNSiteFieldExtRepository
                .findByTurSNSiteAndEnabled(site, 1);
        List<FieldExtView> enabledFieldViews = enabledFields.stream()
                .map(TurSNSiteSearchSnapshotService::toView)
                .toList();

        List<TurSNSiteCustomFacet> customFacets = enabledFields.isEmpty()
                ? Collections.emptyList()
                : turSNSiteCustomFacetRepository.findByFieldExtsWithDetails(enabledFields);

        // T898 / §LXXI.1 — projected here, while the session is still open, so the
        // cached value holds no lazy `items` collection and no back-reference.
        Map<String, List<CustomFacetView>> customFacetsByFieldId = customFacets.stream()
                .collect(Collectors.groupingBy(cf -> cf.getTurSNSiteFieldExt().getId(),
                        Collectors.mapping(
                                cf -> new CustomFacetView(cf.getId(), cf.getName()),
                                Collectors.toList())));

        Set<String> fieldIdsWithCustomFacets = new HashSet<>(customFacetsByFieldId.keySet());

        // T898 / §LXXI.1 — projected in-session, locale + label only: those are
        // what TurSNFacetRenderer#groupLabel reads off the far end.
        Map<String, Set<FacetLabelView>> facetLabelsByFieldId = new HashMap<>();
        if (locale != null) {
            for (TurSNSiteFieldExt field : enabledFields) {
                facetLabelsByFieldId.put(field.getId(),
                        turSNSiteFieldExtFacetRepository
                                .findByTurSNSiteFieldExtAndLocale(field, locale).stream()
                                .map(f -> new FacetLabelView(f.getLocale(), f.getLabel()))
                                .collect(Collectors.toCollection(LinkedHashSet::new)));
            }
        }

        boolean hasHlFields = enabledFields.stream().anyMatch(f -> f.getHl() == 1);

        // T898 / §LXXI.1 — projected in-session; the two consumers that need the
        // entity for the plugin surface rebuild a transient one from this.
        List<LocaleView> allLocales = turSNSiteLocaleRepository
                .findByTurSNSiteOrderByPositionAsc(site).stream()
                .map(l -> new LocaleView(l.getLanguage(), l.getCore(), l.getPosition()))
                .toList();

        // T898 — findByTurSNSiteWithItems still fetch-joins `items`; the projection
        // drops them because no consumer reads them. Narrowing the query is a
        // separate change, and one this record now makes safe to make.
        List<CustomSortView> customSorts = turSNSiteCustomSortRepository
                .findByTurSNSiteWithItems(site).stream()
                .map(cs -> new CustomSortView(cs.getId(), cs.getName(), cs.getDescription()))
                .toList();

        String pluginType = resolvePluginType(site);

        return new TurSNSiteSearchSnapshot(
                TurSNSiteSearchSiteView.from(site, pluginType), locale, pluginType, hasHlFields,
                List.copyOf(enabledFieldViews), Set.copyOf(fieldIdsWithCustomFacets),
                Map.copyOf(customFacetsByFieldId), Map.copyOf(facetLabelsByFieldId),
                List.copyOf(allLocales), List.copyOf(customSorts));
    }

    /**
     * T898 / §LXXI.1 — every scalar, because the consumers hand this on rather
     * than read it (see {@link FieldExtView}). Paired with
     * {@link #toEntity(FieldExtView, TurSNSite)}, and both are covered by the
     * reflective round-trip test that makes a forgotten field a red run.
     */
    public static FieldExtView toView(TurSNSiteFieldExt field) {
        return new FieldExtView(field.getId(), field.getExternalId(), field.getName(),
                field.getDescription(), field.getFacetName(), field.getFacetRange(),
                field.getFacetType(), field.getFacetItemType(), field.getFacetSort(),
                field.getFacetPosition(), field.getSecondaryFacet(),
                field.getShowAllFacetItems(), field.getSnType(), field.getType(),
                field.getMultiValued(), field.getFacet(), field.getHl(), field.getMlt(),
                field.getEnabled(), field.getRequired(), field.getDefaultValue(),
                field.getSearchWeight(), field.getFoldByThesaurus());
    }

    /**
     * Rebuilds the transient entity the facet contract, the field DTO and the three
     * custom-facet finders all still take. The finders bind {@code IN :fieldExts}
     * by id, so a transient instance resolves exactly as the detached cached one
     * did. The site rides along because {@code TurSNSiteFieldExtDto} copies it.
     */
    public static TurSNSiteFieldExt toEntity(FieldExtView view, TurSNSite site) {
        return TurSNSiteFieldExt.builder()
                .id(view.id()).externalId(view.externalId()).name(view.name())
                .description(view.description()).facetName(view.facetName())
                .facetRange(view.facetRange()).facetType(view.facetType())
                .facetItemType(view.facetItemType()).facetSort(view.facetSort())
                .facetPosition(view.facetPosition()).secondaryFacet(view.secondaryFacet())
                .showAllFacetItems(view.showAllFacetItems()).snType(view.snType())
                .type(view.type()).multiValued(view.multiValued()).facet(view.facet())
                .hl(view.hl()).mlt(view.mlt()).enabled(view.enabled())
                .required(view.required()).defaultValue(view.defaultValue())
                .searchWeight(view.searchWeight())
                .foldByThesaurus(view.foldByThesaurus())
                .turSNSite(site)
                .build();
    }

    /** T1315 — the site names its SE instance by id; the plugin type is cached by id. */
    private String resolvePluginType(TurSNSite site) {
        return site.getTurSEInstanceId() == null
                ? com.viglet.turing.searchengine.TurSEInstancePluginTypes.DEFAULT_PLUGIN_TYPE
                : seInstancePluginTypes.of(site.getTurSEInstanceId());
    }
}

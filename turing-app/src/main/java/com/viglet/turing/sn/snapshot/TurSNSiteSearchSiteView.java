/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.sn.snapshot;

import java.io.Serial;
import java.io.Serializable;

import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.TurSNSiteApiAuthMode;
import com.viglet.turing.searchengine.TurSNSiteFacetSortEnum;
import com.viglet.turing.sn.persistence.model.genai.TurSNSiteGenAi;
import com.viglet.turing.sn.persistence.model.genai.TurSNKnowledgeBaseMode;
import com.viglet.turing.searchengine.TurSNSiteFacetFieldEnum;
import com.viglet.turing.sn.persistence.model.genai.TurSNRankingMode;

/**
 * The SN site as the cache holds it (T953 / §LXXI.7) — every scalar, plus the
 * three GenAI fields and the resolved plugin type its collaborators reach for.
 *
 * <p>This is the last of the snapshot's six components to stop being an entity.
 * Like {@code FieldExtView} it is a <strong>copy</strong> rather than a
 * narrowing, and for the same reason: its consumers do not read it, they hand it
 * to sixty-five parameters typed on {@code TurSNSite} across nine files, many of
 * which also serve indexing and console callers holding a managed instance.
 * {@link #toEntity()} rebuilds a transient one at that boundary so not one of
 * those signatures changes.
 *
 * <p>Two associations ride along as transients rather than entities:
 * <ul>
 *   <li>{@code turSNSiteGenAi} — {@code TurSNHybridRankingService} reads exactly
 *       eight fields off it ({@code knowledgeBaseMode}, {@code embeddingModelId},
 *       {@code snRankingMode}, T1103's {@code snSemanticRecall} +
 *       {@code snSemanticRecallMinScore}, and T1105's
 *       {@code snHybridVectorWeight} + {@code snEmbeddedFields}, T1449's
 *       {@code snHybridRankingExpressions}, T1453's
 *       {@code snDuplicateClustering} and T1454's {@code snHybridCandidateWindow}),
 *       so those are
 *       carried and the rest is not.</li>
 *   <li>{@code turSEInstanceId} — a plain id since T1315, carried as is;
 *       {@code TurSearchEnginePluginFactory#getPluginForSeInstance} turns it into the
 *       plugin type through the cached {@code TurSEInstancePluginTypes}, the same
 *       answer the snapshot records as {@code pluginType}. Nothing else on this path
 *       touches the SE instance — {@code TurSolrInstanceProcess} loads its own
 *       site by name, so the Solr client is not built from here.</li>
 * </ul>
 *
 * <p>The copy is proved rather than asserted: the reflective round-trip test in
 * {@code TurSNSiteSearchSnapshotServiceTest} populates every declared scalar and
 * compares every getter after the trip, so a column added to the entity without
 * being added here fails the suite instead of a request.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.4
 */
public record TurSNSiteSearchSiteView(
        String id, String tenantId, String name, String description, String icon,
        Integer rowsPerPage, Integer wildcardNoResults, Integer wildcardAlways,
        Integer exactMatch, Integer facet, Integer itemsPerFacet, Integer hl,
        String hlPre, String hlPost, Integer mlt,
        TurSNSiteFacetFieldEnum facetType, TurSNSiteFacetFieldEnum facetItemType,
        TurSNSiteFacetSortEnum facetSort, Integer thesaurus,
        String defaultField, String exactMatchField, String defaultTitleField,
        String defaultTextField, String defaultDescriptionField, String defaultDateField,
        String defaultImageField, String defaultURLField,
        Integer spellCheck, Integer spellCheckFixes, Integer spotlightWithResults,
        String searchTemplate, TurSNSiteApiAuthMode apiAuthMode, Integer relaxNoResults,
        Integer autocompleteTopTerms, Integer metricsMaskPersonalData, String timeZone,
        // T1475 — whether an import fills the facet labels an existing field lacks.
        Integer fillFacetLabelsOnImport,
        // T1479 — the fields that name one work, and the sources a fold prefers.
        String foldKeyFields, String foldSourceOrder,
        // T1353 — the T1319 lock version: without it the rebuilt site reads as unsaved,
        // and Hibernate refuses it as a query parameter (every search answered 500).
        Long version,
        // ---- the two associations, denormalised to what is read ----
        String genAiId, TurSNKnowledgeBaseMode knowledgeBaseMode, String embeddingModelId,
        TurSNRankingMode snRankingMode, boolean snSemanticRecall, Double snSemanticRecallMinScore,
        Double snHybridVectorWeight, String snEmbeddedFields,
        String seInstanceId, String pluginType,
        // T1449 — ranking expressions applied after hybrid fusion.
        boolean snHybridRankingExpressions,
        // T1453 — duplicate clustering on a hybrid search page.
        boolean snDuplicateClustering,
        // T1454 — the lexical results the hybrid stage reorders before the page is cut.
        int snHybridCandidateWindow) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** Projected in-session, while the two associations are still initialised. */
    public static TurSNSiteSearchSiteView from(TurSNSite site, String pluginType) {
        TurSNSiteGenAi genAi = site.getTurSNSiteGenAi();
        return new TurSNSiteSearchSiteView(
                site.getId(), site.getTenantId(), site.getName(), site.getDescription(),
                site.getIcon(), site.getRowsPerPage(), site.getWildcardNoResults(),
                site.getWildcardAlways(), site.getExactMatch(), site.getFacet(),
                site.getItemsPerFacet(), site.getHl(), site.getHlPre(), site.getHlPost(),
                site.getMlt(), site.getFacetType(), site.getFacetItemType(),
                site.getFacetSort(), site.getThesaurus(), site.getDefaultField(),
                site.getExactMatchField(), site.getDefaultTitleField(),
                site.getDefaultTextField(), site.getDefaultDescriptionField(),
                site.getDefaultDateField(), site.getDefaultImageField(),
                site.getDefaultURLField(), site.getSpellCheck(), site.getSpellCheckFixes(),
                site.getSpotlightWithResults(), site.getSearchTemplate(),
                site.getApiAuthMode(), site.getRelaxNoResults(), site.getAutocompleteTopTerms(),
                site.getMetricsMaskPersonalData(), site.getTimeZone(),
                site.getFillFacetLabelsOnImport(),
                site.getFoldKeyFields(), site.getFoldSourceOrder(),
                site.getVersion(),
                genAi == null ? null : genAi.getId(),
                genAi == null ? null : genAi.getKnowledgeBaseMode(),
                genAi == null ? null : genAi.getEmbeddingModelId(),
                genAi == null ? null : genAi.getSnRankingMode(),
                genAi != null && genAi.isSnSemanticRecall(),
                genAi == null ? null : genAi.getSnSemanticRecallMinScore(),
                genAi == null ? null : genAi.getSnHybridVectorWeight(),
                genAi == null ? null : genAi.getSnEmbeddedFields(),
                site.getTurSEInstanceId(),
                pluginType,
                genAi != null && genAi.isSnHybridRankingExpressions(),
                genAi != null && genAi.isSnDuplicateClustering(),
                genAi == null ? 0 : genAi.getSnHybridCandidateWindow());
    }

    /**
     * A transient {@code TurSNSite} for the collaborators typed on it. Its nine
     * lazy collections are empty rather than proxies, which is why this cannot
     * regress anything: on the cached instance they threw.
     */
    public TurSNSite toEntity() {
        TurSNSite site = new TurSNSite();
        site.setId(id);
        site.setTenantId(tenantId);
        site.setName(name);
        site.setDescription(description);
        site.setIcon(icon);
        site.setRowsPerPage(rowsPerPage);
        site.setWildcardNoResults(wildcardNoResults);
        site.setWildcardAlways(wildcardAlways);
        site.setExactMatch(exactMatch);
        site.setFacet(facet);
        site.setItemsPerFacet(itemsPerFacet);
        site.setHl(hl);
        site.setHlPre(hlPre);
        site.setHlPost(hlPost);
        site.setMlt(mlt);
        site.setFacetType(facetType);
        site.setFacetItemType(facetItemType);
        site.setFacetSort(facetSort);
        site.setThesaurus(thesaurus);
        site.setDefaultField(defaultField);
        site.setExactMatchField(exactMatchField);
        site.setDefaultTitleField(defaultTitleField);
        site.setDefaultTextField(defaultTextField);
        site.setDefaultDescriptionField(defaultDescriptionField);
        site.setDefaultDateField(defaultDateField);
        site.setDefaultImageField(defaultImageField);
        site.setDefaultURLField(defaultURLField);
        site.setSpellCheck(spellCheck);
        site.setSpellCheckFixes(spellCheckFixes);
        site.setSpotlightWithResults(spotlightWithResults);
        site.setSearchTemplate(searchTemplate);
        site.setApiAuthMode(apiAuthMode);
        site.setRelaxNoResults(relaxNoResults);
        site.setAutocompleteTopTerms(autocompleteTopTerms);
        site.setMetricsMaskPersonalData(metricsMaskPersonalData);
        site.setFillFacetLabelsOnImport(fillFacetLabelsOnImport);
        site.setFoldKeyFields(foldKeyFields);
        site.setFoldSourceOrder(foldSourceOrder);
        site.setTimeZone(timeZone);
        site.setVersion(version);
        site.setTurSNSiteGenAi(genAiOrNull());
        site.setTurSEInstanceId(seInstanceId);
        return site;
    }

    private TurSNSiteGenAi genAiOrNull() {
        if (genAiId == null && knowledgeBaseMode == null && embeddingModelId == null
                && snRankingMode == null) {
            return null;
        }
        TurSNSiteGenAi genAi = new TurSNSiteGenAi();
        genAi.setId(genAiId);
        genAi.setKnowledgeBaseMode(knowledgeBaseMode);
        genAi.setEmbeddingModelId(embeddingModelId);
        genAi.setSnRankingMode(snRankingMode);
        genAi.setSnSemanticRecall(snSemanticRecall);
        genAi.setSnSemanticRecallMinScore(snSemanticRecallMinScore);
        genAi.setSnHybridVectorWeight(snHybridVectorWeight);
        genAi.setSnEmbeddedFields(snEmbeddedFields);
        genAi.setSnHybridRankingExpressions(snHybridRankingExpressions);
        genAi.setSnDuplicateClustering(snDuplicateClustering);
        genAi.setSnHybridCandidateWindow(snHybridCandidateWindow);
        return genAi;
    }

}

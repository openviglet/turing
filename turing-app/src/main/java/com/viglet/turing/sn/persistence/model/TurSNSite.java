/*
 * Copyright (C) 2016-2022 the original author or authors. 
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
package com.viglet.turing.sn.persistence.model;

import com.viglet.turing.searchengine.TurSNSiteFacetSortEnum;

import java.io.Serial;
import java.io.Serializable;
import java.util.HashSet;
import java.util.Set;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.viglet.turing.searchengine.TurSNSiteFacetFieldEnum;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteField;
import com.viglet.turing.sn.persistence.model.searchrule.TurSNSiteSearchRule;
import com.viglet.turing.sn.persistence.model.sort.TurSNSiteCustomSort;
import com.viglet.turing.sn.persistence.model.field.TurSNSiteFieldExt;
import com.viglet.turing.sn.persistence.model.genai.TurSNSiteGenAi;
import com.viglet.turing.sn.persistence.model.locale.TurSNSiteLocale;
import com.viglet.turing.sn.persistence.model.merge.TurSNSiteMergeProviders;
import com.viglet.turing.sn.persistence.model.metric.TurSNSiteMetricAccess;
import com.viglet.turing.sn.persistence.model.ranking.TurSNRankingExpression;
import com.viglet.turing.sn.persistence.model.spotlight.TurSNSiteSpotlight;
import com.viglet.core.jpa.VigletAssignableUuidGenerator;
import com.viglet.turing.sn.snapshot.TurSNSearchCacheEvictionListener;
import com.viglet.turing.sn.snapshot.TurSNSiteSnapshotEvictionListener;
import com.viglet.turing.auth.security.TurAuditable;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * The persistent class for the TurSNSite database table.
 * 
 */
@Getter
@Setter
@Entity
@Table(name = "sn_site")
@JsonIgnoreProperties({ "turSNSiteFields", "turSNSiteFieldExts", "turSNSiteSpotlights",
		"turSNSiteLocales", "turSNSiteMetricAccesses", "turSNRankingExpressions", "turSNSiteMergeProviders",
		"turSNSiteCustomSorts", "turSNSiteSearchRules" })
@EntityListeners({ AuditingEntityListener.class, TurSNSiteSnapshotEvictionListener.class,
		TurSNSearchCacheEvictionListener.class })
public class TurSNSite extends TurAuditable<String> implements Serializable {

	@Serial
	private static final long serialVersionUID = 1L;

	@Id
	@VigletAssignableUuidGenerator
	@Column(name = "id", updatable = false, nullable = false)
	private String id;

	/**
	 * T1319 — optimistic-lock version: a console save made from an older version
	 * is refused (409) instead of overwriting a change it never saw. A wrapper, so
	 * an imported site built with its exported id is persisted, not merged.
	 */
	@jakarta.persistence.Version
	@Column(name = "version")
	private Long version;

	/**
	 * T1353 — a site that stands for an existing row by its id alone, to bind as a
	 * query parameter or to point a child's foreign key at (T1355). Since
	 * {@link #version} is a wrapper, a site with a null version reads as unsaved,
	 * and Hibernate refuses an unsaved entity in either place; any version marks it
	 * as existing, and only the id is used. Never save or merge one: the version is
	 * not the row's.
	 *
	 * @param id the site's id
	 * @return a detached site carrying only {@code id}
	 */
	public static TurSNSite reference(String id) {
		TurSNSite site = new TurSNSite();
		site.setId(id);
		site.setVersion(0L);
		return site;
	}

	/**
	 * T1355 — the site a request body names for a child (a spotlight, a merge
	 * provider), as a {@link #reference(String)}: Jackson builds that body's site
	 * from its id alone, with no version. With no site in the body, the
	 * {@code fallbackId} (the path's site); {@code null} when neither names one.
	 *
	 * @param fromBody   the site the request body carried, or {@code null}
	 * @param fallbackId the site id to use when the body names none
	 * @return a reference to the named site, or {@code null}
	 */
	public static TurSNSite referenceTo(TurSNSite fromBody, String fallbackId) {
		String id = fromBody != null && fromBody.getId() != null ? fromBody.getId() : fallbackId;
		return id == null ? null : reference(id);
	}

	/**
	 * T260 / §XIV.2.4 — multi-tenancy discriminator. Hibernate's native
	 * {@code @TenantId} stamps this on insert from the
	 * {@code CurrentTenantIdentifierResolver} (which reads
	 * {@code TurTenantContext}) and adds {@code WHERE tenantId = ?} to every
	 * read automatically. The field is Hibernate-managed (not set by callers).
	 * When {@code turing.tenancy.enabled=false} the resolver always yields
	 * {@code DEFAULT}, so this is a constant and single-tenant behaviour is
	 * unchanged. <strong>Pilot entity</strong> for the fan-out in T261.
	 */
	@org.hibernate.annotations.TenantId
	@Column(name = "tenantId", length = 40)
	private String tenantId;

	@Column(nullable = false, length = 50)
	private String name;

	@Column(nullable = true, length = 500)
	private String description;

	@Column(length = 150)
	private String icon;

	/**
	 * Number of results per page
	 */
	@Column
	private Integer rowsPerPage = 10;

	@Column
	private Integer wildcardNoResults = 0;

	@Column
	private Integer wildcardAlways = 0;

	/**
	 * T1176 — when 1, a search that found nothing with every word required is
	 * retried with the locale's stop words dropped and the remaining words ORed
	 * under a minimum-should-match, after the wildcard retry. Off by default.
	 */
	@Column(name = "relaxNoResults")
	private Integer relaxNoResults = 0;

	/**
	 * T1246 — when 1, autocomplete also suggests the site's most searched terms
	 * (those whose searches found results) after the index's own suggestions.
	 * Off by default.
	 */
	@Column(name = "autocompleteTopTerms")
	private Integer autocompleteTopTerms = 0;

	/**
	 * T1475 — when 1, an import's attribute spec fills the facet labels an existing
	 * field lacks (never one already set), so a connector's titles learned after the
	 * first run reach the site. Off by default.
	 */
	@Column(name = "fillFacetLabelsOnImport")
	private Integer fillFacetLabelsOnImport = 0;

	/**
	 * T1479 — the fields whose value names one work, comma-separated and in
	 * order ({@code work_id,url}): results on a page that share the first
	 * non-blank one fold into one. {@code null} or blank folds nothing.
	 */
	@Column(name = "foldKeyFields", length = 500)
	private String foldKeyFields;

	/**
	 * T1479 — the {@code source_apps} values a fold prefers as its head,
	 * comma-separated, first wins; an unlisted source comes after them.
	 */
	@Column(name = "foldSourceOrder", length = 500)
	private String foldSourceOrder;

	/**
	 * T1329 — whether personal data (an e-mail, a CPF or CNPJ, a long digit run) is
	 * masked in this site's stored search terms: {@code 1} masks, {@code 0} keeps the
	 * term as typed (a bookstore's ISBN searches), {@code null} follows
	 * {@code turing.search.metrics.mask-personal-data}.
	 */
	@Column(name = "metricsMaskPersonalData")
	private Integer metricsMaskPersonalData;

	/**
	 * T1330 — the site's time zone, an IANA id ({@code America/Sao_Paulo}): what
	 * "today", "tomorrow" and "this weekend" mean in filters read from a sentence.
	 * {@code null} keeps the server's zone.
	 */
	@Column(name = "timeZone", length = 64)
	private String timeZone;

	@Column
	private Integer exactMatch = 0;

	@Column
	private Integer facet;

	@Column
	private Integer itemsPerFacet;

	@Column
	private Integer hl;

	@Column(length = 50)
	private String hlPre;

	@Column(length = 50)
	private String hlPost;

	@Column
	private Integer mlt;

	@Column
	private TurSNSiteFacetFieldEnum facetType = TurSNSiteFacetFieldEnum.AND;

	@Column
	private TurSNSiteFacetFieldEnum facetItemType = TurSNSiteFacetFieldEnum.AND;

	@Column
	private TurSNSiteFacetSortEnum facetSort = TurSNSiteFacetSortEnum.COUNT;

	@Column
	private Integer thesaurus = 0;

	@Column
	private String defaultField;

	@Column
	private String exactMatchField;

	@Column
	private String defaultTitleField;

	@Column
	private String defaultTextField;

	@Column
	private String defaultDescriptionField;

	@Column
	private String defaultDateField;

	@Column
	private String defaultImageField;

	@Column
	private String defaultURLField;

	@Column
	private Integer spellCheck;

	@Column
	private Integer spellCheckFixes;

	@Column
	private Integer spotlightWithResults;

	@Column(length = 255)
	private String searchTemplate;

	/**
	 * T233 / §VII.6.h — whether the visitor-facing API of this site is open or
	 * requires a Turing-registered API key (Dev Token). Persisted as a String
	 * (per the project enum convention) and defaults to {@link
	 * TurSNSiteApiAuthMode#PUBLIC} so existing sites stay open.
	 *
	 * @since 2026.3.1
	 */
	@Enumerated(EnumType.STRING)
	@Column(name = "apiAuthMode", length = 16)
	private TurSNSiteApiAuthMode apiAuthMode = TurSNSiteApiAuthMode.PUBLIC;

	/**
	 * T1315 — the search-engine instance, by id: it belongs to the searchengine
	 * module, whose {@code TurSEInstanceRepository} loads it. Same column as the
	 * association it replaces, so the schema is unchanged.
	 */
	@Column(name = "se_instance_id", nullable = false, length = 36)
	private String turSEInstanceId;

	@OneToOne(fetch = FetchType.LAZY)
	private TurSNSiteGenAi turSNSiteGenAi;

	@OneToMany(mappedBy = "turSNSite", orphanRemoval = true, fetch = FetchType.LAZY, cascade = CascadeType.ALL)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private Set<TurSNSiteField> turSNSiteFields = new HashSet<>();

	@OneToMany(mappedBy = "turSNSite", orphanRemoval = true, fetch = FetchType.LAZY, cascade = CascadeType.ALL)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private Set<TurSNSiteFieldExt> turSNSiteFieldExts = new HashSet<>();

	@OneToMany(mappedBy = "turSNSite", orphanRemoval = true, fetch = FetchType.LAZY, cascade = CascadeType.ALL)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private Set<TurSNSiteSpotlight> turSNSiteSpotlights = new HashSet<>();

	@OneToMany(mappedBy = "turSNSite", orphanRemoval = true, fetch = FetchType.LAZY, cascade = CascadeType.ALL)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private Set<TurSNSiteLocale> turSNSiteLocales = new HashSet<>();

	@OneToMany(mappedBy = "turSNSite", orphanRemoval = true, fetch = FetchType.LAZY, cascade = CascadeType.ALL)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private Set<TurSNSiteMetricAccess> turSNSiteMetricAccesses = new HashSet<>();

	@OneToMany(mappedBy = "turSNSite", orphanRemoval = true, fetch = FetchType.LAZY, cascade = CascadeType.ALL)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private Set<TurSNRankingExpression> turSNRankingExpressions = new HashSet<>();

	@OneToMany(mappedBy = "turSNSite", orphanRemoval = true, fetch = FetchType.LAZY, cascade = CascadeType.ALL)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private Set<TurSNSiteMergeProviders> turSNSiteMergeProviders = new HashSet<>();

	@OneToMany(mappedBy = "turSNSite", orphanRemoval = true, fetch = FetchType.LAZY, cascade = CascadeType.ALL)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private Set<TurSNSiteCustomSort> turSNSiteCustomSorts = new HashSet<>();

	@OneToMany(mappedBy = "turSNSite", orphanRemoval = true, fetch = FetchType.LAZY, cascade = CascadeType.ALL)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private Set<TurSNSiteSearchRule> turSNSiteSearchRules = new HashSet<>();

}

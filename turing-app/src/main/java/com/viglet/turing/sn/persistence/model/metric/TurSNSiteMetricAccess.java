/*
 * Copyright (C) 2016-2022 the original author or authors.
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

package com.viglet.turing.sn.persistence.model.metric;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import org.hibernate.annotations.Fetch;

import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.repository.metric.TurSNSiteMetricTerms;
import com.viglet.core.jpa.VigletAssignableUuidGenerator;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * The persistent class for the turSNSiteMetric database table.
 * 
 * @author Alexandre Oliveira
 * @since 0.3.6
 */
@Getter
@Entity
@Table(name = "sn_site_metric_access")
public class TurSNSiteMetricAccess implements Serializable {
	@Serial
	private static final long serialVersionUID = 1L;

	@Setter
	@Id
	@VigletAssignableUuidGenerator
	@Column(name = "id", updatable = false, nullable = false)
	private String id;

	@Setter
	@Column(length = 50)
	private String userId;

	@Setter
	private Instant accessDate;

	@Column
	private String term;

	@Column
	private String sanatizedTerm;

	@Setter
	@ElementCollection
	@Fetch(org.hibernate.annotations.FetchMode.JOIN)
	@CollectionTable(name = "sn_site_metric_access_trs", joinColumns = @JoinColumn(name = "tr_id"))
	private Set<String> targetingRules = new HashSet<>();

	@Setter
	@Column
	private Locale language;

	// bi-directional many-to-one association to TurSNSite
	@Setter
	@ManyToOne
	@JoinColumn(name = "sn_site_id", nullable = false)
	private TurSNSite turSNSite;

	@Setter
	private long numFound;

	/**
	 * T1133 — the partition of a shared site ({@code field=value}) the request's
	 * API key was bound to, or {@code null}.
	 */
	@Setter
	@Column(length = 512)
	private String partitionKey;

	/**
	 * T1388 — where the search came from, as the page that started it said
	 * ({@code 404}), cleaned by {@link TurSNSearchOrigin#clean}; {@code null} for a
	 * search that said nothing, which is one a visitor typed.
	 */
	@Setter
	@Column(length = TurSNSearchOrigin.MAX_LENGTH)
	private String origin;

	public void setTerm(String term) {
		// T1244 — capped to the column, so a long query never fails the search that logs it.
		// T1298 — the writer masks personal data first (T1329: by its site's setting).
		this.term = TurSNSiteMetricTerms.cap(term);
		// T1179 — diacritics dropped, never a letter: a Cyrillic or CJK search keeps its key.
		this.sanatizedTerm = TurSNSiteMetricTerms.cap(TurSNSiteMetricTerms.fold(this.term));
	}

}

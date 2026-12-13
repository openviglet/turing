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
package com.viglet.turing.searchengine.result;

import lombok.*;
import lombok.experimental.Tolerate;

import java.util.List;
import java.util.Map;

import com.viglet.turing.commons.se.passage.TurSEPassage;
import com.viglet.turing.commons.sn.bean.TurSNDuplicateCluster;

@Builder
@Data
public class TurSEResult {
	private Map<String, Object> fields;

	/**
	 * T389 / §XX.9 — optional "why this result ranked here" breakdown
	 * (lexical/semantic/fused/final ranks, RRF score, reranker delta), populated
	 * only by the hybrid ranking pipeline. Kept separate from {@link #fields} so
	 * it is never confused with a search-engine field. {@code null} on the legacy
	 * (lexical-only) path.
	 */
	private Map<String, Object> rankingExplanation;

	/**
	 * T390 / §XX.10 — optional cluster of near-identical documents (the same
	 * real-world entity from many sources) attached inline on hybrid sites with
	 * duplicate clustering on, or (T1479) the results a key fold put under this
	 * one. {@code null} when the result has no duplicate.
	 */
	private TurSNDuplicateCluster duplicateCluster;

	/**
	 * T1044 / §XX.21 — optional sub-document passages the engine matched, most
	 * relevant first. Populated only by an engine that returns chunk-level hits
	 * and only when asked — today Adobe AEM Content AI with
	 * {@code turing.content-ai.include-chunks} — so it is {@code null} on every
	 * engine whose index Turing filled itself, where the caller can re-chunk the
	 * document body instead.
	 *
	 * <p>Kept apart from {@link #fields} for the same reason
	 * {@link #rankingExplanation} is: a passage is not a field of the document,
	 * and merging it into the map would make it indistinguishable from one the
	 * source actually declared. {@link com.viglet.turing.commons.se.passage.TurSEPassage}
	 * explains why it is also not a highlight.
	 */
	private List<TurSEPassage> passages;

	/**
	 * T1479 — the other documents an engine collapsed into this one because they
	 * carry the same value of the collapse field, best-ranked first. Filled only
	 * by an engine that collapses (Solr, Elasticsearch) and only when the search
	 * asked for it; the SN layer folds them into {@link #duplicateCluster}.
	 */
	private List<TurSEResult> collapsedMembers;

	@Tolerate
	TurSEResult() {}
}

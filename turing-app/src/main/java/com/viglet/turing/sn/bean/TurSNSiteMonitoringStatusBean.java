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
package com.viglet.turing.sn.bean;

import lombok.Getter;
import lombok.Setter;

/**
 * 
 * @author Alexandre Oliveira
 * 
 * @since 0.3.6
 *
 */
@Getter
@Setter
public class TurSNSiteMonitoringStatusBean {
	/**
	 * Indexing batches not finished yet, for every site: the queue is the broker's,
	 * not this site's. Since T1435 it counts the batch the listener holds, so 0 means
	 * the indexing has caught up.
	 */
	private int queue;
	/** T1416 - import batches whose RAG embedding has not finished (every site, as {@code queue} is). */
	private int embeddingQueue;
	/** T1436 - this site's documents still on the indexing queue, the batch in progress included. */
	private long queuedDocuments;
	/** T1436 - this site's documents whose RAG embedding has not finished. */
	private long embeddingDocuments;
	private int documents;
	/** When false, the search engine was unreachable (circuit breaker open or error) and {@code documents} is best-effort/partial. */
	private boolean searchEngineAvailable = true;
	/** T1343 - field values the engine dropped from this site's documents in the last 24 hours. */
	private long droppedValues;
	/** T1343 - documents of this site the engine refused in the last 24 hours. */
	private long refusedDocuments;
	/**
	 * T1434 - indexed documents with text and no RAG chunk, as the last count found
	 * them (the console's check, the API or the opt-in schedule); null when none has
	 * run since startup. Read, never counted here: a count reads the whole store.
	 */
	private Integer ragMissing;
	/** T1434 - documents with no chunk and nothing to embed, from the same count. */
	private Integer ragEmpty;
	/** T1434 - when that count ran. */
	private java.time.Instant ragMissingCountedAt;
}

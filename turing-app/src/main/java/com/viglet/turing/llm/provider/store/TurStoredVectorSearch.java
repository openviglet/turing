/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.llm.provider.store;

import java.util.List;
import java.util.Optional;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.filter.Filter;

/**
 * T1453 — what a vector store offers beyond Spring AI's {@code VectorStore},
 * which can only search by a query text it embeds itself: the vector it already
 * holds for a point, read by id, and a neighbour search from a vector the caller
 * has. Together they let a neighbour lookup for an indexed document embed nothing,
 * and several seeds embed in one batched call where a point has no vector yet.
 *
 * <p>A store that does not implement it keeps the text search, one embed per seed.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public interface TurStoredVectorSearch {

    /** The vector stored for the point {@code id}, or empty when there is no such point. */
    Optional<float[]> storedVector(String id);

    /**
     * Up to {@code topK} points nearest {@code vector}, most similar first, each at
     * or above {@code similarityThreshold}, inside {@code filter} when one is given.
     */
    List<Document> similaritySearch(float[] vector, int topK, double similarityThreshold,
            Filter.Expression filter);
}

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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.ai.document.Document;
import org.springframework.ai.document.DocumentMetadata;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.milvus.MilvusVectorStore;
import org.springframework.util.StringUtils;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;

import io.milvus.client.MilvusServiceClient;
import io.milvus.common.clientenum.ConsistencyLevelEnum;
import io.milvus.grpc.QueryResults;
import io.milvus.grpc.SearchResults;
import io.milvus.param.MetricType;
import io.milvus.param.R;
import io.milvus.param.dml.QueryParam;
import io.milvus.param.dml.SearchParam;
import io.milvus.response.QueryResultsWrapper;
import io.milvus.response.SearchResultsWrapper;
import lombok.extern.slf4j.Slf4j;

/**
 * T1458 — Spring AI's {@link MilvusVectorStore} with {@link TurStoredVectorSearch}:
 * the embedding a point holds, read with a {@code query} by its id, and a
 * {@code search} from a vector the caller has, so a neighbour lookup for an indexed
 * document embeds nothing. The search mirrors Spring AI's own: the same output
 * fields, filter translation and score-to-similarity rule.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
@Slf4j
public class TurMilvusVectorStore extends MilvusVectorStore implements TurStoredVectorSearch {

    private static final Gson GSON = new Gson();

    private final MilvusServiceClient client;
    private final String collectionName;
    private final MetricType metricType;

    /**
     * @param builder        the configured Spring AI builder, which this store is built from
     * @param client         the client the builder was given
     * @param collectionName the collection the builder was given
     * @param metricType     the metric the builder was given, {@code null} for Spring AI's
     *                       default ({@code COSINE})
     */
    public TurMilvusVectorStore(Builder builder, MilvusServiceClient client, String collectionName,
            MetricType metricType) {
        super(builder);
        this.client = client;
        this.collectionName = collectionName;
        this.metricType = metricType == null ? MetricType.COSINE : metricType;
    }

    @Override
    public Optional<float[]> storedVector(String id) {
        if (!StringUtils.hasText(id)) {
            return Optional.empty();
        }
        try {
            R<QueryResults> response = client.query(QueryParam.newBuilder()
                    .withDatabaseName(DEFAULT_DATABASE_NAME)
                    .withCollectionName(collectionName)
                    .withConsistencyLevel(ConsistencyLevelEnum.STRONG)
                    .withExpr(DOC_ID_FIELD_NAME + " in [\"" + escape(id) + "\"]")
                    .withOutFields(List.of(EMBEDDING_FIELD_NAME))
                    .withLimit(1L)
                    .build());
            if (response.getException() != null || response.getData() == null) {
                return Optional.empty();
            }
            List<?> vectors = new QueryResultsWrapper(response.getData()).getFieldWrapper(EMBEDDING_FIELD_NAME)
                    .getFieldData();
            return vectors.isEmpty() ? Optional.empty() : Optional.ofNullable(toArray(vectors.getFirst()));
        } catch (RuntimeException e) {
            log.warn("[Milvus] stored vector of '{}' in '{}' not read: {}", id, collectionName, e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public List<Document> similaritySearch(float[] vector, int topK, double similarityThreshold,
            Filter.Expression filter) {
        if (vector == null || vector.length == 0 || topK <= 0) {
            return List.of();
        }
        try {
            String expr = filter == null ? "" : filterExpressionConverter.convertExpression(filter);
            List<Float> values = new ArrayList<>(vector.length);
            for (float value : vector) {
                values.add(value);
            }
            SearchParam.Builder search = SearchParam.newBuilder()
                    .withDatabaseName(DEFAULT_DATABASE_NAME)
                    .withCollectionName(collectionName)
                    .withConsistencyLevel(ConsistencyLevelEnum.STRONG)
                    .withMetricType(metricType)
                    .withOutFields(List.of(DOC_ID_FIELD_NAME, CONTENT_FIELD_NAME, METADATA_FIELD_NAME))
                    .withTopK(topK)
                    .withFloatVectors(List.of(values))
                    .withVectorFieldName(EMBEDDING_FIELD_NAME);
            if (StringUtils.hasText(expr)) {
                search.withExpr(expr);
            }
            R<SearchResults> response = client.search(search.build());
            if (response.getException() != null || response.getData() == null) {
                log.warn("[Milvus] vector search in '{}' failed: {}", collectionName,
                        response.getException() == null ? "no data" : response.getException().getMessage());
                return List.of();
            }
            List<Document> documents = new ArrayList<>();
            for (QueryResultsWrapper.RowRecord row : new SearchResultsWrapper(response.getData().getResults())
                    .getRowRecords(0)) {
                double similarity = similarity(row);
                if (similarity >= similarityThreshold) {
                    documents.add(toDocument(row, similarity));
                }
            }
            return documents;
        } catch (RuntimeException e) {
            log.warn("[Milvus] vector search in '{}' failed: {}", collectionName, e.getMessage());
            return List.of();
        }
    }

    /** As Spring AI reads a score: a similarity for IP and COSINE, a distance otherwise. */
    private double similarity(QueryResultsWrapper.RowRecord row) {
        float score = ((Number) row.get("score")).floatValue();
        return metricType == MetricType.IP || metricType == MetricType.COSINE ? score : 1 - score;
    }

    private static Document toDocument(QueryResultsWrapper.RowRecord row, double similarity) {
        Map<String, Object> metadata = new HashMap<>();
        Object raw = row.get(METADATA_FIELD_NAME);
        if (raw instanceof JsonObject json) {
            Map<String, Object> parsed = GSON.fromJson(json, new TypeToken<Map<String, Object>>() {
            }.getType());
            if (parsed != null) {
                metadata.putAll(parsed);
            }
        }
        // As Spring AI's own search writes it: the similarity, under its distance key.
        metadata.put(DocumentMetadata.DISTANCE.value(), (float) similarity);
        Object content = row.get(CONTENT_FIELD_NAME);
        return Document.builder()
                .id(String.valueOf(row.get(DOC_ID_FIELD_NAME)))
                .text(content == null ? "" : content.toString())
                .metadata(metadata)
                .score(similarity)
                .build();
    }

    private static float[] toArray(Object value) {
        if (!(value instanceof List<?> list) || list.isEmpty()) {
            return null;
        }
        float[] vector = new float[list.size()];
        for (int i = 0; i < list.size(); i++) {
            vector[i] = ((Number) list.get(i)).floatValue();
        }
        return vector;
    }

    private static String escape(String id) {
        return id.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}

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

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.postgresql.util.PGobject;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.StringUtils;

import com.pgvector.PGvector;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * T1458 — Spring AI's {@link PgVectorStore} with {@link TurStoredVectorSearch}: the
 * embedding a row holds, read by id, and a neighbour search from a vector the
 * caller has, so a neighbour lookup for an indexed document embeds nothing. The
 * search is Spring AI's own: its distance type's SQL template and its filter
 * translation, with the vector bound where it binds the query's embedding.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
@Slf4j
public class TurPgVectorStore extends PgVectorStore implements TurStoredVectorSearch {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final JdbcTemplate jdbcTemplate;
    private final String qualifiedTableName;

    /**
     * @param builder            the configured Spring AI builder, which this store is built from
     * @param jdbcTemplate       the template the builder was given
     * @param schemaName         the store's schema
     * @param tableName          the store's table, already sanitized
     */
    public TurPgVectorStore(PgVectorStoreBuilder builder, JdbcTemplate jdbcTemplate, String schemaName,
            String tableName) {
        super(builder);
        this.jdbcTemplate = jdbcTemplate;
        this.qualifiedTableName = schemaName + "." + tableName;
    }

    @Override
    public Optional<float[]> storedVector(String id) {
        if (!StringUtils.hasText(id)) {
            return Optional.empty();
        }
        try {
            UUID uuid = asUuid(id);
            List<String> rows = uuid != null
                    ? jdbcTemplate.queryForList("SELECT embedding::text FROM " + qualifiedTableName
                            + " WHERE id = ? LIMIT 1", String.class, uuid)
                    : jdbcTemplate.queryForList("SELECT embedding::text FROM " + qualifiedTableName
                            + " WHERE id::text = ? LIMIT 1", String.class, id);
            return rows.isEmpty() ? Optional.empty() : Optional.ofNullable(parseVector(rows.getFirst()));
        } catch (RuntimeException e) {
            log.warn("[PgVector] stored vector of '{}' in '{}' not read: {}", id, qualifiedTableName,
                    e.getMessage());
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
            String nativeFilter = filter == null ? "" : filterExpressionConverter.convertExpression(filter);
            String jsonPathFilter = StringUtils.hasText(nativeFilter)
                    ? " AND metadata::jsonb @@ '" + nativeFilter + "'::jsonpath "
                    : "";
            PGvector embedding = new PGvector(vector);
            String sql = String.format(getDistanceType().similaritySearchSqlTemplate, qualifiedTableName,
                    jsonPathFilter);
            return jdbcTemplate.query(sql, (rs, rowNum) -> toDocument(rs), embedding, embedding,
                    1 - similarityThreshold, topK);
        } catch (RuntimeException e) {
            log.warn("[PgVector] vector search in '{}' failed: {}", qualifiedTableName, e.getMessage());
            return List.of();
        }
    }

    /** As Spring AI maps a row: its id, content and metadata, scored 1 − distance. */
    private static Document toDocument(ResultSet rs) throws SQLException {
        PGobject metadata = rs.getObject("metadata", PGobject.class);
        Map<String, Object> values = metadata == null || metadata.getValue() == null ? Map.of()
                : JSON.readValue(metadata.getValue(), new TypeReference<Map<String, Object>>() {
                });
        double distance = rs.getDouble("distance");
        values = new java.util.HashMap<>(values);
        values.put("distance", distance);
        return Document.builder()
                .id(rs.getString("id"))
                .text(rs.getString("content"))
                .metadata(values)
                .score(1.0 - distance)
                .build();
    }

    /** pgvector's text form, {@code [0.1,0.2,...]}, as floats; {@code null} for an empty one. */
    static float[] parseVector(String text) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        String body = text.trim();
        if (body.startsWith("[")) {
            body = body.substring(1);
        }
        if (body.endsWith("]")) {
            body = body.substring(0, body.length() - 1);
        }
        if (body.isBlank()) {
            return null;
        }
        String[] parts = body.split(",");
        float[] vector = new float[parts.length];
        for (int i = 0; i < parts.length; i++) {
            vector[i] = Float.parseFloat(parts[i].trim());
        }
        return vector;
    }

    private static UUID asUuid(String id) {
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}

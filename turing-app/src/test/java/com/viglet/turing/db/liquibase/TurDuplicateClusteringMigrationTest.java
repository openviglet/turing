/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.db.liquibase;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;

/**
 * T1453 — the changeset that gives duplicate clustering its own switch copies the
 * site's MoreLikeThis flag into it once, so a site that clustered before the
 * upgrade still does, and a site without MoreLikeThis does not start to.
 *
 * <p>The master changelog is applied to a throwaway H2 (as
 * {@link TurPersonaAudienceApplyLogMigrationTest} does), then this one changeset is
 * rewound with rows in place: its column dropped and its record forgotten, so the
 * second run is the upgrade of a database that holds sites.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurDuplicateClusteringMigrationTest {

    private static final String CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static final String CHANGESET = "v2026.3.8.4-sn-site-genai-duplicate-clustering";

    private final AtomicInteger filler = new AtomicInteger();

    private static String freshUrl() {
        return "jdbc:h2:mem:clustering_" + System.nanoTime()
                + ";DB_CLOSE_DELAY=-1;DATABASE_TO_UPPER=false"
                + ";CASE_INSENSITIVE_IDENTIFIERS=true";
    }

    @Test
    void theUpgradeTurnsClusteringOnExactlyWhereMoreLikeThisWasOn() throws Exception {
        String url = freshUrl();
        applyMasterChangelog(url);
        try (Connection connection = DriverManager.getConnection(url, "sa", "")) {
            // The fixture rows reference no search-engine instance: the changeset under
            // test reads only sn_site.mlt and the genAi link.
            try (Statement statement = connection.createStatement()) {
                statement.execute("SET REFERENTIAL_INTEGRITY FALSE");
            }
            insert(connection, "sn_site_genai", Map.of("id", "genai-mlt"));
            insert(connection, "sn_site_genai", Map.of("id", "genai-plain"));
            insert(connection, "sn_site", Map.of("id", "site-mlt", "mlt", 1, "turSNSiteGenAi_id", "genai-mlt"));
            insert(connection, "sn_site", Map.of("id", "site-plain", "mlt", 0, "turSNSiteGenAi_id", "genai-plain"));
            try (Statement statement = connection.createStatement()) {
                statement.execute("SET REFERENTIAL_INTEGRITY TRUE");
                statement.execute("ALTER TABLE sn_site_genai DROP COLUMN snDuplicateClustering");
                statement.execute("DELETE FROM DATABASECHANGELOG WHERE ID = '" + CHANGESET + "'");
            }
        }

        applyMasterChangelog(url);

        try (Connection connection = DriverManager.getConnection(url, "sa", "")) {
            assertThat(clustering(connection, "genai-mlt")).isTrue();
            assertThat(clustering(connection, "genai-plain")).isFalse();
        }
    }

    @Test
    void aFreshDatabaseHasTheSwitchOffAndReRunningIsANoOp() throws Exception {
        String url = freshUrl();
        applyMasterChangelog(url);
        applyMasterChangelog(url);
        try (Connection connection = DriverManager.getConnection(url, "sa", "")) {
            insert(connection, "sn_site_genai", Map.of("id", "genai-new"));
            assertThat(clustering(connection, "genai-new")).isFalse();
        }
    }

    private static boolean clustering(Connection connection, String genAiId) throws Exception {
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT snDuplicateClustering FROM sn_site_genai WHERE id = ?")) {
            select.setString(1, genAiId);
            try (ResultSet rs = select.executeQuery()) {
                assertThat(rs.next()).isTrue();
                return rs.getBoolean(1);
            }
        }
    }

    /**
     * Inserts a row with {@code values}, filling every other column that must hold
     * a value and has no default, so the test does not restate the table's schema.
     */
    private void insert(Connection connection, String table, Map<String, Object> values) throws Exception {
        Map<String, Object> row = new LinkedHashMap<>();
        values.forEach((name, value) -> row.put(name.toLowerCase(), value));
        List<String> names = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        try (ResultSet rs = connection.getMetaData().getColumns(null, null, table, null)) {
            while (rs.next()) {
                String name = rs.getString("COLUMN_NAME");
                Object given = row.get(name.toLowerCase());
                boolean required = rs.getInt("NULLABLE") == DatabaseMetaData.columnNoNulls
                        && rs.getString("COLUMN_DEF") == null;
                if (given != null || required) {
                    names.add(name);
                    params.add(given != null ? given : fill(rs.getInt("DATA_TYPE")));
                }
            }
        }
        String sql = "INSERT INTO " + table + " (" + String.join(", ", names) + ") VALUES ("
                + String.join(", ", names.stream().map(n -> "?").toList()) + ")";
        try (PreparedStatement insert = connection.prepareStatement(sql)) {
            for (int i = 0; i < params.size(); i++) {
                insert.setObject(i + 1, params.get(i));
            }
            insert.executeUpdate();
        }
    }

    private Object fill(int sqlType) {
        return switch (sqlType) {
            case Types.BOOLEAN, Types.BIT -> false;
            case Types.TINYINT, Types.SMALLINT, Types.INTEGER, Types.BIGINT, Types.DECIMAL, Types.NUMERIC,
                    Types.DOUBLE, Types.FLOAT, Types.REAL -> 0;
            case Types.DATE, Types.TIMESTAMP, Types.TIMESTAMP_WITH_TIMEZONE ->
                new java.sql.Timestamp(System.currentTimeMillis());
            default -> "fill-" + filler.incrementAndGet();
        };
    }

    private void applyMasterChangelog(String url) throws Exception {
        Connection connection = DriverManager.getConnection(url, "sa", "");
        Database database = DatabaseFactory.getInstance()
                .findCorrectDatabaseImplementation(new JdbcConnection(connection));
        try (Liquibase liquibase = new Liquibase(CHANGELOG, new ClassLoaderResourceAccessor(), database)) {
            liquibase.update("");
        }
    }
}

/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.system.cache;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.hazelcast.config.Config;
import com.hazelcast.config.JoinConfig;

/**
 * T1489 — which Hazelcast cluster a Turing node belongs to, so two unrelated
 * installations on one network never join each other by default, and the
 * replicas of one installation still do.
 *
 * <p>Hazelcast's own default is the cluster name {@code dev} with its
 * auto-detection join on: any two members that can reach each other's port 5701
 * form one cluster and share every map, which on a shared Docker network puts two
 * customers' caches in one cluster. Turing clusters on purpose too: ShedLock's
 * locks live in Hazelcast, so a node of a real cluster that stopped joining would
 * run every scheduled job itself. The rules, first match wins:
 * <ol>
 *   <li>A Hazelcast config file named in {@code spring.hazelcast.config} is used as
 *       written.</li>
 *   <li>{@code turing.cluster.name} ({@code TURING_CLUSTER_NAME}) names the cluster
 *       and keeps the join, as does Hazelcast's own {@code HZ_CLUSTERNAME}.</li>
 *   <li>On an embedded H2 database (the default) the node joins nothing: no other
 *       node can share a file database, so it is never a cluster.</li>
 *   <li>On any other database the cluster is named after the datasource URL, so the
 *       nodes sharing one database find each other and other installations do
 *       not.</li>
 * </ol>
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public final class TurHazelcastClusterPolicy {

    /** Hazelcast's own default cluster name. */
    static final String HAZELCAST_DEFAULT_NAME = "dev";
    static final String NAME_PREFIX = "turing-";

    /** How this node was configured, for the boot line and the health details. */
    public enum Mode {
        /** A config file named in {@code spring.hazelcast.config}, used as written. */
        EXPLICIT_CONFIG,
        /** A cluster name the operator declared. */
        DECLARED,
        /** An embedded database: joins nothing. */
        STANDALONE,
        /** Named after the shared datasource URL. */
        SHARED_DATABASE
    }

    private final String datasourceUrl;
    private final String declaredName;
    private final boolean explicitConfigFile;
    private final Map<String, String> environment;

    /**
     * @param datasourceUrl      {@code spring.datasource.url}
     * @param declaredName       {@code turing.cluster.name}, blank when not set
     * @param explicitConfigFile whether {@code spring.hazelcast.config} names a file
     * @param environment        the process environment, read for Hazelcast's own
     *                           {@code HZ_*} overrides
     */
    public TurHazelcastClusterPolicy(String datasourceUrl, String declaredName, boolean explicitConfigFile,
            Map<String, String> environment) {
        this.datasourceUrl = datasourceUrl == null ? "" : datasourceUrl.trim();
        this.declaredName = declaredName == null ? "" : declaredName.trim();
        this.explicitConfigFile = explicitConfigFile;
        this.environment = environment == null ? Map.of() : environment;
    }

    /** The mode {@link #apply(Config)} configures. */
    public Mode mode() {
        if (explicitConfigFile) {
            return Mode.EXPLICIT_CONFIG;
        }
        if (!declaredName.isEmpty() || hazelcastOverride("HZ_CLUSTERNAME")) {
            return Mode.DECLARED;
        }
        return embeddedDatabase(datasourceUrl) ? Mode.STANDALONE : Mode.SHARED_DATABASE;
    }

    /** Sets the cluster name and the join of {@code config} by {@link #mode()}; returns it. */
    public Mode apply(Config config) {
        Mode mode = mode();
        switch (mode) {
            case EXPLICIT_CONFIG -> {
                // used as written
            }
            case DECLARED -> {
                if (!declaredName.isEmpty()) {
                    config.setClusterName(declaredName);
                }
            }
            case STANDALONE -> {
                if (keepsDefaultName(config)) {
                    config.setClusterName(NAME_PREFIX + "standalone-" + UUID.randomUUID());
                }
                if (!joinOverridden()) {
                    disableJoin(config.getNetworkConfig().getJoin());
                }
            }
            case SHARED_DATABASE -> {
                if (keepsDefaultName(config)) {
                    config.setClusterName(sharedName(datasourceUrl));
                }
            }
        }
        return mode;
    }

    /**
     * The cluster name the nodes sharing {@code datasourceUrl} take: a digest, so
     * the URL itself never appears in Hazelcast's logs or on the wire.
     */
    static String sharedName(String datasourceUrl) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(datasourceUrl.getBytes(StandardCharsets.UTF_8));
            return NAME_PREFIX + HexFormat.of().formatHex(digest, 0, 6);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    /**
     * Whether {@code url} is a database no second node can open: H2 in memory or
     * in a local file. H2 served over {@code tcp}/{@code ssl} can be shared.
     */
    static boolean embeddedDatabase(String url) {
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.isEmpty()) {
            return true;
        }
        if (!lower.startsWith("jdbc:h2:")) {
            return false;
        }
        return !lower.startsWith("jdbc:h2:tcp:") && !lower.startsWith("jdbc:h2:ssl:");
    }

    private boolean keepsDefaultName(Config config) {
        return HAZELCAST_DEFAULT_NAME.equals(config.getClusterName()) && !hazelcastOverride("HZ_CLUSTERNAME");
    }

    /** Whether the operator set a join through Hazelcast's {@code HZ_NETWORK_JOIN_*} variables. */
    private boolean joinOverridden() {
        return environment.keySet().stream().anyMatch(key -> key.startsWith("HZ_NETWORK_JOIN"));
    }

    private boolean hazelcastOverride(String key) {
        String value = environment.get(key);
        return value != null && !value.isBlank();
    }

    private static void disableJoin(JoinConfig join) {
        join.getAutoDetectionConfig().setEnabled(false);
        join.getMulticastConfig().setEnabled(false);
        join.getTcpIpConfig().setEnabled(false);
        join.getKubernetesConfig().setEnabled(false);
        join.getAwsConfig().setEnabled(false);
        join.getGcpConfig().setEnabled(false);
        join.getAzureConfig().setEnabled(false);
        join.getEurekaConfig().setEnabled(false);
    }
}

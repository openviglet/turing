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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.hazelcast.config.Config;
import com.hazelcast.config.JoinConfig;
import com.hazelcast.core.Hazelcast;
import com.hazelcast.core.HazelcastInstance;

/**
 * T1489 — two installations on one network stay apart by default, and the nodes of
 * one installation still form one cluster.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurHazelcastClusterPolicyTest {

    private static final String H2 = "jdbc:h2:file:./store/db/turingDB;DATABASE_TO_UPPER=false";
    private static final String MYSQL_A = "jdbc:mysql://db-a:3306/turing";
    private static final String MYSQL_B = "jdbc:mysql://db-b:3306/turing";

    private final List<HazelcastInstance> started = new ArrayList<>();

    @AfterEach
    void shutdown() {
        started.forEach(HazelcastInstance::shutdown);
    }

    private static TurHazelcastClusterPolicy policy(String url) {
        return new TurHazelcastClusterPolicy(url, "", false, Map.of());
    }

    private static Config imageDefault() {
        Config config = new Config();
        config.getNetworkConfig().getJoin().getMulticastConfig().setEnabled(false);
        return config;
    }

    @Test
    void anEmbeddedDatabaseJoinsNothing() {
        Config config = imageDefault();

        assertThat(policy(H2).apply(config)).isEqualTo(TurHazelcastClusterPolicy.Mode.STANDALONE);

        JoinConfig join = config.getNetworkConfig().getJoin();
        assertThat(join.getAutoDetectionConfig().isEnabled()).isFalse();
        assertThat(join.getTcpIpConfig().isEnabled()).isFalse();
        assertThat(join.getMulticastConfig().isEnabled()).isFalse();
        assertThat(config.getClusterName()).startsWith("turing-standalone-");
    }

    @Test
    void h2OverTcpIsAShareableDatabase() {
        assertThat(TurHazelcastClusterPolicy.embeddedDatabase("jdbc:h2:tcp://db:9092/turing")).isFalse();
        assertThat(TurHazelcastClusterPolicy.embeddedDatabase("jdbc:h2:mem:test")).isTrue();
        assertThat(TurHazelcastClusterPolicy.embeddedDatabase("")).isTrue();
        assertThat(TurHazelcastClusterPolicy.embeddedDatabase(MYSQL_A)).isFalse();
    }

    @Test
    void nodesOfOneDatabaseShareANameAndOtherInstallationsDoNot() {
        Config a1 = imageDefault();
        Config a2 = imageDefault();
        Config b = imageDefault();

        assertThat(policy(MYSQL_A).apply(a1)).isEqualTo(TurHazelcastClusterPolicy.Mode.SHARED_DATABASE);
        policy(MYSQL_A).apply(a2);
        policy(MYSQL_B).apply(b);

        assertThat(a1.getClusterName()).isEqualTo(a2.getClusterName()).startsWith("turing-")
                .doesNotContain("db-a").isNotEqualTo(b.getClusterName());
        assertThat(a1.getNetworkConfig().getJoin().getAutoDetectionConfig().isEnabled()).isTrue();
    }

    @Test
    void aDeclaredNameWinsAndKeepsTheJoin() {
        Config config = imageDefault();

        TurHazelcastClusterPolicy declared = new TurHazelcastClusterPolicy(H2, "search-prod", false, Map.of());

        assertThat(declared.apply(config)).isEqualTo(TurHazelcastClusterPolicy.Mode.DECLARED);
        assertThat(config.getClusterName()).isEqualTo("search-prod");
        assertThat(config.getNetworkConfig().getJoin().getAutoDetectionConfig().isEnabled()).isTrue();
    }

    @Test
    void hazelcastsOwnOverridesAreLeftAlone() {
        Config named = imageDefault();
        named.setClusterName("from-env");
        new TurHazelcastClusterPolicy(MYSQL_A, "", false, Map.of("HZ_CLUSTERNAME", "from-env")).apply(named);
        assertThat(named.getClusterName()).isEqualTo("from-env");

        Config joined = imageDefault();
        joined.getNetworkConfig().getJoin().getTcpIpConfig().setEnabled(true).addMember("10.0.0.2");
        new TurHazelcastClusterPolicy(H2, "", false,
                Map.of("HZ_NETWORK_JOIN_TCPIP_ENABLED", "true")).apply(joined);
        assertThat(joined.getNetworkConfig().getJoin().getTcpIpConfig().isEnabled()).isTrue();
    }

    @Test
    void anExplicitConfigFileIsUsedAsWritten() {
        Config config = imageDefault();

        assertThat(new TurHazelcastClusterPolicy(H2, "", true, Map.of()).apply(config))
                .isEqualTo(TurHazelcastClusterPolicy.Mode.EXPLICIT_CONFIG);
        assertThat(config.getClusterName()).isEqualTo("dev");
        assertThat(config.getNetworkConfig().getJoin().getAutoDetectionConfig().isEnabled()).isTrue();
    }

    // ---- real members on loopback ----

    private HazelcastInstance member(String url, int port) {
        Config config = imageDefault();
        config.setProperty("hazelcast.phone.home.enabled", "false");
        config.setProperty("hazelcast.logging.type", "slf4j");
        config.getNetworkConfig().setPort(port).setPortAutoIncrement(false);
        policy(url).apply(config);
        // what a node on a shared network finds: every other member's address
        JoinConfig join = config.getNetworkConfig().getJoin();
        if (!join.getTcpIpConfig().isEnabled() && join.getAutoDetectionConfig().isEnabled()) {
            join.getAutoDetectionConfig().setEnabled(false);
            join.getTcpIpConfig().setEnabled(true).addMember("127.0.0.1:5841").addMember("127.0.0.1:5842");
        }
        HazelcastInstance instance = Hazelcast.newHazelcastInstance(config);
        started.add(instance);
        return instance;
    }

    @Test
    void twoInstallationsOnSeparateDatabasesStayApart() {
        HazelcastInstance a = member(MYSQL_A, 5841);
        HazelcastInstance b = member(MYSQL_B, 5842);

        assertThat(a.getCluster().getMembers()).hasSize(1);
        assertThat(b.getCluster().getMembers()).hasSize(1);
    }

    @Test
    void twoNodesOfOneDatabaseFormOneCluster() {
        HazelcastInstance first = member(MYSQL_A, 5841);
        HazelcastInstance second = member(MYSQL_A, 5842);

        assertThat(first.getCluster().getMembers()).hasSize(2);
        assertThat(second.getCluster().getMembers()).hasSize(2);
    }

    @Test
    void twoEmbeddedDatabaseNodesStayStandalone() {
        HazelcastInstance a = member(H2, 5841);
        HazelcastInstance b = member(H2, 5842);

        assertThat(a.getCluster().getMembers()).hasSize(1);
        assertThat(b.getCluster().getMembers()).hasSize(1);
    }
}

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

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.hazelcast.autoconfigure.HazelcastConfigCustomizer;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.util.StringUtils;

import com.hazelcast.cluster.MembershipEvent;
import com.hazelcast.cluster.MembershipListener;
import com.hazelcast.core.HazelcastInstance;

import lombok.extern.slf4j.Slf4j;

/**
 * T1489 — applies {@link TurHazelcastClusterPolicy} to the Hazelcast config Spring
 * Boot loads from {@code hazelcast.yaml}, says at boot whether this node is
 * standalone or clustered, logs every member that joins or leaves, and reports
 * the cluster's name and member count under the {@code hazelcastCluster} health
 * contributor.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
@Slf4j
@Configuration
public class TurHazelcastClusterConfig {

    private final TurHazelcastClusterPolicy policy;
    private final ObjectProvider<HazelcastInstance> hazelcast;

    public TurHazelcastClusterConfig(@Value("${spring.datasource.url:}") String datasourceUrl,
            @Value("${turing.cluster.name:}") String clusterName,
            @Value("${spring.hazelcast.config:}") String hazelcastConfig,
            ObjectProvider<HazelcastInstance> hazelcast) {
        this.policy = new TurHazelcastClusterPolicy(datasourceUrl, clusterName,
                StringUtils.hasText(hazelcastConfig), System.getenv());
        this.hazelcast = hazelcast;
    }

    @Bean
    HazelcastConfigCustomizer turHazelcastClusterCustomizer() {
        return config -> policy.apply(config);
    }

    @Bean
    HealthIndicator hazelcastClusterHealthIndicator() {
        return () -> {
            HazelcastInstance instance = hazelcast.getIfAvailable();
            if (instance == null) {
                return Health.unknown().withDetail("mode", "no Hazelcast").build();
            }
            return Health.up()
                    .withDetail("mode", policy.mode().name())
                    .withDetail("clusterName", instance.getConfig().getClusterName())
                    .withDetail("members", instance.getCluster().getMembers().size())
                    .build();
        };
    }

    @EventListener(ApplicationReadyEvent.class)
    void reportCluster() {
        HazelcastInstance instance = hazelcast.getIfAvailable();
        if (instance == null) {
            return;
        }
        int members = instance.getCluster().getMembers().size();
        log.info("[Hazelcast] {} ({}): cluster '{}', {} member(s)",
                members > 1 ? "clustered" : "standalone", policy.mode(),
                instance.getConfig().getClusterName(), members);
        instance.getCluster().addMembershipListener(new MembershipListener() {
            @Override
            public void memberAdded(MembershipEvent event) {
                log.warn("[Hazelcast] member {} joined cluster '{}', now {} member(s)",
                        event.getMember().getAddress(), instance.getConfig().getClusterName(),
                        event.getMembers().size());
            }

            @Override
            public void memberRemoved(MembershipEvent event) {
                log.info("[Hazelcast] member {} left cluster '{}', now {} member(s)",
                        event.getMember().getAddress(), instance.getConfig().getClusterName(),
                        event.getMembers().size());
            }
        });
    }
}

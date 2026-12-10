/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0.
 */
package com.viglet.turing.client.sn.manifest;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * The GenAI binding's builders keep what was set before.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurSNManifestGenAiTest {

    @Test
    void duplicateClusteringIsLeftOutUnlessSetAndSurvivesTheOtherBuilders() {
        assertThat(TurSNManifestGenAi.keepAgent().duplicateClustering()).isNull();

        TurSNManifestGenAi genAi = TurSNManifestGenAi.defaultAgent().withDuplicateClustering(true)
                .withEntityExtraction(true).withKnowledgeBaseMode("VECTOR");

        assertThat(genAi.duplicateClustering()).isTrue();
        assertThat(genAi.entityExtraction()).isTrue();
        assertThat(genAi.knowledgeBaseMode()).isEqualTo("VECTOR");
        assertThat(genAi.agentId()).isEqualTo(TurSNManifestGenAi.DEFAULT_AGENT);
    }

    @Test
    void theThreeArgumentConstructorLeavesDuplicateClusteringAlone() {
        assertThat(new TurSNManifestGenAi("a", "VECTOR", true).duplicateClustering()).isNull();
    }
}

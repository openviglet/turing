/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.rag.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

/**
 * T1422 — the label lines a model answers in are read whatever Markdown wraps the label.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurLabelLineTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "STEP: a | b",
            "step: a | b",
            "  - STEP: a | b",
            "* STEP: a | b",
            "3. STEP: a | b",
            "2) STEP: a | b",
            "**STEP:** a | b",
            "**STEP**: a | b",
            "- **STEP**: a | b",
            "__STEP__: a | b",
            "`STEP`: a | b",
            "## STEP: a | b",
            "### **STEP:** a | b",
            "**STEP: a | b**" })
    void everyFormReadsTheSameText(String line) {
        assertThat(TurLabelLine.after(line, "STEP")).isEqualTo("a | b");
    }

    @Test
    void anotherLabelOrAPrefixIsNotTheLabel() {
        assertThat(TurLabelLine.after("STEPS: a", "STEP")).isNull();
        assertThat(TurLabelLine.after("PASSO: a", "STEP")).isNull();
        assertThat(TurLabelLine.after("The STEP: a", "STEP")).isNull();
        assertThat(TurLabelLine.after("STEP a", "STEP")).isNull();
        assertThat(TurLabelLine.after(null, "STEP")).isNull();
        assertThat(TurLabelLine.after("STEP:", "STEP")).isEmpty();
        assertThat(TurLabelLine.is("SECTION: x", "SECTION")).isTrue();
    }

    @Test
    void anExcerptIsFlatAndBounded() {
        assertThat(TurLabelLine.excerpt("a\n  b", 10)).isEqualTo("a b");
        assertThat(TurLabelLine.excerpt("abcdef", 3)).isEqualTo("abc…");
        assertThat(TurLabelLine.excerpt(null, 3)).isEqualTo("<no reply>");
    }

    @Test
    void theCatalogKitReadsDecoratedGaps() {
        TurCatalogKitService.Plan plan = TurCatalogKitService.parse("""
                **SUMMARY:** Dois dias na montanha
                1. **GAP**: Agasalho | jaqueta impermeável | frio à noite
                ## GAP: Calçado | bota de trilha | trilha molhada
                """, 3, Map.of());

        assertThat(plan.summary()).isEqualTo("Dois dias na montanha");
        assertThat(plan.gaps()).extracting(TurCatalogKitService.Gap::name).isEqualTo(List.of("Agasalho", "Calçado"));
    }
}

/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.searchengine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * T1488 — a colon is syntax only when the word before it is one of the site's fields.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurSNQueryColonsTest {

    private static final Set<String> FIELDS = Set.of("title", "category");

    @Test
    void aColonAfterAWordThatIsNoFieldIsEscaped() {
        assertThat(TurSNQueryColons.escapeTextColons("Just Shoot: Slimes", FIELDS)).isEqualTo("Just Shoot\\: Slimes");
        assertThat(TurSNQueryColons.escapeTextColons("Name : Subtitle", FIELDS)).isEqualTo("Name \\: Subtitle");
        assertThat(TurSNQueryColons.escapeTextColons("a:b:c", FIELDS)).isEqualTo("a\\:b\\:c");
    }

    @Test
    void aColonAfterASiteFieldStaysSyntax() {
        assertThat(TurSNQueryColons.escapeTextColons("category:games slimes", FIELDS))
                .isEqualTo("category:games slimes");
        assertThat(TurSNQueryColons.escapeTextColons("-category:(games OR toys)", FIELDS))
                .isEqualTo("-category:(games OR toys)");
    }

    @Test
    void aFieldNameIsMatchedExactly() {
        assertThat(TurSNQueryColons.escapeTextColons("Title: Subtitle", FIELDS)).isEqualTo("Title\\: Subtitle");
    }

    @Test
    void quotedEscapedAndWordlessColonsAreLeftAlone() {
        assertThat(TurSNQueryColons.escapeTextColons("\"Name: Subtitle\" more", FIELDS))
                .isEqualTo("\"Name: Subtitle\" more");
        assertThat(TurSNQueryColons.escapeTextColons("Name\\: Subtitle", FIELDS)).isEqualTo("Name\\: Subtitle");
        assertThat(TurSNQueryColons.escapeTextColons("*:*", FIELDS)).isEqualTo("*:*");
        assertThat(TurSNQueryColons.escapeTextColons("no colon here", FIELDS)).isEqualTo("no colon here");
        assertThat(TurSNQueryColons.escapeTextColons(null, FIELDS)).isNull();
    }

    @Test
    void withoutTextColonsTurnsThemIntoSpaces() {
        assertThat(TurSNQueryColons.withoutTextColons("Just Shoot: Slimes", FIELDS)).isEqualTo("Just Shoot  Slimes");
        assertThat(TurSNQueryColons.withoutTextColons("category:games", FIELDS)).isEqualTo("category:games");
    }
}

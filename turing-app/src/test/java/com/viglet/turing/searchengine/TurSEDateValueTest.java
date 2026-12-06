/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.searchengine;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Date;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * T1428 — a stored date read the same way whatever engine returned it.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurSEDateValueTest {

    private static final Instant AT = Instant.parse("2026-06-28T01:23:40Z");

    @Test
    void everyShapeAnEngineReturnsReadsAsTheSameInstant() {
        assertThat(TurSEDateValue.instant(1782609820000L)).contains(AT);
        assertThat(TurSEDateValue.instant("1782609820000")).contains(AT);
        assertThat(TurSEDateValue.instant(Date.from(AT))).contains(AT);
        assertThat(TurSEDateValue.instant("2026-06-28T01:23:40Z")).contains(AT);
        assertThat(TurSEDateValue.instant("2026-06-27T22:23:40-03:00")).contains(AT);
        assertThat(TurSEDateValue.instant("2026-06-28T01:23:40")).contains(AT);
        assertThat(TurSEDateValue.instant(List.of("1782609820000", "x"))).contains(AT);
        assertThat(TurSEDateValue.instant("2026-06-28")).contains(Instant.parse("2026-06-28T00:00:00Z"));
    }

    @Test
    void anythingElseIsNoDate() {
        assertThat(TurSEDateValue.instant(null)).isEmpty();
        assertThat(TurSEDateValue.instant("")).isEmpty();
        assertThat(TurSEDateValue.instant("yesterday")).isEmpty();
        assertThat(TurSEDateValue.instant("2026")).isEmpty();
        assertThat(TurSEDateValue.instant(List.of())).isEmpty();
        assertThat(TurSEDateValue.iso("nope")).isNull();
    }

    @Test
    void isoIsUtcAndADateAloneIsTold() {
        assertThat(TurSEDateValue.iso(1782609820000L)).isEqualTo("2026-06-28T01:23:40Z");
        assertThat(TurSEDateValue.dateOnly("2026-06-28")).isTrue();
        assertThat(TurSEDateValue.dateOnly("2026-06-28T00:00:00Z")).isFalse();
        assertThat(TurSEDateValue.dateOnly(null)).isFalse();
    }
}

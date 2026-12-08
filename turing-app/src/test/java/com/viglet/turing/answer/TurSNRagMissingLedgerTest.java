package com.viglet.turing.answer;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

/**
 * T1434 — the site's monitoring status reads the last count from the ledger,
 * summed over its locales, and a refused count changes nothing.
 */
class TurSNRagMissingLedgerTest {

    private static final Instant NOW = Instant.parse("2026-12-07T04:37:00Z");

    private final TurSNRagMissingLedger ledger = new TurSNRagMissingLedger(Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void aSiteNeverCountedHasNoCount() {
        assertThat(ledger.lastCount("site-1")).isEmpty();
        assertThat(ledger.lastCount(null)).isEmpty();
    }

    @Test
    void sumsTheLatestAnswerOfEachLocale() {
        ledger.record("site-1", new TurSNRagMissingService.Result("en-US", 100, 9, 1, 0, null));
        ledger.record("site-1", new TurSNRagMissingService.Result("en-US", 100, 5, 1, 5, null));
        ledger.record("site-1", new TurSNRagMissingService.Result("pt-BR", 50, 2, 0, 0, null));

        var count = ledger.lastCount("site-1").orElseThrow();

        assertThat(count.missing()).isEqualTo(7);
        assertThat(count.empty()).isEqualTo(1);
        assertThat(count.countedAt()).isEqualTo(NOW);
        assertThat(ledger.lastCount("site-2")).isEmpty();
    }

    @Test
    void aRefusedCountKeepsThePreviousAnswer() {
        ledger.record("site-1", new TurSNRagMissingService.Result("en-US", 100, 3, 0, 0, null));
        ledger.record("site-1", TurSNRagMissingService.Result.refused("en-US", "RAG is not enabled for the site"));

        assertThat(ledger.lastCount("site-1").orElseThrow().missing()).isEqualTo(3);
    }
}

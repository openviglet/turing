/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.shared.utils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.viglet.turing.shared.exception.TurValidationException;
import com.viglet.turing.sn.persistence.model.ranking.TurSNRankingExpression;
import com.viglet.turing.sn.persistence.model.spotlight.TurSNSiteSpotlight;
import com.viglet.turing.sn.persistence.model.synonym.TurSNSynonym;

/**
 * T1467 — an entity whose text does not fit its columns is a 400 naming the
 * field and its limit, before the database turns it into a 500.
 */
class TurColumnLengthGuardTest {

    @Test
    void aSynonymNamePastItsColumnIsRefusedWithTheFieldAndTheLimit() {
        TurSNSynonym synonym = new TurSNSynonym();
        synonym.setName("WordPress: " + "x".repeat(90));

        assertThatThrownBy(() -> TurColumnLengthGuard.check("Synonym", synonym))
                .isInstanceOf(TurValidationException.class)
                .hasMessage("Synonym name is 101 characters long; at most 100 fit")
                .satisfies(e -> assertThat(((TurValidationException) e).getStatus())
                        .isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void anElementOfACollectionIsBoundedByItsColumn() {
        TurSNSynonym synonym = new TurSNSynonym();
        synonym.setName("short");
        synonym.setTerms(List.of("fine", "y".repeat(2001)));

        assertThatThrownBy(() -> TurColumnLengthGuard.check("Synonym", synonym))
                .hasMessage("Synonym terms is 2001 characters long; at most 2000 fit");
    }

    @Test
    void aSpotlightOrRankingNameIsBoundedByItsOwnColumnInTheSuperclass() {
        // The DTOs the APIs bind extend these entities, so the limit is read up the hierarchy.
        TurSNSiteSpotlight spotlight = new TurSNSiteSpotlight();
        spotlight.setName("z".repeat(51));
        TurSNRankingExpression expression = new TurSNRankingExpression();
        expression.setName("z".repeat(51));

        assertThatThrownBy(() -> TurColumnLengthGuard.check("Spotlight", spotlight))
                .hasMessageContaining("at most 50 fit");
        assertThatThrownBy(() -> TurColumnLengthGuard.check("Ranking expression", expression))
                .hasMessageContaining("at most 50 fit");
    }

    @Test
    void valuesThatFitAndNullsPass() {
        TurSNSynonym synonym = new TurSNSynonym();
        synonym.setName("n".repeat(100));

        assertThatCode(() -> TurColumnLengthGuard.check("Synonym", synonym)).doesNotThrowAnyException();
        assertThatCode(() -> TurColumnLengthGuard.check("Synonym", null)).doesNotThrowAnyException();
    }
}

/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.sn.synonym;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.viglet.turing.searchengine.TurSNSynonymType;
import com.viglet.turing.shared.exception.TurValidationException;
import com.viglet.turing.sn.persistence.dto.synonym.TurSNSynonymDto;
import com.viglet.turing.sn.persistence.model.TurSNSite;
import com.viglet.turing.sn.persistence.model.synonym.TurSNSynonym;
import com.viglet.turing.sn.persistence.repository.synonym.TurSNSynonymRepository;

/**
 * T1467 — a synonym whose name does not fit its column is refused with a 400
 * that names it, before the database's integrity error turns it into a 500.
 */
@ExtendWith(MockitoExtension.class)
class TurSNSynonymServiceLengthTest {

    @Mock
    private TurSNSynonymRepository repository;

    @InjectMocks
    private TurSNSynonymService service;

    private static TurSNSynonymDto synonym(String name) {
        return new TurSNSynonymDto(null, name, TurSNSynonymType.REGULAR, Locale.forLanguageTag("pt-BR"), null,
                List.of("acronym", "the institution's full name"), true);
    }

    @Test
    void aNamePastOneHundredCharactersIsA400NamingItAndNothingIsSaved() {
        TurSNSynonymDto dto = synonym("n".repeat(101));

        assertThatThrownBy(() -> service.create(new TurSNSite(), dto))
                .isInstanceOf(TurValidationException.class)
                .hasMessage("Synonym name is 101 characters long; at most 100 fit");
        verify(repository, never()).save(any());
    }

    @Test
    void aNameThatFitsIsSaved() {
        when(repository.save(any(TurSNSynonym.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(service.create(new TurSNSite(), synonym("n".repeat(100))).name()).hasSize(100);
    }
}

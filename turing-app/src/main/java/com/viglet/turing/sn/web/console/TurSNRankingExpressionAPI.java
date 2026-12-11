/*
 * Copyright (C) 2016-2023 the original author or authors.
 *
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package com.viglet.turing.sn.web.console;

import java.util.HashSet;
import java.util.Set;

import org.jetbrains.annotations.NotNull;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.viglet.turing.shared.utils.TurColumnLengthGuard;
import com.viglet.turing.sn.persistence.dto.ranking.TurSNRankingExpressionDto;
import com.viglet.turing.sn.persistence.mapper.ranking.TurSNRankingExpressionMapper;
import com.viglet.turing.sn.persistence.model.ranking.TurSNRankingCondition;
import com.viglet.turing.sn.persistence.model.ranking.TurSNRankingExpression;
import com.viglet.turing.sn.persistence.repository.TurSNSiteRepository;
import com.viglet.turing.sn.persistence.repository.ranking.TurSNRankingConditionRepository;
import com.viglet.turing.sn.persistence.repository.ranking.TurSNRankingExpressionRepository;
import com.viglet.turing.spring.utils.TurPersistenceUtils;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * @author Alexandre Oliveira
 * @since 0.3.7
 */

@RestController
@RequestMapping("/api/sn/{snSiteId}/ranking-expression")
@Tag(name = "Semantic Navigation Ranking Expression", description = "Semantic Navigation Ranking Expression API")
public class TurSNRankingExpressionAPI {
    private final TurSNSiteRepository turSNSiteRepository;
    private final TurSNRankingExpressionRepository turSNRankingExpressionRepository;
    private final TurSNRankingConditionRepository turSNRankingConditionRepository;
    private final TurSNRankingExpressionMapper turSNRankingExpressionMapper;

    public TurSNRankingExpressionAPI(TurSNSiteRepository turSNSiteRepository,
            TurSNRankingExpressionRepository turSNRankingExpressionRepository,
            TurSNRankingConditionRepository turSNRankingConditionRepository,
            TurSNRankingExpressionMapper turSNRankingExpressionMapper) {
        this.turSNSiteRepository = turSNSiteRepository;
        this.turSNRankingExpressionRepository = turSNRankingExpressionRepository;
        this.turSNRankingConditionRepository = turSNRankingConditionRepository;
        this.turSNRankingExpressionMapper = turSNRankingExpressionMapper;
    }

    @Operation(summary = "Semantic Navigation Ranking Expression List")
    @GetMapping
    public Set<TurSNRankingExpressionDto> turSNRankingExpressionList(@PathVariable String snSiteId) {
        return turSNSiteRepository.findById(snSiteId)
                .map(site -> turSNRankingExpressionMapper.toDtoSet(this.turSNRankingExpressionRepository
                        .findByTurSNSite(TurPersistenceUtils.orderByNameIgnoreCase(), site)))
                .orElse(new HashSet<>());
    }

    @Operation(summary = "Show a Semantic Navigation Ranking Expression")
    @GetMapping("/{id}")
    public TurSNRankingExpressionDto turSNRankingExpressionGet(@PathVariable String snSiteId, @PathVariable String id) {
        TurSNRankingExpression rankingExpression = turSNSiteRepository.findById(snSiteId)
                .map(site -> turSNRankingExpressionRepository.findById(id).map(foundExpression -> {
                    foundExpression.setTurSNRankingConditions(
                            turSNRankingConditionRepository.findByTurSNRankingExpression(foundExpression));
                    return foundExpression;
                })
                        .orElse(new TurSNRankingExpression()))
                .orElse(new TurSNRankingExpression());
        return turSNRankingExpressionMapper.toDto(rankingExpression);

    }

    @Operation(summary = "Update a Semantic Navigation Ranking Expression")
    @PutMapping("/{id}")
    public TurSNRankingExpressionDto turSNRankingExpressionUpdate(@PathVariable String id,
            @RequestBody TurSNRankingExpressionDto turSNRankingExpressionDto,
            @PathVariable String snSiteId) {
        TurSNRankingExpression turSNRankingExpression = turSNRankingExpressionMapper
                .toEntity(turSNRankingExpressionDto);
        return turSNSiteRepository.findById(snSiteId)
                .map(site -> turSNRankingExpressionRepository.findById(id).map(turSNRankingExpressionEdit -> {
                    turSNRankingExpressionEdit.setTurSNSite(site);
                    turSNRankingExpressionEdit.setWeight(turSNRankingExpression.getWeight());
                    turSNRankingExpressionEdit.setName(turSNRankingExpression.getName());
                    return turSNRankingExpressionMapper
                            .toDto(getTurSNRankingExpression(turSNRankingExpression, turSNRankingExpressionEdit));
                }).orElse(new TurSNRankingExpressionDto()))
                .orElse(new TurSNRankingExpressionDto());
    }

    @NotNull

    private TurSNRankingExpression getTurSNRankingExpression(TurSNRankingExpression turSNRankingExpression,
            TurSNRankingExpression turSNRankingExpressionEdit) {
        Set<TurSNRankingCondition> set = new HashSet<>();
        for (TurSNRankingCondition condition : turSNRankingExpression.getTurSNRankingConditions()) {
            condition.setTurSNRankingExpression(turSNRankingExpression);
            set.add(condition);
        }
        turSNRankingExpressionEdit.setTurSNRankingConditions(set);
        // T1467 — a name past its column is a 400 naming it, not the database's 500.
        TurColumnLengthGuard.check("Ranking expression", turSNRankingExpressionEdit);
        turSNRankingExpressionRepository.save(turSNRankingExpressionEdit);
        return turSNRankingExpressionEdit;
    }

    @Transactional
    @Operation(summary = "Delete a Semantic Navigation Ranking Expression")
    @DeleteMapping("/{id}")
    public boolean turSNRankingExpressionDelete(@PathVariable String id, @PathVariable String snSiteId) {
        return turSNSiteRepository.findById(snSiteId).map(site -> {
            turSNRankingExpressionRepository.deleteById(id);
            return true;
        })
                .orElse(false);
    }

    @Operation(summary = "Create a Semantic Navigation Ranking Expression")
    @PostMapping
    public TurSNRankingExpressionDto turSNRankingExpressionAdd(
            @RequestBody TurSNRankingExpressionDto turSNRankingExpressionDto,
            @PathVariable String snSiteId) {
        TurSNRankingExpression turSNRankingExpression = turSNRankingExpressionMapper
                .toEntity(turSNRankingExpressionDto);
        return turSNSiteRepository.findById(snSiteId)
                .map(turSNSite -> {
                    turSNRankingExpression.setTurSNSite(turSNSite);
                    return turSNRankingExpressionMapper
                            .toDto(getTurSNRankingExpression(turSNRankingExpression, turSNRankingExpression));
                })
                .orElse(new TurSNRankingExpressionDto());
    }

    @Operation(summary = "Semantic Navigation Ranking Expression Structure")
    @GetMapping("structure")
    public TurSNRankingExpressionDto turSNRankingExpressionStructure(@PathVariable String snSiteId) {
        return turSNSiteRepository.findById(snSiteId).map(turSNSite -> {
            TurSNRankingExpression turSNRankingExpression = new TurSNRankingExpression();
            turSNRankingExpression.setTurSNSite(turSNSite);
            return turSNRankingExpressionMapper.toDto(turSNRankingExpression);
        })
                .orElse(new TurSNRankingExpressionDto());
    }
}

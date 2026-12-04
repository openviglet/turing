/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.sn.searchrule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.viglet.turing.commons.se.TurSEParameters;
import com.viglet.turing.commons.sn.bean.TurSNSearchParams;
import com.viglet.turing.sn.persistence.model.searchrule.TurSNSiteSearchRule;
import com.viglet.turing.sn.persistence.model.searchrule.TurSNSiteSearchRuleAction;
import com.viglet.turing.sn.persistence.model.searchrule.TurSNSiteSearchRuleActionTypeEnum;
import com.viglet.turing.sn.persistence.model.searchrule.TurSNSiteSearchRuleCondition;
import com.viglet.turing.sn.persistence.model.searchrule.TurSNSiteSearchRuleOperatorEnum;
import com.viglet.turing.sn.persistence.model.searchrule.TurSNSiteSearchRuleParameterEnum;
import com.viglet.turing.sn.persistence.repository.searchrule.TurSNSiteSearchRuleRepository;

/**
 * T1410 — a {@code SET_BOOST_QUERY} rule is a preference, ranked as the request's
 * {@code prefer} is: it goes before them and keeps them.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
class TurSNSearchRuleBoostTest {

    @Test
    void aBoostRuleAddsItsPreferenceBeforeTheRequestsOwn() {
        TurSNSiteSearchRuleCondition condition = new TurSNSiteSearchRuleCondition();
        condition.setParameter(TurSNSiteSearchRuleParameterEnum.QUERY);
        condition.setOperator(TurSNSiteSearchRuleOperatorEnum.CONTAINS);
        condition.setValue("lecture");
        TurSNSiteSearchRuleAction action = new TurSNSiteSearchRuleAction();
        action.setActionType(TurSNSiteSearchRuleActionTypeEnum.SET_BOOST_QUERY);
        action.setValue("type:event^1.0");
        TurSNSiteSearchRule rule = new TurSNSiteSearchRule();
        rule.setName("events first");
        rule.setConditions(Set.of(condition));
        rule.setActions(Set.of(action));
        TurSNSiteSearchRuleRepository repository = mock(TurSNSiteSearchRuleRepository.class);
        when(repository.findEnabledByTurSNSiteId("site")).thenReturn(List.of(rule));
        TurSNSearchParams params = new TurSNSearchParams();
        params.setQ("december lecture");
        params.setPrefer(List.of("site_key:projetos"));
        TurSEParameters parameters = new TurSEParameters(params);

        new TurSNSearchRuleEvaluator(repository).applyRules("site", parameters, Locale.US);

        assertThat(parameters.getBoostQueries()).containsExactly("type:event^1.0", "site_key:projetos");
    }
}

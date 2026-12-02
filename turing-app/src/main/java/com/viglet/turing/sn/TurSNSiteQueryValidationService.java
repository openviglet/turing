/*
 * Copyright (C) 2016-2026 the original author or authors.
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

package com.viglet.turing.sn;

import java.util.Optional;

import org.springframework.stereotype.Service;

import com.viglet.turing.persistence.model.se.TurSEInstance;
import com.viglet.turing.persistence.model.sn.TurSNSite;
import com.viglet.turing.persistence.model.sn.locale.TurSNSiteLocale;
import com.viglet.turing.persistence.repository.se.TurSEInstanceRepository;
import com.viglet.turing.persistence.repository.sn.locale.TurSNSiteLocaleRepository;
import com.viglet.turing.plugins.se.TurSEQueryValidation;
import com.viglet.turing.plugins.se.TurSearchEnginePlugin;
import com.viglet.turing.plugins.se.TurSearchEnginePluginFactory;

/**
 * Checks raw sort clauses and boost queries against the search engine that
 * backs a Semantic Navigation site. It resolves the site's search engine
 * instance and its first core, then delegates to the site's plugin; a site
 * without an instance or core is reported as {@code UNAVAILABLE}.
 *
 * @author Gabriel Gomazako
 * @since 2026.2.4
 */
@Service
public class TurSNSiteQueryValidationService {

    public static final String NO_INDEX_MESSAGE = "The site has no search engine index.";

    private final TurSNSiteLocaleRepository turSNSiteLocaleRepository;
    private final TurSEInstanceRepository turSEInstanceRepository;
    private final TurSearchEnginePluginFactory pluginFactory;

    public TurSNSiteQueryValidationService(TurSNSiteLocaleRepository turSNSiteLocaleRepository,
                                           TurSEInstanceRepository turSEInstanceRepository,
                                           TurSearchEnginePluginFactory pluginFactory) {
        this.turSNSiteLocaleRepository = turSNSiteLocaleRepository;
        this.turSEInstanceRepository = turSEInstanceRepository;
        this.pluginFactory = pluginFactory;
    }

    /**
     * Validates a raw sort clause (e.g. {@code query({...},0) asc}) on the site's index.
     */
    public TurSEQueryValidation validateSort(TurSNSite turSNSite, String sortClause) {
        return validate(turSNSite, (plugin, seInstance, core) -> plugin.validateSort(seInstance, core, sortClause));
    }

    /**
     * Validates a raw boost query (e.g. {@code periodo:NOW/HOUR^5}) on the site's index.
     */
    public TurSEQueryValidation validateBoostQuery(TurSNSite turSNSite, String boostQuery) {
        return validate(turSNSite,
                (plugin, seInstance, core) -> plugin.validateBoostQuery(seInstance, core, boostQuery));
    }

    private TurSEQueryValidation validate(TurSNSite turSNSite, PluginCall call) {
        Optional<TurSEInstance> seInstance = Optional.ofNullable(turSNSite.getTurSEInstance())
                .flatMap(instance -> turSEInstanceRepository.findById(instance.getId()));
        Optional<String> core = turSNSiteLocaleRepository.findByTurSNSite(turSNSite).stream()
                .map(TurSNSiteLocale::getCore)
                .filter(name -> name != null && !name.isBlank())
                .findFirst();
        if (seInstance.isEmpty() || core.isEmpty()) {
            return TurSEQueryValidation.unavailable(NO_INDEX_MESSAGE);
        }
        return call.apply(pluginFactory.getPluginForSite(turSNSite), seInstance.get(), core.get());
    }

    @FunctionalInterface
    private interface PluginCall {
        TurSEQueryValidation apply(TurSearchEnginePlugin plugin, TurSEInstance seInstance, String core);
    }
}

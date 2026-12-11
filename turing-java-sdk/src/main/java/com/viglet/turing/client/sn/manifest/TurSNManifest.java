/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *          http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.viglet.turing.client.sn.manifest;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import com.viglet.turing.client.sn.TurSNServer;
import com.viglet.turing.client.sn.job.TurSNJobAttributeSpec;

/**
 * T1030 / §XX.17 — the declarative manifest a connector posts to provision the
 * site it is about to index: the site, its locales and its ordered field schema,
 * converged in one idempotent call.
 *
 * <p>The field specs are {@link TurSNJobAttributeSpec}s — the very type a
 * connector already publishes with every document. There is no second schema
 * language to keep in step: the same declaration that travels with a job
 * provisions the site.
 *
 * <p>The component names match the server's manifest record exactly, so the JSON
 * is identical on both ends.
 *
 * @param name          the SN site name (required; matched case-insensitively to
 *                      decide create vs. converge)
 * @param description   optional human description, applied on create only
 * @param seInstanceId  the search-engine instance to bind on create; may be
 *                      {@code null} when the site already exists
 * @param schemaVersion optional version tag echoed back in the result and the
 *                      diff. Purely informational — the live diff, not the tag,
 *                      decides what converges
 * @param locales       language tags to provision; the first seeds the site on
 *                      create, the rest are added idempotently
 * @param fields        ordered field specifications to ensure exist
 * @param migrations    breaking changes this manifest authorises; {@code null}
 *                      means none are, so a breaking change is rejected
 * @param customFacets  custom facets to converge (T1084); {@code null} leaves
 *                      the site's custom facets as they are
 * @param customSorts   custom sorts to converge (T1104); {@code null} leaves
 *                      the site's custom sorts as they are
 * @param genAi         the GenAI binding to converge (T1116); {@code null}
 *                      leaves the site's GenAI as it is
 * @param facets        the site's facet behaviour to converge (T1135);
 *                      {@code null} leaves the site's facets as they are
 * @param convergeFields {@code true} converges an existing field's facet, mandatory,
 *                      description and facet labels to what this manifest declares
 *                      (T1296); {@code null} keeps them, which is what a manifest
 *                      that does not state every one of them wants
 * @param timeZone      the site's IANA time zone ({@code America/Sao_Paulo}), which
 *                      "today" and "tomorrow" in filters read from a sentence are
 *                      resolved in (T1330); {@code null} keeps the site's
 * @param fillFacetLabels {@code true} writes the declared facet labels onto an
 *                      existing field only where it has none, keeping every label set
 *                      in the console (T1469); {@code null} leaves existing fields'
 *                      labels alone. {@code convergeFields} wins when both are set
 *
 * @author Alexandre Oliveira
 * @since 2026.3.4
 */
public record TurSNManifest(String name, String description, String seInstanceId,
        String schemaVersion, List<String> locales, List<TurSNJobAttributeSpec> fields,
        List<TurSNManifestMigration> migrations, List<TurSNManifestCustomFacet> customFacets,
        List<TurSNManifestCustomSort> customSorts, TurSNManifestGenAi genAi, TurSNManifestFacets facets,
        Boolean convergeFields, String timeZone, Boolean fillFacetLabels) {

    /** The constructor this record had before {@link #fillFacetLabels}, kept for existing callers. */
    public TurSNManifest(String name, String description, String seInstanceId, String schemaVersion,
            List<String> locales, List<TurSNJobAttributeSpec> fields, List<TurSNManifestMigration> migrations,
            List<TurSNManifestCustomFacet> customFacets, List<TurSNManifestCustomSort> customSorts,
            TurSNManifestGenAi genAi, TurSNManifestFacets facets, Boolean convergeFields, String timeZone) {
        this(name, description, seInstanceId, schemaVersion, locales, fields, migrations, customFacets,
                customSorts, genAi, facets, convergeFields, timeZone, null);
    }

    /** The constructor this record had before {@link #timeZone}, kept for existing callers. */
    public TurSNManifest(String name, String description, String seInstanceId, String schemaVersion,
            List<String> locales, List<TurSNJobAttributeSpec> fields, List<TurSNManifestMigration> migrations,
            List<TurSNManifestCustomFacet> customFacets, List<TurSNManifestCustomSort> customSorts,
            TurSNManifestGenAi genAi, TurSNManifestFacets facets, Boolean convergeFields) {
        this(name, description, seInstanceId, schemaVersion, locales, fields, migrations, customFacets,
                customSorts, genAi, facets, convergeFields, null);
    }

    /** The constructor this record had before {@link #convergeFields}, kept for existing callers. */
    public TurSNManifest(String name, String description, String seInstanceId, String schemaVersion,
            List<String> locales, List<TurSNJobAttributeSpec> fields, List<TurSNManifestMigration> migrations,
            List<TurSNManifestCustomFacet> customFacets, List<TurSNManifestCustomSort> customSorts,
            TurSNManifestGenAi genAi, TurSNManifestFacets facets) {
        this(name, description, seInstanceId, schemaVersion, locales, fields, migrations, customFacets,
                customSorts, genAi, facets, null, null);
    }

    /** The constructor this record had before {@link #facets}, kept for existing callers. */
    public TurSNManifest(String name, String description, String seInstanceId, String schemaVersion,
            List<String> locales, List<TurSNJobAttributeSpec> fields, List<TurSNManifestMigration> migrations,
            List<TurSNManifestCustomFacet> customFacets, List<TurSNManifestCustomSort> customSorts,
            TurSNManifestGenAi genAi) {
        this(name, description, seInstanceId, schemaVersion, locales, fields, migrations, customFacets,
                customSorts, genAi, null, null);
    }

    /** The constructor this record had before {@link #genAi}, kept for existing callers. */
    public TurSNManifest(String name, String description, String seInstanceId, String schemaVersion,
            List<String> locales, List<TurSNJobAttributeSpec> fields, List<TurSNManifestMigration> migrations,
            List<TurSNManifestCustomFacet> customFacets, List<TurSNManifestCustomSort> customSorts) {
        this(name, description, seInstanceId, schemaVersion, locales, fields, migrations, customFacets,
                customSorts, null, null, null);
    }

    /** The constructor this record had before {@link #customFacets}, kept for existing callers. */
    public TurSNManifest(String name, String description, String seInstanceId, String schemaVersion,
            List<String> locales, List<TurSNJobAttributeSpec> fields, List<TurSNManifestMigration> migrations) {
        this(name, description, seInstanceId, schemaVersion, locales, fields, migrations, null, null, null,
                null, null);
    }

    /** The constructor this record had before {@link #customSorts}, kept for existing callers. */
    public TurSNManifest(String name, String description, String seInstanceId, String schemaVersion,
            List<String> locales, List<TurSNJobAttributeSpec> fields, List<TurSNManifestMigration> migrations,
            List<TurSNManifestCustomFacet> customFacets) {
        this(name, description, seInstanceId, schemaVersion, locales, fields, migrations, customFacets, null,
                null, null, null);
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * The manifest a connector's own configuration already implies: the site name
     * and locale it publishes to, plus the field specs it declares.
     *
     * @param server the configured server — its site name and locale seed the
     *               manifest
     * @param fields the declared field specs, in the order they should exist
     */
    public static TurSNManifest of(TurSNServer server, Collection<TurSNJobAttributeSpec> fields) {
        return builder()
                .name(server.getSiteName())
                .locale(server.getLocale())
                .fields(fields)
                .build();
    }

    /**
     * Fluent builder. The SDK's own types use Lombok, but this one is hand-rolled
     * so {@code locale(Locale)} and {@code field(spec)} can accumulate — the two
     * calls a connector makes most.
     */
    public static final class Builder {
        private String name;
        private String description;
        private String seInstanceId;
        private String schemaVersion;
        private final List<String> locales = new ArrayList<>();
        private final List<TurSNJobAttributeSpec> fields = new ArrayList<>();
        private final List<TurSNManifestMigration> migrations = new ArrayList<>();
        private final List<TurSNManifestCustomFacet> customFacets = new ArrayList<>();
        private final List<TurSNManifestCustomSort> customSorts = new ArrayList<>();
        private TurSNManifestGenAi genAi;
        private TurSNManifestFacets facets;
        private Boolean convergeFields;
        private String timeZone;
        private Boolean fillFacetLabels;

        public Builder name(String name) {
            this.name = name;
            return this;
        }

        public Builder description(String description) {
            this.description = description;
            return this;
        }

        public Builder seInstanceId(String seInstanceId) {
            this.seInstanceId = seInstanceId;
            return this;
        }

        public Builder schemaVersion(String schemaVersion) {
            this.schemaVersion = schemaVersion;
            return this;
        }

        /** Adds one locale as its language tag ({@code pt-BR}), the form the server expects. */
        public Builder locale(Locale locale) {
            if (locale != null) {
                this.locales.add(locale.toLanguageTag());
            }
            return this;
        }

        public Builder locale(String languageTag) {
            if (languageTag != null && !languageTag.isBlank()) {
                this.locales.add(languageTag.trim());
            }
            return this;
        }

        public Builder field(TurSNJobAttributeSpec field) {
            if (field != null) {
                this.fields.add(field);
            }
            return this;
        }

        public Builder fields(Collection<TurSNJobAttributeSpec> fields) {
            if (fields != null) {
                fields.stream().filter(java.util.Objects::nonNull).forEach(this.fields::add);
            }
            return this;
        }

        public Builder migration(TurSNManifestMigration migration) {
            if (migration != null) {
                this.migrations.add(migration);
            }
            return this;
        }

        /** Authorises a {@code RECREATE} of one field whose type or cardinality changed. */
        public Builder recreate(String field) {
            return migration(TurSNManifestMigration.recreate(field));
        }

        /** Declares one custom facet (T1084), such as relative date buckets. */
        public Builder customFacet(TurSNManifestCustomFacet customFacet) {
            if (customFacet != null) {
                this.customFacets.add(customFacet);
            }
            return this;
        }

        /** Declares one custom sort (T1104), such as a date ascending with missing dates last. */
        public Builder customSort(TurSNManifestCustomSort customSort) {
            if (customSort != null) {
                this.customSorts.add(customSort);
            }
            return this;
        }

        /**
         * Turns the site's GenAI on (T1116), e.g.
         * {@code genAi(TurSNManifestGenAi.defaultAgent())}.
         */
        public Builder genAi(TurSNManifestGenAi genAi) {
            this.genAi = genAi;
            return this;
        }

        /**
         * Sets the site's facet behaviour (T1135), e.g.
         * {@code facets(TurSNManifestFacets.multiSelect())}.
         */
        public Builder facets(TurSNManifestFacets facets) {
            this.facets = facets;
            return this;
        }

        /**
         * Makes this manifest the whole truth for its fields (T1296): an existing
         * field's facet, mandatory, description and facet labels converge to it.
         */
        public Builder convergeFields(boolean convergeFields) {
            this.convergeFields = convergeFields ? Boolean.TRUE : null;
            return this;
        }

        /** The site's IANA time zone (T1330), e.g. {@code timeZone("America/Sao_Paulo")}. */
        public Builder timeZone(String timeZone) {
            this.timeZone = timeZone;
            return this;
        }

        /**
         * Adds the declared facet labels to existing fields that lack them (T1469),
         * without changing a label set in the console or anything else on the field.
         */
        public Builder fillFacetLabels(boolean fillFacetLabels) {
            this.fillFacetLabels = fillFacetLabels ? Boolean.TRUE : null;
            return this;
        }

        public TurSNManifest build() {
            // An empty migrations list and a null one mean the same thing to the
            // server ("nothing is authorised"); null keeps the payload honest
            // about a manifest that declares no migration at all. The same goes
            // for custom facets and sorts: none declared is none sent.
            return new TurSNManifest(name, description, seInstanceId, schemaVersion,
                    List.copyOf(locales), List.copyOf(fields),
                    migrations.isEmpty() ? null : List.copyOf(migrations),
                    customFacets.isEmpty() ? null : List.copyOf(customFacets),
                    customSorts.isEmpty() ? null : List.copyOf(customSorts), genAi, facets, convergeFields,
                    timeZone, fillFacetLabels);
        }
    }
}

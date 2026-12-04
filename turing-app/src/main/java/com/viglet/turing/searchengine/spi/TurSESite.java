/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.viglet.turing.searchengine.spi;

/**
 * T1310 — the site a search-engine plugin indexes into or reads from, as the
 * engine sees it: an id to look its search configuration up by, a name to
 * resolve its cores by, and the SE instance that serves it. The site module
 * builds it from its own entity, so the plugin contract takes no sn type.
 *
 * @param id           the site's id
 * @param name         the site's name
 * @param seInstanceId the id of the site's SE instance; {@code null} when it names none
 * @param imageField       the field the site keeps each document's image in (T1409);
 *                         {@code null} for {@code image}
 * @param descriptionField the field the site keeps each document's summary in (T1409);
 *                         {@code null} for {@code abstract}
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public record TurSESite(String id, String name, String seInstanceId, String imageField,
        String descriptionField) {

    /** A site that names no image or description field: {@code image} and {@code abstract}. */
    public TurSESite(String id, String name, String seInstanceId) {
        this(id, name, seInstanceId, null, null);
    }

    /** The field a document's image is read from: the site's own, else {@code image}. */
    public String imageFieldOrDefault() {
        return imageField == null || imageField.isBlank()
                ? com.viglet.turing.commons.sn.field.TurSNFieldName.IMAGE
                : imageField;
    }

    /** The field a document's summary is read from: the site's own, else {@code abstract}. */
    public String descriptionFieldOrDefault() {
        return descriptionField == null || descriptionField.isBlank()
                ? com.viglet.turing.commons.sn.field.TurSNFieldName.ABSTRACT
                : descriptionField;
    }

    /**
     * T1409 — fills a similar document's image and excerpt from a stored document, read
     * through {@code value} (each engine's own field accessor), as the site names the fields.
     *
     * @param site    the site, or {@code null} for the default field names
     * @param builder the result being built
     * @param value   reads one field of the document as a string, {@code null} when absent
     * @return the builder
     */
    public static com.viglet.turing.commons.se.similar.TurSESimilarResult.TurSESimilarResultBuilder withCard(
            TurSESite site,
            com.viglet.turing.commons.se.similar.TurSESimilarResult.TurSESimilarResultBuilder builder,
            java.util.function.Function<String, String> value) {
        TurSESite fields = site == null ? new TurSESite(null, null, null) : site;
        return builder.image(value.apply(fields.imageFieldOrDefault()))
                .excerpt(value.apply(fields.descriptionFieldOrDefault()));
    }
}

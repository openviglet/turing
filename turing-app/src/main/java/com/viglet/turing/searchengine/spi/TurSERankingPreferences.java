/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.searchengine.spi;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.viglet.turing.commons.se.TurSEParameters;

/**
 * T1410 — a request's preferences ({@code prefer: ["site_key:projetos"]}, and the
 * {@code SET_BOOST_QUERY} search rule) as ranking expressions the engines apply beside
 * the site's own: each raises the score of the documents it describes and never changes
 * which documents match. A preference weighs half the site's lightest expression (1 when
 * the site has none), so it breaks a tie without outranking what the site set.
 *
 * <p>A preference is {@code field:value}, an exact match on a field the site configures,
 * optionally {@code field:value^weight} as the search-rule editor writes it: a weight can
 * lower a preference, never lift it above the bound.
 * One on a field the site does not know, with no value, or with a quote or a backslash in
 * it (Solr writes it into {@code bq}) is dropped, and at most {@link #MAX} are read.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public final class TurSERankingPreferences {

    /** How many preferences one request may carry. */
    public static final int MAX = 5;
    /** A preference's weight on a site with no ranking expression of its own. */
    static final float DEFAULT_WEIGHT = 1f;

    private TurSERankingPreferences() {
    }

    /**
     * The site's ranking expressions followed by the request's preferences.
     *
     * @param site       the site's own expressions
     * @param parameters the request, whose {@code boostQueries} hold the preferences
     * @param fieldTypes the site's fields by name
     * @return the expressions to apply
     */
    public static List<TurSERankingExpression> withPreferences(List<TurSERankingExpression> site,
            TurSEParameters parameters, Map<String, ?> fieldTypes) {
        List<TurSERankingExpression> own = site == null ? List.of() : site;
        List<TurSERankingExpression> preferences = preferences(parameters, fieldTypes, weightBelow(own));
        if (preferences.isEmpty()) {
            return own;
        }
        List<TurSERankingExpression> all = new ArrayList<>(own);
        all.addAll(preferences);
        return all;
    }

    /** The request's preferences as expressions of weight {@code weight}. */
    static List<TurSERankingExpression> preferences(TurSEParameters parameters, Map<String, ?> fieldTypes,
            float weight) {
        if (parameters == null || parameters.getBoostQueries() == null || fieldTypes == null) {
            return List.of();
        }
        List<TurSERankingExpression> out = new ArrayList<>();
        for (String preference : parameters.getBoostQueries()) {
            if (out.size() >= MAX) {
                break;
            }
            String text = preference == null ? null : preference.trim();
            float own = weight;
            int caret = text == null ? -1 : text.lastIndexOf('^');
            if (caret > 0) {
                own = Math.min(weight, weightOf(text.substring(caret + 1), weight));
                text = text.substring(0, caret);
            }
            TurSERankingCondition condition = condition(text, fieldTypes);
            if (condition != null && own > 0) {
                out.add(new TurSERankingExpression("prefer " + text, own, List.of(condition)));
            }
        }
        return out;
    }

    private static TurSERankingCondition condition(String preference, Map<String, ?> fieldTypes) {
        if (preference == null) {
            return null;
        }
        int colon = preference.indexOf(':');
        if (colon < 1) {
            return null;
        }
        String field = preference.substring(0, colon).trim();
        String value = preference.substring(colon + 1).trim();
        if (value.isEmpty() || value.indexOf('"') >= 0 || value.indexOf('\\') >= 0
                || !fieldTypes.containsKey(field)) {
            return null;
        }
        return new TurSERankingCondition(field, TurSERankingCondition.Kind.IS, value);
    }

    private static float weightOf(String text, float fallback) {
        try {
            float parsed = Float.parseFloat(text.trim());
            return Float.isFinite(parsed) ? parsed : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** Half the site's lightest positive weight, or {@link #DEFAULT_WEIGHT} when it has none. */
    static float weightBelow(List<TurSERankingExpression> site) {
        float lightest = Float.MAX_VALUE;
        for (TurSERankingExpression expression : site) {
            if (expression.weight() > 0 && !expression.conditions().isEmpty()) {
                lightest = Math.min(lightest, expression.weight());
            }
        }
        return lightest == Float.MAX_VALUE ? DEFAULT_WEIGHT : lightest / 2;
    }
}

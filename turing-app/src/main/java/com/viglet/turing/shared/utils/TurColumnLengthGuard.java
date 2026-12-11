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

import java.lang.reflect.Field;
import java.util.Collection;

import jakarta.persistence.Column;

import com.viglet.turing.shared.exception.TurValidationException;

/**
 * Refuses an entity whose text does not fit its columns, before it is saved
 * (T1467). The database refuses it anyway, but as a
 * {@code DataIntegrityViolationException} the API answered with an HTTP 500
 * that never said which value was too long; this answers HTTP 400 naming the
 * field, its length and the limit.
 *
 * <p>The limit is the {@link Column#length()} the entity declares, read from
 * the entity itself, so the check never drifts from the schema. It covers a
 * {@code String} field and a collection of strings (an element collection,
 * whose {@code @Column} bounds each element), in the class and its
 * superclasses. A field with no {@code @Column}, or a {@code @Lob}, is not
 * bounded here.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public final class TurColumnLengthGuard {

    private TurColumnLengthGuard() {
    }

    /**
     * Checks every bounded text field of {@code entity}.
     *
     * @param what   how the error names the entity, for example "Synonym"
     * @param entity the entity about to be saved; {@code null} is not checked
     * @throws TurValidationException when a value is longer than its column
     */
    public static void check(String what, Object entity) {
        if (entity == null) {
            return;
        }
        for (Class<?> type = entity.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                Column column = field.getAnnotation(Column.class);
                if (column == null || field.isAnnotationPresent(jakarta.persistence.Lob.class)) {
                    continue;
                }
                checkField(what, entity, field, column.length());
            }
        }
    }

    private static void checkField(String what, Object entity, Field field, int limit) {
        Object value = read(entity, field);
        if (value instanceof String text) {
            refuseOver(what, field.getName(), text, limit);
        } else if (value instanceof Collection<?> values) {
            for (Object element : values) {
                if (element instanceof String text) {
                    refuseOver(what, field.getName(), text, limit);
                }
            }
        }
    }

    private static void refuseOver(String what, String name, String text, int limit) {
        if (text.length() > limit) {
            throw new TurValidationException(String.format(
                    "%s %s is %d characters long; at most %d fit", what, name, text.length(), limit));
        }
    }

    private static Object read(Object entity, Field field) {
        try {
            field.setAccessible(true);
            return field.get(entity);
        } catch (IllegalAccessException | RuntimeException e) {
            return null;
        }
    }
}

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

package com.viglet.turing.sn.web.job;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Stream;

import org.apache.commons.lang3.StringUtils;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;

import com.viglet.turing.client.sn.job.TurSNJobAction;
import com.viglet.turing.client.sn.job.TurSNJobItem;
import com.viglet.turing.commons.sn.field.TurSNFieldName;
import com.viglet.turing.shared.utils.TurTikaFileAttributes;

/**
 * T1433 — the title of a document sent with its file and no real title of its
 * own: none, a blank one, or one that only restates the file name its
 * {@code url} ends with (an upload nobody retitled, which a CMS titles from the
 * file name). The zip import is the one place that reads the file, so it names
 * it: the file's own metadata title, else its first non-empty line. With
 * neither, a restated file name stays, and a missing title becomes the
 * {@code url}'s file name. Any other title the source sent is never touched, so
 * a source that does not know this rule sends exactly what it always did.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
final class TurSNFileTitle {

    /** A first line longer than this is a paragraph, cut at a word. */
    static final int MAX_LENGTH = 200;

    private TurSNFileTitle() {
    }

    /** Fills a CREATE's missing or blank title from the file it was sent with. */
    static void fillMissing(TurSNJobItem item, TurTikaFileAttributes file) {
        if (file == null || item == null || item.getTurSNJobAction() != TurSNJobAction.CREATE) {
            return;
        }
        Map<String, Object> attributes = item.getAttributes();
        if (attributes == null) {
            return;
        }
        Object carried = attributes.get(TurSNFieldName.TITLE);
        String url = lastSegment(attributes.get(TurSNFieldName.URL));
        boolean missing = carried == null || StringUtils.isBlank(carried.toString());
        if (!missing && !restatesFileName(carried.toString(), url)) {
            return;
        }
        Stream.of(metadataTitle(file.getMetadata()), firstLine(file.getContent()), missing ? url : null)
                .filter(StringUtils::isNotBlank)
                .findFirst()
                .ifPresent(title -> attributes.put(TurSNFieldName.TITLE, title));
    }

    /**
     * Whether a title only restates a file name: equal once both keep only
     * their letters and digits, a {@code -N} a CMS adds to a repeated name
     * aside. Case counts, since an upload keeps its file's own case.
     */
    static boolean restatesFileName(String title, String fileName) {
        if (fileName == null) {
            return false;
        }
        String bare = bare(title);
        return !bare.isEmpty() && (bare.equals(bare(fileName)) || bare.equals(bare(fileName.replaceFirst("-\\d+$", ""))));
    }

    private static String bare(String text) {
        return text.replaceAll("[^\\p{L}\\p{N}]+", "");
    }

    private static String metadataTitle(Metadata metadata) {
        return metadata == null ? null : StringUtils.normalizeSpace(metadata.get(TikaCoreProperties.TITLE));
    }

    private static String firstLine(String content) {
        if (content == null) {
            return null;
        }
        return content.lines()
                .map(StringUtils::normalizeSpace)
                .filter(StringUtils::isNotBlank)
                .findFirst()
                .map(TurSNFileTitle::cut)
                .orElse(null);
    }

    private static String cut(String line) {
        if (line.length() <= MAX_LENGTH) {
            return line;
        }
        int space = line.lastIndexOf(' ', MAX_LENGTH);
        return line.substring(0, space > 0 ? space : MAX_LENGTH) + "…";
    }

    private static String lastSegment(Object url) {
        if (url == null) {
            return null;
        }
        try {
            String path = URI.create(url.toString().trim()).getPath();
            if (path == null) {
                return null;
            }
            String name = URLDecoder.decode(StringUtils.substringAfterLast("/" + path, "/"), StandardCharsets.UTF_8);
            return StringUtils.trimToNull(name.contains(".") ? StringUtils.substringBeforeLast(name, ".") : name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}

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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
 * it: the file's own metadata title, else its first heading. With neither, a
 * restated file name stays, and a missing title becomes the {@code url}'s file
 * name, made readable. Any other title the source sent is never touched, so a
 * source that does not know this rule sends exactly what it always did.
 *
 * <p>T1437 — the first heading is not always the first line. A cover title
 * wrapped over two all-caps lines ("MANUAL DE" / "FORMATTING GUIDE") is joined
 * into one, and a letterhead (the institution's name printed on every cover) is
 * skipped: a line among the leading lines of two or more files of the same
 * import batch. A batch of one cannot tell a letterhead from a title, so there
 * its first line still names the file.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
public final class TurSNFileTitle {

    /** A first line longer than this is a paragraph, cut at a word. */
    static final int MAX_LENGTH = 200;

    /** T1437 — how many leading lines of a file a letterhead can sit in. */
    static final int LEADING_LINES = 3;

    /** T1437 — the most lines a wrapped all-caps heading is joined from. */
    static final int MAX_HEADING_LINES = 3;

    /** T1437 — an all-caps line longer than this is body text, never a wrapped heading. */
    static final int MAX_HEADING_LINE = 80;

    private TurSNFileTitle() {
    }

    /** One item of an import and the file it was sent with. */
    record Sent(TurSNJobItem item, TurTikaFileAttributes file) {
    }

    /** Fills a CREATE's missing or blank title from the file it was sent with. */
    static void fillMissing(TurSNJobItem item, TurTikaFileAttributes file) {
        fillMissing(List.of(new Sent(item, file)));
    }

    /**
     * T1437 — fills the titles of one import batch together, so a line every
     * cover shares is seen as the letterhead it is.
     */
    static void fillMissing(List<Sent> batch) {
        Set<String> letterheads = letterheads(batch);
        batch.forEach(sent -> fill(sent.item(), sent.file(), letterheads));
    }

    private static void fill(TurSNJobItem item, TurTikaFileAttributes file, Set<String> letterheads) {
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
        Stream.of(metadataTitle(file.getMetadata()), heading(file.getContent(), letterheads),
                missing ? readable(url) : null)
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
        return !bare.isEmpty() && (bare.equals(bare(fileName)) || bare.equals(bare(withoutCopyNumber(fileName))));
    }

    /**
     * T1444 — whether a title only restates the file name {@code url} ends with,
     * by the rule {@link #restatesFileName(String, String)} states: what a
     * spotlight document's stored title is checked against.
     */
    public static boolean restatesFileNameOf(String title, String url) {
        return title != null && restatesFileName(title, lastSegment(url));
    }

    private static String withoutCopyNumber(String fileName) {
        return fileName.replaceFirst("-\\d+$", "");
    }

    private static String bare(String text) {
        return text.replaceAll("[^\\p{L}\\p{N}]+", "");
    }

    /** T1437 — a file name as words: {@code Style_Guide_2025-2} reads "Style Guide 2025". */
    static String readable(String fileName) {
        if (fileName == null) {
            return null;
        }
        return StringUtils.trimToNull(StringUtils.normalizeSpace(withoutCopyNumber(fileName).replaceAll("[_\\-.+]+", " ")));
    }

    private static String metadataTitle(Metadata metadata) {
        return metadata == null ? null : StringUtils.normalizeSpace(metadata.get(TikaCoreProperties.TITLE));
    }

    /** The lines that sit among the leading lines of two or more files of the batch. */
    private static Set<String> letterheads(List<Sent> batch) {
        Map<String, Integer> files = new HashMap<>();
        for (Sent sent : batch) {
            if (sent.file() == null) {
                continue;
            }
            new HashSet<>(lines(sent.file().getContent()).stream().limit(LEADING_LINES).map(TurSNFileTitle::key)
                    .toList()).forEach(line -> files.merge(line, 1, Integer::sum));
        }
        Set<String> shared = new HashSet<>();
        files.forEach((line, count) -> {
            if (count > 1) {
                shared.add(line);
            }
        });
        return shared;
    }

    private static String key(String line) {
        return line.toLowerCase(Locale.ROOT);
    }

    private static List<String> lines(String content) {
        if (content == null) {
            return List.of();
        }
        return content.lines().map(StringUtils::normalizeSpace).filter(StringUtils::isNotBlank).toList();
    }

    /**
     * The file's first heading: its first line that is no letterhead, joined with
     * the all-caps lines right after it when it is a short all-caps line itself.
     */
    private static String heading(String content, Set<String> letterheads) {
        if (content == null) {
            return null;
        }
        List<String> raw = content.lines().map(StringUtils::normalizeSpace).toList();
        int at = 0;
        while (at < raw.size() && (raw.get(at).isEmpty() || letterheads.contains(key(raw.get(at))))) {
            at++;
        }
        if (at >= raw.size()) {
            return null;
        }
        StringBuilder heading = new StringBuilder(raw.get(at));
        if (wrappable(raw.get(at))) {
            List<String> joined = new ArrayList<>(List.of(raw.get(at)));
            for (int next = at + 1; next < raw.size() && joined.size() < MAX_HEADING_LINES; next++) {
                String line = raw.get(next);
                if (!wrappable(line) || letterheads.contains(key(line))
                        || heading.length() + 1 + line.length() > MAX_LENGTH) {
                    break;
                }
                joined.add(line);
                heading.append(' ').append(line);
            }
        }
        return cut(heading.toString());
    }

    /** A short line with letters, all of them capitals: a piece of a cover heading. */
    private static boolean wrappable(String line) {
        return !line.isEmpty() && line.length() <= MAX_HEADING_LINE && line.chars().anyMatch(Character::isLetter)
                && line.equals(line.toUpperCase(Locale.ROOT));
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

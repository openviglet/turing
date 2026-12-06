/*
 * Copyright (C) 2016-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 */
package com.viglet.turing.auth.security.abuse;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.SequenceInputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

/**
 * T1425 — a request whose body a filter has read the head of and the rest of
 * the chain still reads whole: the bytes read first are replayed, then the
 * original stream continues where they stopped. A body longer than the head is
 * never cut, only left unparsed by the filter.
 *
 * @author Alexandre Oliveira
 * @since 2026.3.8
 */
final class TurReplayableBodyRequest extends HttpServletRequestWrapper {

    private final byte[] head;
    private final boolean complete;
    private final InputStream body;
    private ServletInputStream stream;
    private BufferedReader reader;

    private TurReplayableBodyRequest(HttpServletRequest request, byte[] head, boolean complete,
            InputStream rest) {
        super(request);
        this.head = head;
        this.complete = complete;
        this.body = complete ? new ByteArrayInputStream(head)
                : new SequenceInputStream(new ByteArrayInputStream(head), rest);
    }

    /** Reads at most {@code limit} bytes of {@code request}'s body, and wraps it so they are read again. */
    static TurReplayableBodyRequest of(HttpServletRequest request, int limit) throws IOException {
        InputStream in = request.getInputStream();
        byte[] head = in.readNBytes(limit + 1);
        boolean complete = head.length <= limit;
        return new TurReplayableBodyRequest(request, head, complete, in);
    }

    /** The whole body, when it fit in the limit; {@code null} when it did not. */
    byte[] completeBody() {
        return complete ? head : null;
    }

    @Override
    public ServletInputStream getInputStream() {
        if (reader != null) {
            throw new IllegalStateException("getReader() has already been called");
        }
        if (stream == null) {
            stream = new Replay(body);
        }
        return stream;
    }

    @Override
    public BufferedReader getReader() {
        if (stream != null) {
            throw new IllegalStateException("getInputStream() has already been called");
        }
        if (reader == null) {
            String encoding = getCharacterEncoding();
            Charset charset = encoding != null ? Charset.forName(encoding) : StandardCharsets.UTF_8;
            reader = new BufferedReader(new InputStreamReader(body, charset));
        }
        return reader;
    }

    private static final class Replay extends ServletInputStream {

        private final InputStream in;
        private boolean finished;

        Replay(InputStream in) {
            this.in = in;
        }

        @Override
        public int read() throws IOException {
            int b = in.read();
            finished = b < 0;
            return b;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int n = in.read(buffer, offset, length);
            finished = n < 0;
            return n;
        }

        @Override
        public boolean isFinished() {
            return finished;
        }

        @Override
        public boolean isReady() {
            return true;
        }

        @Override
        public void setReadListener(ReadListener listener) {
            throw new UnsupportedOperationException("asynchronous reads are not supported");
        }
    }
}

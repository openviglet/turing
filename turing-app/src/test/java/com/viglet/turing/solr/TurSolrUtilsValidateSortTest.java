package com.viglet.turing.solr;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.sun.net.httpserver.HttpServer;
import com.viglet.turing.persistence.model.se.TurSEInstance;
import com.viglet.turing.plugins.se.TurSEQueryValidation;
import com.viglet.turing.plugins.se.TurSEQueryValidation.Status;

/**
 * Tests {@link TurSolrUtils#validateSort} against a stub HTTP server that
 * mimics Solr's {@code /select} responses.
 *
 * @author Gabriel Gomazako
 * @since 2026.2.9
 */
class TurSolrUtilsValidateSortTest {

    private HttpServer server;
    private final AtomicReference<String> lastQuery = new AtomicReference<>();
    private int status;
    private String body;
    /** When set, the server accepts the request but only answers once the test ends. */
    private volatile boolean hang;
    private final CountDownLatch release = new CountDownLatch(1);
    private final ExecutorService executor = Executors.newCachedThreadPool();

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(executor);
        server.createContext("/solr/site1_pt/select", exchange -> {
            lastQuery.set(URLDecoder.decode(exchange.getRequestURI().getRawQuery(), StandardCharsets.UTF_8));
            if (hang) {
                awaitRelease();
                exchange.close();
                return;
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        release.countDown();
        server.stop(0);
        executor.shutdownNow();
    }

    private void awaitRelease() {
        try {
            release.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private TurSEInstance instance() {
        TurSEInstance instance = new TurSEInstance();
        instance.setEndpointUrl("http://127.0.0.1:" + server.getAddress().getPort());
        return instance;
    }

    @Test
    void acceptedSortIsValidAndSentAsRowsZeroQuery() {
        status = 200;
        body = "{\"response\":{\"numFound\":0,\"docs\":[]}}";

        TurSEQueryValidation result = TurSolrUtils.validateSort(instance(), "site1_pt",
                "query({!field f=periodo op=Contains v='NOW/HOUR'},0) desc");

        assertThat(result.status()).isEqualTo(Status.VALID);
        assertThat(lastQuery.get())
                .contains("rows=0")
                .contains("sort=query({!field f=periodo op=Contains v='NOW/HOUR'},0) desc");
    }

    @Test
    void solrBadRequestIsInvalidWithSolrMessage() {
        status = 400;
        body = "{\"error\":{\"msg\":\"Can't determine a Sort Order (asc or desc) in sort spec\",\"code\":400}}";

        TurSEQueryValidation result = TurSolrUtils.validateSort(instance(), "site1_pt", "query(bad asc");

        assertThat(result.status()).isEqualTo(Status.INVALID);
        assertThat(result.message()).isEqualTo("Can't determine a Sort Order (asc or desc) in sort spec");
    }

    @Test
    void otherErrorsMeanUnavailable() {
        status = 500;
        body = "boom";

        TurSEQueryValidation result = TurSolrUtils.validateSort(instance(), "site1_pt", "score desc");

        assertThat(result.status()).isEqualTo(Status.UNAVAILABLE);
        assertThat(result.message()).contains("HTTP 500").contains("boom");
    }

    @Test
    void unreachableSolrIsUnavailable() {
        TurSEInstance instance = instance();
        server.stop(0);

        TurSEQueryValidation result = TurSolrUtils.validateSort(instance, "site1_pt", "score desc");

        assertThat(result.status()).isEqualTo(Status.UNAVAILABLE);
    }

    @ParameterizedTest
    @ValueSource(strings = { "sort", "boost query" })
    void solrThatDoesNotAnswerInTimeIsUnavailable(String validation) {
        hang = true;
        Duration timeout = Duration.ofMillis(300);

        long start = System.nanoTime();
        TurSEQueryValidation result = validation.equals("sort")
                ? TurSolrUtils.validateSort(instance(), "site1_pt", "score desc", timeout)
                : TurSolrUtils.validateBoostQuery(instance(), "site1_pt", "periodo:NOW/HOUR^5", timeout);
        Duration elapsed = Duration.ofNanos(System.nanoTime() - start);

        assertThat(elapsed).isLessThan(Duration.ofSeconds(3));
        assertThat(result.status()).isEqualTo(Status.UNAVAILABLE);
        assertThat(result.message()).contains("did not respond").doesNotContain("not reachable");
    }

    @Test
    void acceptedBoostQueryIsSentAsEdismaxBq() {
        status = 200;
        body = "{\"response\":{\"numFound\":0,\"docs\":[]}}";

        TurSEQueryValidation result = TurSolrUtils.validateBoostQuery(instance(), "site1_pt",
                "periodo:NOW/HOUR^5");

        assertThat(result.status()).isEqualTo(Status.VALID);
        assertThat(lastQuery.get())
                .contains("rows=0")
                .contains("defType=edismax")
                .contains("bq=periodo:NOW/HOUR^5");
    }

    @Test
    void rejectedBoostQueryIsInvalidWithSolrMessage() {
        status = 400;
        body = "{\"error\":{\"msg\":\"Couldn't parse date because: Improperly formatted datetime: periodo\",\"code\":400}}";

        TurSEQueryValidation result = TurSolrUtils.validateBoostQuery(instance(), "site1_pt",
                "periodo:periodo:NOW/HOUR^5");

        assertThat(result.status()).isEqualTo(Status.INVALID);
        assertThat(result.message()).contains("Improperly formatted datetime");
    }
}

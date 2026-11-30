package com.viglet.turing.solr;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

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

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/solr/site1_pt/select", exchange -> {
            lastQuery.set(URLDecoder.decode(exchange.getRequestURI().getRawQuery(), StandardCharsets.UTF_8));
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
        server.stop(0);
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

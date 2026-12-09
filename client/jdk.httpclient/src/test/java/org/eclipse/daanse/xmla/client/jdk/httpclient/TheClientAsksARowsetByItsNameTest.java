/*
 * Copyright (c) 2026 Contributors to the Eclipse Foundation.
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *   SmartCity Jena - initial
 *   Stefan Bischof (bipolis.org) - initial
 */
package org.eclipse.daanse.xmla.client.jdk.httpclient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.eclipse.daanse.xmla.model.xmla.RequestTypeEnum;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;

/**
 * A rowset the client has no row class for is asked by its name and read as names and values; a bearer token and
 * headers of the caller's own go with every request.
 */
class TheClientAsksARowsetByItsNameTest {

    private static final String ANSWER = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
            + "<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\"><soap:Body>"
            + "<DiscoverResponse xmlns=\"urn:schemas-microsoft-com:xml-analysis\"><return>"
            + "<root xmlns=\"urn:schemas-microsoft-com:xml-analysis:rowset\">"
            + "<row><CATALOG_NAME>Shop</CATALOG_NAME><NOTE><b>bold</b> and plain</NOTE><TAG>a</TAG><TAG>b</TAG>"
            + "<EMPTY/></row><row><CATALOG_NAME>Depot</CATALOG_NAME></row>"
            + "</root></return></DiscoverResponse></soap:Body></soap:Envelope>";

    private HttpServer server;
    private final AtomicReference<String> request = new AtomicReference<>();
    private final AtomicReference<Headers> headers = new AtomicReference<>();

    @BeforeEach
    void serve() throws IOException {
        byte[] answer = ANSWER.getBytes(StandardCharsets.UTF_8);
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/xmla", exchange -> {
            request.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            headers.set(exchange.getRequestHeaders());
            exchange.getResponseHeaders().add("Content-Type", "text/xml; charset=utf-8");
            exchange.sendResponseHeaders(200, answer.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(answer);
            }
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private URI endpoint() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/xmla");
    }

    @Test
    void aRequestTypeTheModelDoesNotKnowIsSentByNameAndItsRowsAreNamesAndValues() throws Exception {
        List<Map<String, String>> rows = EmfXmlaClient.anonymous(endpoint()).discoverRows(
                "DAANSESCHEMA_SOMETHING_NEW", DiscoverRequest.of(RequestTypeEnum.DISCOVER_PROPERTIES)
                        .restrict("CATALOG_NAME", "Shop & Co").catalog("Shop").build());

        assertThat(request.get()).as("the name as given, the restriction escaped")
                .contains("<RequestType>DAANSESCHEMA_SOMETHING_NEW</RequestType>")
                .contains("<CATALOG_NAME>Shop &amp; Co</CATALOG_NAME>").contains("<Catalog>Shop</Catalog>");
        assertThat(rows).as("two rows").hasSize(2);
        assertThat(rows.getFirst()).containsEntry("CATALOG_NAME", "Shop").containsEntry("NOTE", "bold and plain")
                .containsEntry("TAG", "a\nb").containsEntry("EMPTY", "");
        assertThat(rows.getLast()).as("a column the row leaves out is missing").containsOnlyKeys("CATALOG_NAME");
    }

    @Test
    void aBearerTokenAndTheCallersOwnHeadersGoWithEveryRequest() throws Exception {
        EmfXmlaClient client = EmfXmlaClient.bearer(endpoint(), "t0k3n").withHttpHeader("X-Gateway", "one")
                .withHttpHeader("x-gateway", "two").withHttpHeader("X-Trace", "abc");
        client.discoverRows("DISCOVER_PROPERTIES", DiscoverRequest.of(RequestTypeEnum.DISCOVER_PROPERTIES).build());

        assertThat(headers.get().getFirst("Authorization")).isEqualTo("Bearer t0k3n");
        assertThat(headers.get().get("X-Gateway")).as("replaced, not added").containsExactly("two");
        assertThat(headers.get().getFirst("X-Trace")).isEqualTo("abc");
        assertThatThrownBy(() -> client.withHttpHeader("Authorization", "Basic x"))
                .as("a header the client writes itself").isInstanceOf(IllegalArgumentException.class);
    }
}

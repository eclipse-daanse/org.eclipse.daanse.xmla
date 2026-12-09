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
import java.util.concurrent.CopyOnWriteArrayList;

import org.eclipse.daanse.xmla.model.xmla.RequestTypeEnum;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

/**
 * A client logs in once: the request that opens the session carries the credentials, every later one the session
 * alone, until the session ends.
 */
class TheClientLogsInOnceTest {

    private static final String SESSION = "6f1c2e0a-session";

    private static String answer(String header) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\"><soap:Header>" + header
                + "</soap:Header><soap:Body><DiscoverResponse xmlns=\"urn:schemas-microsoft-com:xml-analysis\">"
                + "<return><root xmlns=\"urn:schemas-microsoft-com:xml-analysis:rowset\"/></return>"
                + "</DiscoverResponse></soap:Body></soap:Envelope>";
    }

    /** What one request carried: its Authorization header and its body. */
    private record Sent(String authorization, String body) {
    }

    private HttpServer server;
    private final List<Sent> sent = new CopyOnWriteArrayList<>();

    private URI serving(String header) throws IOException {
        byte[] body = answer(header).getBytes(StandardCharsets.UTF_8);
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/xmla", exchange -> {
            sent.add(new Sent(exchange.getRequestHeaders().getFirst("Authorization"),
                    new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            exchange.getResponseHeaders().add("Content-Type", "text/xml; charset=utf-8");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/xmla");
    }

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void theTokenOpensTheSessionAndTheSessionAloneGoesOn() throws Exception {
        URI endpoint = serving("<Session xmlns=\"urn:schemas-microsoft-com:xml-analysis\" SessionId=\"" + SESSION
                + "\"/>");

        EmfXmlaClient loggedIn = EmfXmlaClient.bearer(endpoint, "a-token")
                .login(DiscoverRequest.of(RequestTypeEnum.DISCOVER_PROPERTIES).build());
        loggedIn.discover(DiscoverRequest.of(RequestTypeEnum.DBSCHEMA_CATALOGS).build());

        assertThat(loggedIn.sessionId()).as("the session the client goes on in").contains(SESSION);
        assertThat(sent).as("the requests sent").hasSize(2);
        assertThat(sent.get(0).authorization()).as("the credentials of the request that opens the session")
                .isEqualTo("Bearer a-token");
        assertThat(sent.get(0).body()).as("the request that opens the session").contains("BeginSession");
        assertThat(sent.get(1).authorization()).as("the credentials of the request in the session").isNull();
        assertThat(sent.get(1).body()).as("the request in the session").contains("SessionId=\"" + SESSION + "\"")
                .doesNotContain("BeginSession");
    }

    @Test
    void aServerThatOpensNoSessionIsNoLogin() throws Exception {
        URI endpoint = serving("");

        assertThatThrownBy(() -> EmfXmlaClient.basic(endpoint, "alice", "secret")
                .login(DiscoverRequest.of(RequestTypeEnum.DISCOVER_PROPERTIES).build()))
                .as("a login the server answers without a session").isInstanceOf(IOException.class)
                .hasMessageContaining("opened no session");
    }

    @Test
    void withoutCredentialsTheClientSendsNone() throws Exception {
        URI endpoint = serving("");

        EmfXmlaClient.basic(endpoint, "alice", "secret").withoutCredentials()
                .discover(DiscoverRequest.of(RequestTypeEnum.DISCOVER_PROPERTIES).build());

        assertThat(sent).as("the requests sent").singleElement()
                .satisfies(one -> assertThat(one.authorization()).as("its credentials").isNull());
    }
}

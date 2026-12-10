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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import javax.xml.stream.XMLStreamException;

import org.eclipse.daanse.xmla.model.io.RowsetCatalog;
import org.eclipse.daanse.xmla.model.io.XmlaMessageCodec;
import org.eclipse.daanse.xmla.model.xmla.RequestTypeEnum;
import org.eclipse.emf.ecore.EAttribute;
import org.eclipse.emf.ecore.EClass;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.sun.net.httpserver.HttpServer;

/**
 * Every rowset Daanse adds, the request types from 109 on, is asked for by its name and read as the model's rows; a
 * request carries the client's ApplicationContext.
 */
class TheClientKnowsTheRowsetsDaanseAddsTest {

    private HttpServer server;
    private final AtomicReference<String> request = new AtomicReference<>();
    private final AtomicReference<byte[]> answer = new AtomicReference<>();

    @BeforeEach
    void serve() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/xmla", exchange -> {
            request.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] written = answer.get();
            exchange.getResponseHeaders().add("Content-Type", "text/xml; charset=utf-8");
            exchange.sendResponseHeaders(200, written.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(written);
            }
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    static Stream<String> daanseRowsets() {
        return RequestTypeEnum.VALUES.stream().filter(type -> type.getValue() >= 109)
                .map(RequestTypeEnum::getName);
    }

    @Test
    void everyRequestTypeFrom109OnIsADaanseRowset() {
        assertThat(daanseRowsets()).as("the request types from 109 on").isNotEmpty()
                .allMatch(name -> name.startsWith("DAANSESCHEMA_"));
    }

    @ParameterizedTest
    @MethodSource("daanseRowsets")
    void aDaanseRowsetIsAskedByItsNameAndReadAsTheModelsRows(String requestType) throws Exception {
        EClass rowClass = RowsetCatalog.forRequestType(requestType).orElseThrow(
                () -> new AssertionError("the client knows no rows of " + requestType));
        EAttribute text = rowClass.getEAllAttributes().stream()
                .filter(attribute -> attribute.getEType().getInstanceClass() == String.class).findFirst()
                .orElseThrow(() -> new AssertionError(requestType + " has no text column"));
        EObject row = EcoreUtil.create(rowClass);
        row.eSet(text, "written by the server");
        answer.set(written(rowClass, row));
        EmfXmlaClient client = EmfXmlaClient
                .anonymous(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/xmla"));

        List<EObject> rows = client.discover(DiscoverRequest.of(RequestTypeEnum.getByName(requestType))
                .property("ApplicationContext", "task 7").build());

        assertThat(request.get()).as("the request names the rowset and carries the client's context")
                .contains(requestType).contains("ApplicationContext").contains("task 7");
        assertThat(rows).as("read as the model's row of %s", requestType).singleElement()
                .satisfies(read -> {
                    assertThat(read.eClass()).isEqualTo(rowClass);
                    assertThat(read.eGet(text)).isEqualTo("written by the server");
                });
    }

    private static byte[] written(EClass rowClass, EObject row) {
        try {
            ByteArrayOutputStream written = new ByteArrayOutputStream();
            XmlaMessageCodec.writeDiscoverResponse(written, List.of(), rowClass, List.of(row).iterator());
            return written.toByteArray();
        } catch (XMLStreamException failed) {
            throw new AssertionError("the answer could not be written", failed);
        }
    }
}

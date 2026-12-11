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
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import javax.xml.stream.XMLStreamException;

import org.eclipse.daanse.xmla.model.io.XmlaMessageCodec;
import org.eclipse.daanse.xmla.model.rowset.server.DaanseschemaSessionRequestsRow;
import org.eclipse.daanse.xmla.model.rowset.server.RowsetServerFactory;
import org.eclipse.daanse.xmla.model.rowset.server.RowsetServerPackage;
import org.eclipse.daanse.xmla.model.xmla.Discover;
import org.eclipse.daanse.xmla.model.xmla.RequestTypeEnum;
import org.eclipse.daanse.xmla.model.xmla.RestrictionEntry;
import org.eclipse.daanse.xmla.model.xmla.XmlaFactory;
import org.eclipse.emf.ecore.EObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

/** The client asks for DAANSESCHEMA_SESSION_REQUESTS by its name and reads its rows as the model's rows. */
class TheClientReadsTheRequestsOfASessionTest {

    private HttpServer server;
    private final AtomicReference<String> request = new AtomicReference<>();

    @BeforeEach
    void serve() throws IOException {
        byte[] answer = answer();
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/xmla", exchange -> {
            request.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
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

    private static byte[] answer() {
        DaanseschemaSessionRequestsRow row = RowsetServerFactory.eINSTANCE.createDaanseschemaSessionRequestsRow();
        row.setSessionId("s-1");
        row.setRequestOrdinal(2L);
        row.setRequestId("call-7");
        row.setMethod("Discover");
        row.setRequestType("MDSCHEMA_LEVELS");
        row.setRestrictions("<RestrictionList xmlns=\"urn:schemas-microsoft-com:xml-analysis\">"
                + "<CUBE_NAME>Sales</CUBE_NAME></RestrictionList>");
        row.setStartTime(LocalDateTime.of(2026, 12, 4, 8, 0));
        row.setEndTime(LocalDateTime.of(2026, 12, 4, 8, 0, 1));
        row.setSucceeded(Boolean.FALSE);
        row.setErrorCode(3238789134L);
        row.setErrorDescription("refused");
        try {
            ByteArrayOutputStream written = new ByteArrayOutputStream();
            XmlaMessageCodec.writeDiscoverResponse(written, List.of(),
                    RowsetServerPackage.Literals.DAANSESCHEMA_SESSION_REQUESTS_ROW, List.<EObject>of(row).iterator());
            return written.toByteArray();
        } catch (XMLStreamException failed) {
            throw new AssertionError("the answer could not be written", failed);
        }
    }

    @Test
    void theRowsAreReadAsTheModelsRows() throws Exception {
        EmfXmlaClient client = EmfXmlaClient.anonymous(
                URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/xmla"));
        Discover discover = XmlaFactory.eINSTANCE.createDiscover();
        discover.setRequestType(RequestTypeEnum.DAANSESCHEMA_SESSION_REQUESTS);
        discover.setRestrictions(XmlaFactory.eINSTANCE.createRestrictions());
        RestrictionEntry session = XmlaFactory.eINSTANCE.createRestrictionEntry();
        session.setName("SESSION_ID");
        session.setValue("s-1");
        discover.getRestrictions().getRestrictionList().add(session);

        List<EObject> rows = client.discover(discover);

        assertThat(request.get()).as("the request names the rowset").contains("DAANSESCHEMA_SESSION_REQUESTS");
        assertThat(rows).as("one row, read as the model's row").singleElement()
                .isInstanceOf(DaanseschemaSessionRequestsRow.class);
        DaanseschemaSessionRequestsRow read = (DaanseschemaSessionRequestsRow) rows.getFirst();
        assertThat(read.getRequestType()).as("the request type").isEqualTo("MDSCHEMA_LEVELS");
        assertThat(read.getRequestOrdinal()).as("its place in the session").isEqualTo(2L);
        assertThat(read.getErrorCode()).as("the number it was refused with").isEqualTo(3238789134L);
        assertThat(read.getSucceeded()).as("it did not succeed").isFalse();
        assertThat(read.getRestrictions()).as("its restrictions as written").contains("<CUBE_NAME>Sales</CUBE_NAME>");
    }
}

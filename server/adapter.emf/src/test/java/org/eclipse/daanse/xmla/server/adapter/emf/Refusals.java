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
package org.eclipse.daanse.xmla.server.adapter.emf;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import javax.xml.parsers.DocumentBuilderFactory;

import org.eclipse.daanse.xmla.api.SimpleSessionHandler;
import org.eclipse.daanse.xmla.api.XmlaConnector;
import org.eclipse.daanse.xmla.api.XmlaRequest;
import org.eclipse.daanse.xmla.model.xmla.Discover;
import org.eclipse.daanse.xmla.model.xmla.Execute;
import org.eclipse.emf.ecore.EObject;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Sends a request through the transport and reads the fault it answers with as its parts: the fault code and the
 * errors of its detail, each with its number and sentence -- the parts a client reads.
 */
final class Refusals {

    /** One error of a fault's detail. */
    record Error(long code, String description) {
    }

    /** A fault as a client reads it. */
    record Fault(String faultCode, String faultString, List<Error> errors) {
    }

    static final String ENVELOPE = """
            <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">\
            <soap:Header>%s</soap:Header><soap:Body>%s</soap:Body></soap:Envelope>""";

    /** A connector that answers every Discover with no rows and every Execute with nothing. */
    static final XmlaConnector EMPTY = new XmlaConnector() {

        @Override
        public List<EObject> discover(Discover request, XmlaRequest context) {
            return List.of();
        }

        @Override
        public EObject execute(Execute request, XmlaRequest context) {
            return null;
        }
    };

    private Refusals() {
    }

    static String discoverOf(String requestType, String restrictions, String properties) {
        return """
                <Discover xmlns="urn:schemas-microsoft-com:xml-analysis">\
                <RequestType>%s</RequestType>\
                <Restrictions><RestrictionList>%s</RestrictionList></Restrictions>\
                <Properties><PropertyList>%s</PropertyList></Properties></Discover>"""
                .formatted(requestType, restrictions, properties);
    }

    static String send(String headers, String body) {
        return sendWhole(EMPTY, ENVELOPE.formatted(headers, body));
    }

    /** The answer to a whole request as written, to this connector. */
    static String sendWhole(XmlaConnector connector, String envelope) {
        ByteArrayOutputStream answer = new ByteArrayOutputStream();
        new EmfXmlaAdapter(connector, new SimpleSessionHandler() {
        }, null).handle(new ByteArrayInputStream(envelope.getBytes(StandardCharsets.UTF_8)), answer,
                XmlaRequest.anonymous());
        return answer.toString(StandardCharsets.UTF_8);
    }

    private static Document parsed(String answer) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            return factory.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(answer.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception unreadable) {
            throw new AssertionError("the answer is no XML: " + answer, unreadable);
        }
    }

    /** Whether an answer is a SOAP fault. */
    static boolean isFault(String answer) {
        return parsed(answer).getElementsByTagNameNS("*", "Fault").getLength() > 0;
    }

    /** The fault of an answer; the answer must be one. */
    static Fault faultOf(String answer) {
        Document document = parsed(answer);
        NodeList codes = document.getElementsByTagNameNS("*", "faultcode");
        assertThat(codes.getLength()).as("the answer is a fault: %s", answer).isEqualTo(1);
        List<Error> errors = new ArrayList<>();
        NodeList found = document.getElementsByTagNameNS("*", "Error");
        for (int i = 0; i < found.getLength(); i++) {
            Element error = (Element) found.item(i);
            errors.add(new Error(Long.parseLong(error.getAttribute("ErrorCode")), error.getAttribute("Description")));
        }
        return new Fault(codes.item(0).getTextContent(),
                document.getElementsByTagNameNS("*", "faultstring").item(0).getTextContent(), errors);
    }
}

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
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import javax.xml.parsers.DocumentBuilderFactory;

import org.eclipse.daanse.xmla.api.XmlaConnector;
import org.eclipse.daanse.xmla.api.XmlaRequest;
import org.eclipse.daanse.xmla.model.xmla.Discover;
import org.eclipse.daanse.xmla.model.xmla.Execute;
import org.eclipse.emf.ecore.EObject;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * Content takes the five values of [MS-SSAS] 3.1.4.2.2.1.2.1 in any case; any other value, the empty one included,
 * is refused before the request reaches the connector, on Discover and on Execute alike, as Analysis Services refuses
 * it: {@code XMLAnalysisError.0xc10c0023} with the value and the property named.
 */
class AnUnknownContentValueIsRefusedTest {

    private static final String ENVELOPE = """
            <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">\
            <soap:Body>%s</soap:Body></soap:Envelope>""";

    private static String discoverWith(String content) {
        return """
                <Discover xmlns="urn:schemas-microsoft-com:xml-analysis">\
                <RequestType>DISCOVER_PROPERTIES</RequestType>\
                <Restrictions><RestrictionList/></Restrictions>\
                <Properties><PropertyList><Content>%s</Content></PropertyList></Properties></Discover>"""
                .formatted(content);
    }

    private static String executeWith(String content) {
        return """
                <Execute xmlns="urn:schemas-microsoft-com:xml-analysis">\
                <Command><Statement>SELECT FROM [C]</Statement></Command>\
                <Properties><PropertyList><Content>%s</Content></PropertyList></Properties></Execute>"""
                .formatted(content);
    }

    private final AtomicInteger reached = new AtomicInteger();

    private final XmlaConnector counting = new XmlaConnector() {

        @Override
        public List<EObject> discover(Discover request, XmlaRequest context) {
            reached.incrementAndGet();
            return List.of();
        }

        @Override
        public EObject execute(Execute request, XmlaRequest context) {
            reached.incrementAndGet();
            return null;
        }
    };

    private Document send(String body) throws Exception {
        ByteArrayOutputStream answer = new ByteArrayOutputStream();
        new EmfXmlaAdapter(counting, null, null).handle(
                new ByteArrayInputStream(ENVELOPE.formatted(body).getBytes(StandardCharsets.UTF_8)), answer,
                XmlaRequest.anonymous());
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        return factory.newDocumentBuilder().parse(new ByteArrayInputStream(answer.toByteArray()));
    }

    private static String faultCodeOf(Document answer) {
        return answer.getElementsByTagNameNS("*", "faultcode").getLength() == 0 ? null
                : answer.getElementsByTagNameNS("*", "faultcode").item(0).getTextContent();
    }

    private void assertRefused(Document answer, String value) {
        assertThat(faultCodeOf(answer)).as("the fault code for Content '" + value + "'")
                .isEqualTo("XMLAnalysisError.0xc10c0023");
        Element error = (Element) answer.getElementsByTagNameNS("*", "Error").item(0);
        assertThat(error.getAttribute("ErrorCode")).as("the error's number").isEqualTo("3238789155");
        assertThat(error.getAttribute("Description")).as("the error's sentence").isEqualTo(
                "XML for Analysis parser: The '" + value + "' value of the 'Content' XML for Analysis property is not valid.");
        assertThat(reached.get()).as("requests that reached the connector").isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = { "DataIncludeDefaultSlicer", "DataOmitDefaultSlicer", "Cells", "" })
    void anExecuteIsRefused(String value) throws Exception {
        assertRefused(send(executeWith(value)), value);
    }

    @ParameterizedTest
    @ValueSource(strings = { "DataIncludeDefaultSlicer", "Cells" })
    void aDiscoverIsRefused(String value) throws Exception {
        assertRefused(send(discoverWith(value)), value);
    }

    @ParameterizedTest
    @ValueSource(strings = { "None", "schema", "DATA", "SchemaData", "metadata" })
    void theFiveValuesPassInAnyCase(String value) throws Exception {
        Document answer = send(executeWith(value));

        assertThat(faultCodeOf(answer)).as("a fault for Content '" + value + "'").isNull();
        assertThat(reached.get()).as("requests that reached the connector").isEqualTo(1);
    }
}

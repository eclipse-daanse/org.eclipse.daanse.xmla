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
package org.eclipse.daanse.xmla.model.io;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

/** A fault the client reads keeps its fault code and the number of each of its errors. */
class AFaultTellsItsNumbersTest {

    private static final String FAULT = """
            <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body><soap:Fault>\
            <faultcode>XMLAnalysisError.0xc10f0014</faultcode><faultstring>second</faultstring><detail>\
            <Error ErrorCode="3238789153" Description="first" Source="s" HelpFile=""/>\
            <Error ErrorCode="3238985748" Description="second" Source="s" HelpFile=""/>\
            </detail></soap:Fault></soap:Body></soap:Envelope>""";

    private static XmlaFaultException faultOf(String response) {
        try {
            SoapFaultReader.failIfFault(response.getBytes(StandardCharsets.UTF_8));
        } catch (XmlaFaultException fault) {
            return fault;
        }
        return null;
    }

    @Test
    void theFaultCodeIsKept() {
        XmlaFaultException fault = faultOf(FAULT);

        assertThat(fault).as("the fault").isNotNull();
        assertThat(fault.faultCode()).as("the fault code").contains("XMLAnalysisError.0xc10f0014");
    }

    @Test
    void theNumberOfEveryErrorIsKeptInOrder() {
        XmlaFaultException fault = faultOf(FAULT);

        assertThat(fault).as("the fault").isNotNull();
        assertThat(fault.errorCodes()).as("the numbers of the errors").containsExactly(0xC10C0021L, 0xC10F0014L);
        assertThat(fault.details()).as("what the fault said").containsExactly("second", "first", "second");
    }

    @Test
    void aFaultWithoutNumbersHasNone() {
        XmlaFaultException fault = faultOf("""
                <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body><soap:Fault>\
                <faultstring>no</faultstring></soap:Fault></soap:Body></soap:Envelope>""");

        assertThat(fault).as("the fault").isNotNull();
        assertThat(fault.faultCode()).as("the fault code").isEmpty();
        assertThat(fault.errorCodes()).as("the numbers of the errors").isEmpty();
    }
}

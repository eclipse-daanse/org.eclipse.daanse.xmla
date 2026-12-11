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

import org.junit.jupiter.api.Test;

/**
 * A {@code Session} or {@code EndSession} header naming a session the server does not hold is refused with the
 * number and the sentence Analysis Services answers both with.
 */
class AnUnknownSessionIsRefusedAsAnalysisServicesRefusesItTest {

    private static final String UNKNOWN = "11111111-2222-3333-4444-555555555555";

    private static final Refusals.Error NOT_FOUND = new Refusals.Error(0xC10C000AL, "XML for Analysis parser: The '"
            + UNKNOWN + "' session ID cannot be found. Either the session does not exist or it has already expired.");

    private static final String CUBES = Refusals.discoverOf("MDSCHEMA_CUBES", "", "");

    @Test
    void aRequestInAnUnknownSessionIsRefused() {
        Refusals.Fault fault = Refusals.faultOf(Refusals.send(
                "<Session xmlns=\"urn:schemas-microsoft-com:xml-analysis\" SessionId=\"" + UNKNOWN + "\"/>", CUBES));

        assertThat(fault.errors()).as("one error, as Analysis Services lists it").containsExactly(NOT_FOUND);
        assertThat(fault.faultCode()).as("the fault code names the number").isEqualTo("XMLAnalysisError.0xc10c000a");
        assertThat(fault.faultString()).as("the fault string is the sentence").isEqualTo(NOT_FOUND.description());
    }

    @Test
    void endingAnUnknownSessionIsRefusedAlike() {
        Refusals.Fault fault = Refusals.faultOf(Refusals.send(
                "<EndSession xmlns=\"urn:schemas-microsoft-com:xml-analysis\" SessionId=\"" + UNKNOWN + "\"/>",
                CUBES));

        assertThat(fault.errors()).as("one error, as Analysis Services lists it").containsExactly(NOT_FOUND);
        assertThat(fault.faultCode()).isEqualTo("XMLAnalysisError.0xc10c000a");
    }
}

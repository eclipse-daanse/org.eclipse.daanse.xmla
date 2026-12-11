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
 * A {@code Format} the property does not take is refused with the number and the sentence Analysis Services refuses
 * it with; the three values it takes are answered.
 */
class AnUnknownFormatIsRefusedAsAnalysisServicesRefusesItTest {

    @Test
    void anUnknownFormatIsRefused() {
        Refusals.Fault fault = Refusals.faultOf(
                Refusals.send("", Refusals.discoverOf("MDSCHEMA_CUBES", "", "<Format>Nonsense</Format>")));

        Refusals.Error expected = new Refusals.Error(0xC10C0023L,
                "XML for Analysis parser: The 'Nonsense' value of the 'Format' XML for Analysis property is not valid.");
        assertThat(fault.errors()).as("one error, as Analysis Services lists it").containsExactly(expected);
        assertThat(fault.faultCode()).as("the fault code names the number").isEqualTo("XMLAnalysisError.0xc10c0023");
    }

    @Test
    void theValuesTheFormatTakesAreAnswered() {
        for (String format : new String[] { "Tabular", "Multidimensional", "Native" }) {
            String answer = Refusals.send("",
                    Refusals.discoverOf("MDSCHEMA_CUBES", "", "<Format>" + format + "</Format>"));

            assertThat(Refusals.isFault(answer)).as("the answer to Format %s is a fault", format).isFalse();
        }
    }
}

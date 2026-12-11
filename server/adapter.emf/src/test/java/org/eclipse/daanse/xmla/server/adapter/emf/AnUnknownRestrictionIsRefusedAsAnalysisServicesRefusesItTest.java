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

/** A restriction the rowset does not have is refused with the number and the sentence of Analysis Services. */
class AnUnknownRestrictionIsRefusedAsAnalysisServicesRefusesItTest {

    @Test
    void anUnknownRestrictionIsRefusedWithItsNumber() {
        Refusals.Fault fault = Refusals.faultOf(
                Refusals.send("", Refusals.discoverOf("MDSCHEMA_CUBES", "<NO_SUCH_COLUMN>x</NO_SUCH_COLUMN>", "")));

        Refusals.Error expected = new Refusals.Error(0xC10C000EL,
                "XML for Analysis parser: The restriction, NO_SUCH_COLUMN, is not recognized by the server.");
        assertThat(fault.errors()).as("one error, as Analysis Services lists it").containsExactly(expected);
        assertThat(fault.faultCode()).as("the fault code names the number").isEqualTo("XMLAnalysisError.0xc10c000e");
        assertThat(fault.faultString()).as("the fault string is the sentence").isEqualTo(expected.description());
    }
}

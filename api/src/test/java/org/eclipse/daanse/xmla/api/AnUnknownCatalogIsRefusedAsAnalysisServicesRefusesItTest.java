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
package org.eclipse.daanse.xmla.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The refusal of a catalog a request names but the server does not have, or the caller may not use. */
class AnUnknownCatalogIsRefusedAsAnalysisServicesRefusesItTest {

    @Test
    void aCatalogIsRefusedWithTheNumberAndTheSentenceOfAnalysisServices() {
        XmlaRefusedException refused = XmlaRefusedException.noDatabase("ann", "Nowhere");

        assertThat(refused.errors()).as("one error").containsExactly(new XmlaRefusedException.Error(0xC1180001L,
                "Either the user, 'ann', does not have access to the 'Nowhere' database, or the database does not exist."));
        assertThat(refused.errorCode()).as("the number a client reads").isEqualTo(0xC1180001L);
    }
}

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

/** The refusal of a statement that cannot be parsed tells where the parse stopped, at what, and the statement. */
class AStatementThatCannotBeParsedIsRefusedAsAnalysisServicesRefusesItTest {

    @Test
    void theRefusalHasTheNumberAndTheSentenceOfAnalysisServices() {
        XmlaRefusedException refused = XmlaRefusedException.syntaxError(1, 7, "{", "SELEC {1} ON 0 FROM [Shop]");

        assertThat(refused.errors()).as("one error").containsExactly(new XmlaRefusedException.Error(0xC10E0002L,
                "Query (1, 7) Parser: The syntax for '{' is incorrect. (SELEC {1} ON 0 FROM [Shop])."));
    }
}

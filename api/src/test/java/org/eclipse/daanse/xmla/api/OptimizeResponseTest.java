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

/** The bits of DbpropMsmdOptimizeResponse carry the numbers of the specification, and a value is read bit by bit. */
class OptimizeResponseTest {

    @Test
    void theBitsAreTheSpecificationsNumbers() {
        assertThat(OptimizeResponse.AXIS_NORMALIZATION).isEqualTo(1L);
        assertThat(OptimizeResponse.EMPTY_SLICER_AXIS).isEqualTo(2L);
        assertThat(OptimizeResponse.BINARY_DATASET).isEqualTo(4L);
    }

    @Test
    void aValueAsksForTheBitsItHas() {
        // nine is what a spreadsheet client sends: normalised axes and a bit the specification does not name
        assertThat(OptimizeResponse.asks(9L, OptimizeResponse.AXIS_NORMALIZATION)).isTrue();
        assertThat(OptimizeResponse.asks(9L, OptimizeResponse.EMPTY_SLICER_AXIS)).isFalse();
        assertThat(OptimizeResponse.asks(3L, OptimizeResponse.EMPTY_SLICER_AXIS)).isTrue();
    }

    @Test
    void noValueAsksForNothing() {
        assertThat(OptimizeResponse.asks(null, OptimizeResponse.AXIS_NORMALIZATION)).isFalse();
    }
}

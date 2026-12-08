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

/**
 * The bits of the {@code DbpropMsmdOptimizeResponse} property ([MS-SSAS] 3.1.4.2.2.1.2.1): which optimisations of a
 * query answer a client asks for. A bit not named here is one the specification does not name either.
 */
public final class OptimizeResponse {

    /** AXIS_NORMALIZATION: an axis is written as an {@code msxmla:NormTupleSet} ([MS-SSAS] 2.2.4.1.1.2.1.1.6). */
    public static final long AXIS_NORMALIZATION = 0x01L;

    /** EMPTYSLICERAXIS: the slicer axis of an answer holds no information. */
    public static final long EMPTY_SLICER_AXIS = 0x02L;

    /** BINARY_DATASET: an answer uses {@code msxmla:NormAxis} or {@code xmla-ds:CellSet} where it applies. */
    public static final long BINARY_DATASET = 0x04L;

    private OptimizeResponse() {
        // constants only
    }

    /**
     * Whether the property's value asks for that bit.
     *
     * @param value the value the client sent, {@code null} when it sent none
     * @param bit   one of the constants of this class
     */
    public static boolean asks(Long value, long bit) {
        return value != null && (value & bit) != 0;
    }
}

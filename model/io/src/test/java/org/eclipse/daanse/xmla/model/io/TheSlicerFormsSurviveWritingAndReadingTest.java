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

import java.util.List;

import org.eclipse.daanse.xmla.model.mddataset.Axis;
import org.eclipse.daanse.xmla.model.mddataset.AxisInfo;
import org.eclipse.daanse.xmla.model.mddataset.MdDataset;
import org.eclipse.daanse.xmla.model.mddataset.TuplesType;
import org.eclipse.emf.ecore.EObject;
import org.junit.jupiter.api.Test;

/**
 * The three forms of a slicer a server answers with reach a client as they were written: a slicer with its
 * members, the empty slicer bit 0x02 of DbpropMsmdOptimizeResponse asks for (an AxisInfo without hierarchies and an
 * Axis with an empty set of tuples), and no slicer at all (a WHERE set). A dataset without OlapInfo, axes and cells,
 * the answer to Content=Schema, reaches a client as a dataset all the same.
 */
class TheSlicerFormsSurviveWritingAndReadingTest {

    private static final String SLICER = "SlicerAxis";

    @Test
    void aSlicerWithMembersKeepsThem() {
        AxisInfo info = Datasets.FACTORY.createAxisInfo();
        info.setName(SLICER);
        info.getHierarchyInfo().add(Datasets.hierarchyInfo("[Store].[City]"));
        Axis axis = Datasets.FACTORY.createAxis();
        axis.setName(SLICER);
        axis.getSetType().add(Datasets.tuples(List.of(Datasets.member("[Store].[City]", "[Store].[City].[Jena]"))));

        MdDataset read = (MdDataset) Datasets.roundTrip(Datasets.withSlicer(info, axis));

        assertThat(Datasets.axisInfo(read, SLICER).getHierarchyInfo()).extracting(h -> h.getName())
                .containsExactly("[Store].[City]");
        TuplesType tuples = (TuplesType) Datasets.axis(read, SLICER).getSetType().get(0);
        assertThat(Datasets.uniqueName(tuples.getTuple().get(0).getMember().get(0))).isEqualTo("[Store].[City].[Jena]");
    }

    @Test
    void theEmptySlicerStaysEmpty() {
        AxisInfo info = Datasets.FACTORY.createAxisInfo();
        info.setName(SLICER);
        Axis axis = Datasets.FACTORY.createAxis();
        axis.setName(SLICER);
        axis.getSetType().add(Datasets.FACTORY.createTuplesType());

        MdDataset read = (MdDataset) Datasets.roundTrip(Datasets.withSlicer(info, axis));

        assertThat(Datasets.axisInfo(read, SLICER)).as("the slicer's AxisInfo").isNotNull();
        assertThat(Datasets.axisInfo(read, SLICER).getHierarchyInfo()).as("its hierarchies").isEmpty();
        Axis slicer = Datasets.axis(read, SLICER);
        assertThat(slicer).as("the slicer's Axis").isNotNull();
        assertThat(slicer.getSetType()).as("its sets").hasSize(1).first().isInstanceOf(TuplesType.class);
        assertThat(((TuplesType) slicer.getSetType().get(0)).getTuple()).as("the tuples of its set").isEmpty();
    }

    @Test
    void noSlicerStaysNone() {
        MdDataset read = (MdDataset) Datasets.roundTrip(Datasets.withSlicer(null, null));

        assertThat(Datasets.axisInfo(read, SLICER)).as("the slicer's AxisInfo").isNull();
        assertThat(Datasets.axis(read, SLICER)).as("the slicer's Axis").isNull();
        assertThat(Datasets.axis(read, "Axis0")).as("the other axis").isNotNull();
    }

    @Test
    void aDatasetOfSchemaOnlyStaysADataset() {
        EObject answer = Datasets.roundTrip(Datasets.FACTORY.createMdDataset());

        assertThat(answer).as("what a client reads").isInstanceOf(MdDataset.class);
        MdDataset read = (MdDataset) answer;
        assertThat(read.getOlapInfo()).as("OlapInfo").isNull();
        assertThat(read.getAxes()).as("Axes").isNull();
        assertThat(read.getCellData()).as("CellData").isNull();
    }
}

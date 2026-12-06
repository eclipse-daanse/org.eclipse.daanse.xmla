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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;

import javax.xml.stream.XMLStreamException;

import org.eclipse.daanse.xmla.model.mddataset.Axes;
import org.eclipse.daanse.xmla.model.mddataset.AxesInfo;
import org.eclipse.daanse.xmla.model.mddataset.Axis;
import org.eclipse.daanse.xmla.model.mddataset.AxisInfo;
import org.eclipse.daanse.xmla.model.mddataset.CellProperty;
import org.eclipse.daanse.xmla.model.mddataset.HierarchyInfo;
import org.eclipse.daanse.xmla.model.mddataset.MdDataset;
import org.eclipse.daanse.xmla.model.mddataset.MdDatasetFactory;
import org.eclipse.daanse.xmla.model.mddataset.MemberType;
import org.eclipse.daanse.xmla.model.mddataset.OlapInfo;
import org.eclipse.daanse.xmla.model.mddataset.TupleType;
import org.eclipse.daanse.xmla.model.mddataset.TuplesType;
import org.eclipse.emf.ecore.EObject;

/** Small datasets built by hand, and the round trip a dataset makes from a server to a client. */
final class Datasets {

    static final MdDatasetFactory FACTORY = MdDatasetFactory.eINSTANCE;

    private Datasets() {
        // static access only
    }

    /** The dataset written as a server writes it and read back as a client reads it. */
    static EObject roundTrip(EObject dataset) {
        try {
            ByteArrayOutputStream written = new ByteArrayOutputStream();
            XmlaMessageCodec.writeExecuteResponse(written, List.of(), dataset);
            return XmlaMessageCodec.readExecuteResult(new ByteArrayInputStream(written.toByteArray())).payload();
        } catch (XMLStreamException failed) {
            throw new AssertionError("the dataset could not be written and read back", failed);
        }
    }

    /** A dataset with one axis of one member and, where given, a slicer AxisInfo and Axis. */
    static MdDataset withSlicer(AxisInfo slicerInfo, Axis slicerAxis) {
        AxesInfo axesInfo = FACTORY.createAxesInfo();
        AxisInfo columns = FACTORY.createAxisInfo();
        columns.setName("Axis0");
        columns.getHierarchyInfo().add(hierarchyInfo("[Measures]"));
        axesInfo.getAxisInfo().add(columns);
        if (slicerInfo != null) {
            axesInfo.getAxisInfo().add(slicerInfo);
        }
        OlapInfo olapInfo = FACTORY.createOlapInfo();
        olapInfo.setAxesInfo(axesInfo);
        Axes axes = FACTORY.createAxes();
        Axis axis0 = FACTORY.createAxis();
        axis0.setName("Axis0");
        axis0.getSetType().add(tuples(List.of(member("[Measures]", "[Measures].[Revenue]"))));
        axes.getAxis().add(axis0);
        if (slicerAxis != null) {
            axes.getAxis().add(slicerAxis);
        }
        MdDataset dataset = FACTORY.createMdDataset();
        dataset.setOlapInfo(olapInfo);
        dataset.setAxes(axes);
        dataset.setCellData(FACTORY.createCellData());
        return dataset;
    }

    static HierarchyInfo hierarchyInfo(String hierarchy) {
        HierarchyInfo info = FACTORY.createHierarchyInfo();
        info.setName(hierarchy);
        return info;
    }

    /** A Tuples set; each list is one tuple. */
    @SafeVarargs
    static TuplesType tuples(List<MemberType>... tuples) {
        TuplesType set = FACTORY.createTuplesType();
        for (List<MemberType> members : tuples) {
            TupleType tuple = FACTORY.createTupleType();
            tuple.getMember().addAll(members);
            set.getTuple().add(tuple);
        }
        return set;
    }

    static MemberType member(String hierarchy, String uniqueName) {
        MemberType member = FACTORY.createMemberType();
        member.setHierarchy(hierarchy);
        CellProperty name = FACTORY.createCellProperty();
        name.setTagName("UName");
        name.setValue(uniqueName);
        member.getAny().add(name);
        return member;
    }

    static String uniqueName(MemberType member) {
        return member.getAny().stream().filter(property -> "UName".equals(property.getTagName()))
                .map(CellProperty::getValue).findFirst().orElse(null);
    }

    static AxisInfo axisInfo(MdDataset dataset, String name) {
        return dataset.getOlapInfo().getAxesInfo().getAxisInfo().stream().filter(info -> name.equals(info.getName()))
                .findFirst().orElse(null);
    }

    static Axis axis(MdDataset dataset, String name) {
        return dataset.getAxes().getAxis().stream().filter(axis -> name.equals(axis.getName())).findFirst()
                .orElse(null);
    }
}

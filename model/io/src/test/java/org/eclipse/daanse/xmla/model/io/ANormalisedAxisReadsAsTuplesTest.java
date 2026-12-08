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
import org.eclipse.daanse.xmla.model.mddataset.MdDataset;
import org.eclipse.daanse.xmla.model.mddataset.MemberType;
import org.eclipse.daanse.xmla.model.mddataset.TupleType;
import org.eclipse.daanse.xmla.model.mddataset.TuplesType;
import org.eclipse.daanse.xmla.model.msxmla.NormTupleSet;
import org.junit.jupiter.api.Test;

/**
 * A normalised axis offers its tuples as a Tuples set does: each reference replaced by the member it points at, in
 * the order of the references, with the reference's display information where a tuple member carries it, after the
 * level number. The lookup stays as it was read.
 */
class ANormalisedAxisReadsAsTuplesTest {

    private static List<List<String>> uniqueNames(TuplesType tuples) {
        return tuples.getTuple().stream()
                .map(tuple -> tuple.getMember().stream().map(Datasets::uniqueName).toList()).toList();
    }

    private static List<String> tags(MemberType member) {
        return member.getAny().stream().map(property -> property.getTagName()).toList();
    }

    @Test
    void theReferencesBecomeTheirMembers() {
        TuplesType tuples = NormalisedAxes.tuplesOf(ANormalisedAxisSurvivesWritingAndReadingTest.citiesByYears());

        assertThat(uniqueNames(tuples)).containsExactly(
                List.of("[Store].[City].[Jena]", "[Ordered].[Year].[2024]"),
                List.of("[Store].[City].[Jena]", "[Ordered].[Year].[2025]"),
                List.of("[Store].[City].[Lyon]", "[Ordered].[Year].[2024]"),
                List.of("[Store].[City].[Lyon]", "[Ordered].[Year].[2025]"));
        assertThat(tuples.getTuple().get(2).getMember().get(0).getHierarchy()).isEqualTo("[Store].[City]");
    }

    @Test
    void theDisplayInformationOfAReferenceStandsOnItsMember() {
        TuplesType tuples = NormalisedAxes.tuplesOf(ANormalisedAxisSurvivesWritingAndReadingTest.citiesByYears());

        MemberType second = tuples.getTuple().get(1).getMember().get(1);
        assertThat(tags(second)).as("the elements of the member").containsExactly("UName", "DisplayInfo");
        assertThat(second.getAny().get(1).getValue()).isEqualTo(String.valueOf(0x20000));
    }

    @Test
    void theLookupStaysAsItWasRead() {
        NormTupleSet set = ANormalisedAxisSurvivesWritingAndReadingTest.citiesByYears();

        NormalisedAxes.tuplesOf(set);

        assertThat(set.getMembersLookup().getMembers().get(0).getMember()).extracting(this::tagsOf)
                .as("the lookup's members").containsOnly(List.of("UName"));
    }

    private List<String> tagsOf(MemberType member) {
        return tags(member);
    }

    @Test
    void aDatasetIsGivenTuplesOnEveryNormalisedAxis() {
        MdDataset dataset = Datasets.withSlicer(null, null);
        Axis rows = Datasets.FACTORY.createAxis();
        rows.setName("Axis1");
        rows.getSetType().add(ANormalisedAxisSurvivesWritingAndReadingTest.citiesByYears());
        dataset.getAxes().getAxis().add(rows);

        MdDataset read = NormalisedAxes.withTuples((MdDataset) Datasets.roundTrip(dataset));

        Axis axis1 = Datasets.axis(read, "Axis1");
        assertThat(axis1.getSetType()).hasSize(1).first().isInstanceOf(TuplesType.class);
        assertThat(uniqueNames((TuplesType) axis1.getSetType().get(0))).hasSize(4);
        TupleType first = ((TuplesType) Datasets.axis(read, "Axis0").getSetType().get(0)).getTuple().get(0);
        assertThat(Datasets.uniqueName(first.getMember().get(0))).as("the axis that was Tuples already")
                .isEqualTo("[Measures].[Revenue]");
    }
}

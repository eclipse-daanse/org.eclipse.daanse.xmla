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
package org.eclipse.daanse.xmla.client.jdk.httpclient;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import javax.xml.stream.XMLStreamException;

import org.eclipse.daanse.xmla.model.io.NormalisedAxes;
import org.eclipse.daanse.xmla.model.io.XmlaMessageCodec;
import org.eclipse.daanse.xmla.model.mddataset.Axes;
import org.eclipse.daanse.xmla.model.mddataset.Axis;
import org.eclipse.daanse.xmla.model.mddataset.CellProperty;
import org.eclipse.daanse.xmla.model.mddataset.MdDataset;
import org.eclipse.daanse.xmla.model.mddataset.MdDatasetFactory;
import org.eclipse.daanse.xmla.model.mddataset.MemberType;
import org.eclipse.daanse.xmla.model.mddataset.MembersType;
import org.eclipse.daanse.xmla.model.mddataset.TuplesType;
import org.eclipse.daanse.xmla.model.msxmla.MsXmlaFactory;
import org.eclipse.daanse.xmla.model.msxmla.NormTupleSet;
import org.eclipse.daanse.xmla.model.msxmla.NormTupleSetMembersLookup;
import org.eclipse.daanse.xmla.model.msxmla.NormTuplesType;
import org.eclipse.daanse.xmla.model.msxmla.NormTuplesTypeNormTuple;
import org.eclipse.daanse.xmla.model.msxmla.NormTuplesTypeNormTupleMemberRef;
import org.eclipse.daanse.xmla.model.xmla.PropertyList;
import org.eclipse.daanse.xmla.model.xmla.Statement;
import org.eclipse.daanse.xmla.model.xmla.XmlaFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

/**
 * A server that answers a statement with a normalised axis, as Analysis Services does when bit 0x01 of
 * DbpropMsmdOptimizeResponse is set: the client reads the axis in its normalised form, and the dataset offers its
 * tuples as a Tuples set holds them.
 */
class TheClientOffersANormalisedAnswerAsTuplesTest {

    private HttpServer server;

    private final AtomicReference<String> request = new AtomicReference<>();

    @BeforeEach
    void serve() throws IOException {
        byte[] answer = answer();
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/xmla", exchange -> {
            request.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.getResponseHeaders().add("Content-Type", "text/xml; charset=utf-8");
            exchange.sendResponseHeaders(200, answer.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(answer);
            }
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private static byte[] answer() {
        MdDatasetFactory datasets = MdDatasetFactory.eINSTANCE;
        MsXmlaFactory msxmla = MsXmlaFactory.eINSTANCE;
        NormTupleSet set = msxmla.createNormTupleSet();
        NormTuplesType tuples = msxmla.createNormTuplesType();
        for (int[] ordinals : new int[][] { { 0, 0 }, { 1, 0 } }) {
            NormTuplesTypeNormTuple tuple = msxmla.createNormTuplesTypeNormTuple();
            for (int ordinal : ordinals) {
                NormTuplesTypeNormTupleMemberRef reference = msxmla.createNormTuplesTypeNormTupleMemberRef();
                reference.setMemberOrdinal(ordinal);
                reference.setMemberDispInfo(0);
                tuple.getMemberRef().add(reference);
            }
            tuples.getNormTuple().add(tuple);
        }
        set.setNormTuples(tuples);
        NormTupleSetMembersLookup lookup = msxmla.createNormTupleSetMembersLookup();
        lookup.getMembers().add(members("[Store].[City]", "[Store].[City].[Jena]", "[Store].[City].[Lyon]"));
        lookup.getMembers().add(members("[Measures]", "[Measures].[Revenue]"));
        set.setMembersLookup(lookup);
        Axis rows = datasets.createAxis();
        rows.setName("Axis0");
        rows.getSetType().add(set);
        Axes axes = datasets.createAxes();
        axes.getAxis().add(rows);
        MdDataset dataset = datasets.createMdDataset();
        dataset.setAxes(axes);
        try {
            ByteArrayOutputStream written = new ByteArrayOutputStream();
            XmlaMessageCodec.writeExecuteResponse(written, List.of(), dataset);
            return written.toByteArray();
        } catch (XMLStreamException failed) {
            throw new AssertionError("the answer could not be written", failed);
        }
    }

    private static MembersType members(String hierarchy, String... uniqueNames) {
        MembersType members = MdDatasetFactory.eINSTANCE.createMembersType();
        for (String uniqueName : uniqueNames) {
            MemberType member = MdDatasetFactory.eINSTANCE.createMemberType();
            member.setHierarchy(hierarchy);
            CellProperty name = MdDatasetFactory.eINSTANCE.createCellProperty();
            name.setTagName("UName");
            name.setValue(uniqueName);
            member.getAny().add(name);
            members.getMember().add(member);
        }
        return members;
    }

    private MdDataset execute() throws Exception {
        EmfXmlaClient client = EmfXmlaClient
                .anonymous(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/xmla"));
        Statement statement = XmlaFactory.eINSTANCE.createStatement();
        statement.setStatement("SELECT [Measures].[Revenue] * [Store].[City].[City].Members ON 0 FROM [Shop]");
        PropertyList properties = XmlaFactory.eINSTANCE.createPropertyList();
        properties.setDbpropMsmdOptimizeResponse(1L);
        return (MdDataset) client.execute(statement, properties).payload();
    }

    @Test
    void theAxisArrivesNormalised() throws Exception {
        MdDataset dataset = execute();

        assertThat(request.get()).as("the request").contains("DbpropMsmdOptimizeResponse");
        assertThat(dataset.getAxes().getAxis().get(0).getSetType()).as("the sets of the axis").hasSize(1).first()
                .isInstanceOf(NormTupleSet.class);
    }

    @Test
    void theDatasetOffersItsTuples() throws Exception {
        MdDataset dataset = NormalisedAxes.withTuples(execute());

        TuplesType tuples = (TuplesType) dataset.getAxes().getAxis().get(0).getSetType().get(0);
        List<List<String>> names = tuples.getTuple().stream().map(tuple -> tuple.getMember().stream()
                .map(member -> member.getAny().get(0).getValue()).toList()).toList();
        assertThat(names).containsExactly(List.of("[Store].[City].[Jena]", "[Measures].[Revenue]"),
                List.of("[Store].[City].[Lyon]", "[Measures].[Revenue]"));
    }
}

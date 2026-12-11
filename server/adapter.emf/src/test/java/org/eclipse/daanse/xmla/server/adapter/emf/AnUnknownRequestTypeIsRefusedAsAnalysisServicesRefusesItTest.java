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

import java.util.List;

import org.eclipse.daanse.xmla.api.XmlaConnector;
import org.eclipse.daanse.xmla.api.XmlaRefusedException;
import org.eclipse.daanse.xmla.api.XmlaRequest;
import org.eclipse.daanse.xmla.model.xmla.Discover;
import org.eclipse.daanse.xmla.model.xmla.Execute;
import org.eclipse.emf.ecore.EObject;
import org.junit.jupiter.api.Test;

/**
 * A request type the server does not know is refused as Analysis Services refuses it: the request type it does not
 * recognise, then where in the request it stood -- for the request below, line 1, column 181, as Analysis Services
 * answered the same bytes. The fault code and the fault string are the last error's.
 */
class AnUnknownRequestTypeIsRefusedAsAnalysisServicesRefusesItTest {

    private static final String REQUEST = "<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\">"
            + "<soap:Body><Discover xmlns=\"urn:schemas-microsoft-com:xml-analysis\">"
            + "<RequestType>MDSCHEMA_NOTHING</RequestType><Restrictions><RestrictionList></RestrictionList>"
            + "</Restrictions><Properties><PropertyList></PropertyList></Properties></Discover>"
            + "</soap:Body></soap:Envelope>";

    private static final Refusals.Error NOT_RECOGNIZED = new Refusals.Error(0xC10C0021L,
            "XML for Analysis parser: The 'MDSCHEMA_NOTHING' request type was not recognized by the server.");

    @Test
    void theRequestTypeAndWhereItStoodAreBothNamed() {
        Refusals.Fault fault = Refusals.faultOf(Refusals.sendWhole(Refusals.EMPTY, REQUEST));

        Refusals.Error where = new Refusals.Error(0xC10F0014L,
                "An error occurred while parsing the 'RequestType' element at line 1, column 181 "
                        + "('urn:schemas-microsoft-com:xml-analysis' namespace) under Envelope/Body/Discover/RequestType.");
        assertThat(fault.errors()).as("the two errors, in the order Analysis Services lists them")
                .containsExactly(NOT_RECOGNIZED, where);
        assertThat(fault.faultCode()).as("the last error's number").isEqualTo("XMLAnalysisError.0xc10f0014");
        assertThat(fault.faultString()).as("the last error's sentence").isEqualTo(where.description());
    }

    @Test
    void aTypeTheModelKnowsButNothingServesCarriesTheSameNumber() {
        XmlaConnector servesNothing = new XmlaConnector() {

            @Override
            public List<EObject> discover(Discover request, XmlaRequest context) {
                throw XmlaRefusedException.unknownRequestType(request.getRequestType().getLiteral());
            }

            @Override
            public EObject execute(Execute request, XmlaRequest context) {
                return null;
            }
        };

        Refusals.Fault fault = Refusals.faultOf(Refusals.sendWhole(servesNothing,
                Refusals.ENVELOPE.formatted("", Refusals.discoverOf("DISCOVER_JOBS", "", ""))));

        assertThat(fault.errors()).as("the request type it does not recognise").containsExactly(new Refusals.Error(
                0xC10C0021L, "XML for Analysis parser: The 'DISCOVER_JOBS' request type was not recognized by the server."));
    }
}

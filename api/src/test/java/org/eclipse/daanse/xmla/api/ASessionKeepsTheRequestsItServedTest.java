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

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * A session keeps the requests it served, in order and numbered from one, up to a fixed number: the oldest goes when
 * a new one comes, so a long session holds bounded memory.
 */
class ASessionKeepsTheRequestsItServedTest {

    private static XmlaSessionRequest discover(String requestType, Long errorCode) {
        Instant now = Instant.now();
        return new XmlaSessionRequest(0, "Discover", requestType, "Shop", Map.of("CUBE_NAME", "Shop"),
                Map.of("Format", "Tabular"), "call-1", null, now, now, errorCode,
                errorCode == null ? null : "refused");
    }

    @Test
    void theRequestsAreKeptInOrderAndNumbered() {
        XmlaSession session = new XmlaSession("s", Instant.now());
        session.served(discover("MDSCHEMA_CUBES", null));
        session.served(discover("MDSCHEMA_LEVELS", 3238789134L));

        List<XmlaSessionRequest> requests = session.requests();
        assertThat(requests).as("the requests the session served").extracting(XmlaSessionRequest::requestType)
                .containsExactly("MDSCHEMA_CUBES", "MDSCHEMA_LEVELS");
        assertThat(requests).as("numbered from one in the order served").extracting(XmlaSessionRequest::ordinal)
                .containsExactly(1L, 2L);
        assertThat(requests.get(1).succeeded()).as("a request answered with an error did not succeed").isFalse();
        assertThat(requests.get(0).succeeded()).as("a request answered without one did").isTrue();
    }

    @Test
    void onlyTheLatestAreKept() {
        XmlaSession session = new XmlaSession("s", Instant.now());
        for (int i = 0; i < XmlaSession.KEPT_REQUESTS + 5; i++) {
            session.served(discover("MDSCHEMA_CUBES", null));
        }

        List<XmlaSessionRequest> requests = session.requests();
        assertThat(requests).as("a session keeps a bounded number of requests").hasSize(XmlaSession.KEPT_REQUESTS);
        assertThat(requests.getFirst().ordinal()).as("the oldest went first; the numbering goes on")
                .isEqualTo(6L);
    }

    @Test
    void aLongStatementIsCut() {
        XmlaSession session = new XmlaSession("s", Instant.now());
        Instant now = Instant.now();
        String statement = "x".repeat(XmlaSessionRequest.KEPT_TEXT + 10);
        session.served(new XmlaSessionRequest(0, "Execute", "Statement", "Shop", Map.of(), Map.of(), null, statement,
                now, now, null, null));

        assertThat(session.requests().getFirst().commandText()).as("a statement is kept up to a fixed length")
                .hasSize(XmlaSessionRequest.KEPT_TEXT);
    }
}

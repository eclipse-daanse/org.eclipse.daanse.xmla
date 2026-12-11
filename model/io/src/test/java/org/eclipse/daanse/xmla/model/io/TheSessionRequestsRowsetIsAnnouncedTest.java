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
import java.util.Set;

import org.eclipse.emf.ecore.EObject;
import org.junit.jupiter.api.Test;

/**
 * DAANSESCHEMA_SESSION_REQUESTS is a rowset of the model like any other: a client can ask for it by name, and
 * DISCOVER_SCHEMA_ROWSETS announces it with its GUID, its restrictions and their mask.
 */
class TheSessionRequestsRowsetIsAnnouncedTest {

    private static final String SESSION_REQUESTS = "DAANSESCHEMA_SESSION_REQUESTS";

    @Test
    void itIsARowsetOfTheModel() {
        assertThat(RowsetCatalog.forRequestType(SESSION_REQUESTS)).as("the row class of the rowset").isPresent();
        assertThat(RowsetCatalog.restrictionsClassFor(SESSION_REQUESTS)).as("what may restrict it").isPresent();
    }

    @Test
    void itIsAnnouncedWithItsRestrictionsAndTheirMask() {
        List<EObject> rows = RowsetCatalog.schemaRowsets(Set.of(SESSION_REQUESTS));
        assertThat(rows).as("one row announces the rowset").hasSize(1);
        EObject row = rows.getFirst();

        assertThat(value(row, "schemaGuid")).as("its GUID").isNotNull();
        assertThat(value(row, "restrictionsMask")).as("the mask over its two restrictions").isEqualTo(3L);
        @SuppressWarnings("unchecked")
        List<EObject> restrictions = (List<EObject>) value(row, "restrictions");
        assertThat(restrictions).as("its restrictions in mask order").extracting(each -> value(each, "name"))
                .containsExactly("SESSION_ID", "REQUEST_ID");
    }

    private static Object value(EObject object, String feature) {
        Object value = object.eGet(object.eClass().getEStructuralFeature(feature));
        return value instanceof Number number && !(value instanceof Long) ? number.longValue() : value;
    }
}

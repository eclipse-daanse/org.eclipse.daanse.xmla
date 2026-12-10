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
import java.util.Map;
import java.util.Set;

import org.eclipse.daanse.xmla.model.xmla.RequestTypeEnum;
import org.eclipse.emf.ecore.EObject;
import org.junit.jupiter.api.Test;

/**
 * The rowset of the containers of a catalog's vocabulary -- its business domains, taxonomies and glossaries -- is a
 * rowset of the model like any other: it parses off the wire by its number, and DISCOVER_SCHEMA_ROWSETS announces it
 * with the GUID Daanse gave it, its restrictions in mask order and their mask.
 */
class TheGlossariesRowsetIsAnnouncedTest {

    private record Announced(int number, String guid, List<String> restrictions, long mask) {
    }

    private static final Map<String, Announced> ROWSETS = Map.of("DAANSESCHEMA_GLOSSARIES",
            new Announced(113, "6521E5FF-0CD3-45F3-826F-9ACD13E30FD8",
                    List.of("CATALOG_NAME", "CUBE_NAME", "CONTAINER_KIND", "LANGUAGE", "SCOPE_UNIQUE_NAME",
                            "DEPTH"), 0x3F));

    @Test
    void eachIsAskedForByItsNumber() {
        ROWSETS.forEach((name, announced) -> {
            assertThat(RequestTypeEnum.get(name)).as("%s on the wire", name).isNotNull();
            assertThat(RequestTypeEnum.get(name).getValue()).as("the number of %s", name)
                    .isEqualTo(announced.number());
            assertThat(RowsetCatalog.forRequestType(name)).as("the row class of %s", name).isPresent();
            assertThat(RowsetCatalog.restrictionsClassFor(name)).as("what may restrict %s", name).isPresent();
        });
    }

    @Test
    void eachIsAnnouncedWithItsGuidRestrictionsAndMask() {
        ROWSETS.forEach((name, announced) -> {
            List<EObject> rows = RowsetCatalog.schemaRowsets(Set.of(name));
            assertThat(rows).as("one row announces %s", name).hasSize(1);
            EObject row = rows.getFirst();
            assertThat(String.valueOf(value(row, "schemaGuid"))).as("the GUID of %s", name)
                    .isEqualToIgnoringCase(announced.guid());
            assertThat(value(row, "restrictionsMask")).as("the mask of %s", name).isEqualTo(announced.mask());
            @SuppressWarnings("unchecked")
            List<EObject> restrictions = (List<EObject>) value(row, "restrictions");
            assertThat(restrictions).as("the restrictions of %s in mask order", name)
                    .extracting(each -> value(each, "name")).containsExactlyElementsOf(announced.restrictions());
        });
    }

    private static Object value(EObject object, String feature) {
        Object value = object.eGet(object.eClass().getEStructuralFeature(feature));
        return value instanceof Number number && !(value instanceof Long) ? number.longValue() : value;
    }
}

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
package org.eclipse.daanse.xmla.api.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.eclipse.daanse.xmla.api.XmlaRequest;
import org.junit.jupiter.api.Test;

/**
 * Credentials no registered mechanism reads: the request is served as if it
 * carried none, and the log says so once per scheme - without a word of what
 * the credentials were.
 */
class AuthenticationChainUnclaimedTest {

    private static final String CREDENTIALS = Base64.getEncoder().encodeToString("alice|Reader:secret".getBytes());

    private final AuthenticationChain chain = new AuthenticationChain();

    private static XmlaRequest withAuthorization(String value) {
        return new XmlaRequest(null, null, Map.of("Authorization", List.of(value)), "http://localhost/xmla",
                "127.0.0.1");
    }

    private static XmlaAuthenticator mechanism(String scheme, Function<XmlaRequest, XmlaAuthenticator.Result> answer) {
        return new XmlaAuthenticator() {

            @Override
            public String scheme() {
                return scheme;
            }

            @Override
            public String challenge() {
                return scheme;
            }

            @Override
            public Result authenticate(XmlaRequest request) {
                return answer.apply(request);
            }
        };
    }

    private static XmlaAuthenticator passes(String scheme) {
        return mechanism(scheme, request -> new XmlaAuthenticator.Result.NotMine());
    }

    private static AuthenticatedIdentity identity(String name) {
        return new AuthenticatedIdentity(new NamedPrincipal(name), Set.of(), Claims.none());
    }

    @Test
    void aSchemeNoMechanismIsRegisteredForIsReportedOnce() {
        XmlaRequest request = withAuthorization("Basic " + CREDENTIALS);

        assertThat(chain.unclaimed(request)).hasValueSatisfying(line -> assertThat(line)
                .contains("scheme Basic", "no authenticator is registered for Basic")
                .doesNotContain(CREDENTIALS, "alice", "Reader", "secret"));
        assertThat(chain.unclaimed(request)).as("the next request with the same scheme").isEmpty();
    }

    @Test
    void eachSchemeIsReportedOnceWhateverItsCase() {
        assertThat(chain.unclaimed(withAuthorization("Basic " + CREDENTIALS))).isPresent();
        assertThat(chain.unclaimed(withAuthorization("Bearer eyJhbGciOiJub25lIn0.e30."))).isPresent();
        assertThat(chain.unclaimed(withAuthorization("basic " + CREDENTIALS))).isEmpty();
    }

    @Test
    void aSchemeAMechanismIsRegisteredForIsNotReported() {
        chain.add(passes("Basic"), Map.of());

        assertThat(chain.unclaimed(withAuthorization("Basic " + CREDENTIALS))).isEmpty();
        assertThat(chain.unclaimed(withAuthorization("Negotiate YIIGhgYGKwYBBQUCoIIGejCCBnag")))
                .hasValueSatisfying(line -> assertThat(line).contains("scheme Negotiate"));
    }

    @Test
    void aRequestWithoutCredentialsIsNotReported() {
        assertThat(chain.unclaimed(XmlaRequest.anonymous())).isEmpty();
        assertThat(chain.unclaimed(withAuthorization("  "))).isEmpty();
    }

    /**
     * Without a scheme in front, the first word may itself be the secret: a bare
     * token, or credentials a client sent without saying what they are.
     */
    @Test
    void aHeaderWithoutAReadableSchemeIsReportedWithoutAnyOfIt() {
        assertThat(chain.unclaimed(withAuthorization(CREDENTIALS))).hasValueSatisfying(
                line -> assertThat(line).contains("no readable scheme").doesNotContain(CREDENTIALS));
        assertThat(chain.unclaimed(withAuthorization("Ba\u0001sic " + CREDENTIALS))).as("one report for all of them")
                .isEmpty();
    }

    @Test
    void howManySchemesAreReportedIsBounded() {
        for (int i = 0; i < AuthenticationChain.SCHEMES_REPORTED; i++) {
            assertThat(chain.unclaimed(withAuthorization("Scheme" + i + " x"))).isPresent();
        }

        assertThat(chain.unclaimed(withAuthorization("OneMore x")))
                .as("a client inventing schemes cannot fill the log").isEmpty();
    }

    @Test
    void aRequestServedAnonymouslyIsReportedByTheWalk() {
        XmlaRequest request = withAuthorization("Basic " + CREDENTIALS);

        AuthenticationChain.Outcome outcome = chain.run(request);

        assertThat(((AuthenticationChain.Outcome.Proceed) outcome).request().isAnonymous()).isTrue();
        assertThat(chain.unclaimed(request)).as("the walk made the report already").isEmpty();
    }

    @Test
    void aRequestServedAsAStandInIsReportedByTheWalk() {
        chain.add(mechanism("Fixed", request -> new XmlaAuthenticator.Result.Fallback(identity("nobody"))),
                Map.of());
        XmlaRequest request = withAuthorization("Basic " + CREDENTIALS);

        chain.run(request);

        assertThat(chain.unclaimed(request)).isEmpty();
    }

    @Test
    void aRequestSomeMechanismClaimedIsNotReportedByTheWalk() {
        chain.add(mechanism("Other", request -> XmlaAuthenticator.Result.Authenticated.of(identity("alice"))),
                Map.of());
        XmlaRequest request = withAuthorization("Basic " + CREDENTIALS);

        chain.run(request);

        assertThat(chain.unclaimed(request)).as("not made by the walk, so still to be made").isPresent();
    }
}

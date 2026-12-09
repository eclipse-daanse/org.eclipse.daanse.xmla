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
 *   Stefan Bischof (bipolis.org) - initial
 */
package org.eclipse.daanse.xmla.server.auth.oidc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.annotation.Annotation;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import org.eclipse.daanse.xmla.api.SimpleSessionHandler;
import org.eclipse.daanse.xmla.api.XmlaConnector;
import org.eclipse.daanse.xmla.api.XmlaRequest;
import org.eclipse.daanse.xmla.api.auth.AuthRanking;
import org.eclipse.daanse.xmla.api.auth.AuthenticatedIdentity;
import org.eclipse.daanse.xmla.api.auth.AuthenticationChain;
import org.eclipse.daanse.xmla.api.auth.Claims;
import org.eclipse.daanse.xmla.api.auth.NamedPrincipal;
import org.eclipse.daanse.xmla.api.auth.XmlaAuthenticator;
import org.eclipse.daanse.xmla.client.jdk.httpclient.DiscoverRequest;
import org.eclipse.daanse.xmla.client.jdk.httpclient.EmfXmlaClient;
import org.eclipse.daanse.xmla.model.xmla.Discover;
import org.eclipse.daanse.xmla.model.xmla.Execute;
import org.eclipse.daanse.xmla.model.xmla.RequestTypeEnum;
import org.eclipse.daanse.xmla.server.adapter.emf.AccessPolicy;
import org.eclipse.daanse.xmla.server.adapter.emf.EmfXmlaAdapter;
import org.eclipse.daanse.xmla.server.jdk.httpserver.EmfXmlaHttpHandler;
import org.eclipse.emf.ecore.EObject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;

/**
 * Over HTTP, from the client to the server: a bearer token logs the caller in once, when the session opens, and every
 * later request carries the session alone, yet the server knows who calls. Beside the token, a server with a stand-in
 * serves a client that sends none, as the stand-in.
 */
class ATokenLogsInOnceOverHttpTest {

    private static final String ISSUER = "https://issuer.example.org";
    private static final String AUDIENCE = "daanse-xmla";

    private static RSAKey key;
    private static HttpServer jwks;
    private static String jwksUri;

    private HttpServer xmla;
    private final List<XmlaRequest> seen = new CopyOnWriteArrayList<>();

    @BeforeAll
    static void publishKeys() throws Exception {
        key = new RSAKeyGenerator(2048).keyID("test").generate();
        byte[] body = new JWKSet(key.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
        jwks = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        jwks.createContext("/jwks", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        jwks.start();
        jwksUri = "http://127.0.0.1:" + jwks.getAddress().getPort() + "/jwks";
    }

    @AfterAll
    static void stopKeys() {
        if (jwks != null) {
            jwks.stop(0);
        }
    }

    @AfterEach
    void stopServer() {
        if (xmla != null) {
            xmla.stop(0);
        }
    }

    /** A server whose connector records who it was told is calling. */
    private URI serving(AuthenticationChain chain, boolean requirePrincipal) throws Exception {
        XmlaConnector connector = new XmlaConnector() {

            @Override
            public List<EObject> discover(Discover request, XmlaRequest context) {
                seen.add(context);
                return List.of();
            }

            @Override
            public EObject execute(Execute request, XmlaRequest context) {
                seen.add(context);
                return null;
            }
        };
        EmfXmlaAdapter adapter = new EmfXmlaAdapter(connector, new SimpleSessionHandler() {
        }, null, new AccessPolicy(requirePrincipal, Set.of()));
        xmla = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        xmla.createContext("/xmla", new EmfXmlaHttpHandler(adapter, "", () -> chain));
        xmla.start();
        return URI.create("http://127.0.0.1:" + xmla.getAddress().getPort() + "/xmla");
    }

    private static AuthenticationChain chain(boolean withStandIn) throws Exception {
        BearerAuthenticator bearer = new BearerAuthenticator();
        bearer.roles = (principal, claims, external) -> Set.copyOf(external);
        // The key set is served over plaintext loopback here.
        bearer.activate(config());
        AuthenticationChain chain = new AuthenticationChain();
        chain.add(bearer, Map.of("service.ranking", Integer.valueOf(AuthRanking.BEARER), "service.id", 1L));
        if (withStandIn) {
            chain.add(standIn(), Map.of("service.ranking", Integer.valueOf(AuthRanking.FIXED), "service.id", 2L));
        }
        return chain;
    }

    /** Answers every caller nobody else claimed as {@code nobody}, as the dummy security of a server does. */
    private static XmlaAuthenticator standIn() {
        return new XmlaAuthenticator() {

            @Override
            public String scheme() {
                return "Fixed";
            }

            @Override
            public String challenge() {
                return "";
            }

            @Override
            public Result authenticate(XmlaRequest request) {
                return new Result.Fallback(
                        new AuthenticatedIdentity(new NamedPrincipal("nobody"), Set.of(), Claims.none()));
            }
        };
    }

    private static String token(String issuer) throws Exception {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder().issuer(issuer).subject("alice").audience(AUDIENCE)
                .claim("groups", List.of("bi-analyst")).issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(300))).build();
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).type(JOSEObjectType.JWT).build(),
                claims);
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }

    private static Discover properties() {
        return DiscoverRequest.of(RequestTypeEnum.DISCOVER_PROPERTIES).build();
    }

    @Test
    void theTokenLogsInOnceAndTheSessionAloneSaysWhoCalls() throws Exception {
        URI endpoint = serving(chain(false), true);

        EmfXmlaClient loggedIn = EmfXmlaClient.bearer(endpoint, token(ISSUER)).login(properties());
        seen.clear();
        loggedIn.discover(properties());

        assertThat(loggedIn.sessionId()).as("the session the client goes on in").isPresent();
        assertThat(seen).as("what the server was told about the request in the session").singleElement()
                .satisfies(request -> {
                    assertThat(request.header("Authorization")).as("the credentials it carried").isNull();
                    assertThat(request.userName()).as("who the server knows is calling").isEqualTo("alice");
                    assertThat(request.roles()).as("the roles of the caller").containsExactly("bi-analyst");
                });
    }

    @Test
    void aTokenTheServerRefusesOpensNoSession() throws Exception {
        URI endpoint = serving(chain(false), true);

        assertThatThrownBy(() -> EmfXmlaClient.bearer(endpoint, token("https://elsewhere.example.org"))
                .login(properties())).as("a login with a token from another issuer").isNotNull();
        assertThat(seen).as("the requests that reached the connector").isEmpty();
    }

    @Test
    void withTheStandInAClientWithoutATokenIsServedAsTheStandIn() throws Exception {
        URI endpoint = serving(chain(true), false);

        EmfXmlaClient loggedIn = EmfXmlaClient.anonymous(endpoint).login(properties());
        seen.clear();
        loggedIn.discover(properties());

        assertThat(seen).as("what the server was told about the request in the session").singleElement()
                .satisfies(request -> assertThat(request.userName()).as("who the server knows is calling")
                        .isEqualTo("nobody"));
    }

    @Test
    void withTheStandInATokenStillSaysWhoCalls() throws Exception {
        URI endpoint = serving(chain(true), false);

        EmfXmlaClient loggedIn = EmfXmlaClient.bearer(endpoint, token(ISSUER)).login(properties());
        seen.clear();
        loggedIn.discover(properties());

        assertThat(seen).as("what the server was told about the request in the session").singleElement()
                .satisfies(request -> assertThat(request.userName()).as("who the server knows is calling")
                        .isEqualTo("alice"));
    }

    private static BearerAuthenticator.Config config() {
        return new BearerAuthenticator.Config() {

            @Override
            public Class<? extends Annotation> annotationType() {
                return BearerAuthenticator.Config.class;
            }

            @Override
            public String issuer() {
                return ISSUER;
            }

            @Override
            public String jwksUri() {
                return jwksUri;
            }

            @Override
            public String[] audiences() {
                return new String[] { AUDIENCE };
            }

            @Override
            public String[] algorithms() {
                return new String[] { "RS256" };
            }

            @Override
            public String[] tokenTypes() {
                return new String[] { "at+jwt", "JWT" };
            }

            @Override
            public String principalClaim() {
                return "sub";
            }

            @Override
            public String[] groupsClaims() {
                return new String[] { "groups" };
            }

            @Override
            public int clockSkewSeconds() {
                return 60;
            }

            @Override
            public int jwksTimeoutMillis() {
                return 2000;
            }

            @Override
            public boolean allowInsecureJwks() {
                return true;
            }
        };
    }
}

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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import org.eclipse.daanse.xmla.api.XmlaRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The registered mechanisms in a defined order, and the one correct way to walk
 * them.
 * <p>
 * Declarative Services gives no ordering guarantee for a collection reference:
 * services arrive in whatever order they happen to bind, and that differs
 * between restarts. Since the walk stops at the first mechanism that claims a
 * request, an undefined order means an undefined answer to "who authenticated
 * this caller". This class binds mechanisms together with their service
 * properties and sorts them by {@code service.ranking} - see
 * {@link AuthRanking} - so the order is a decision rather than an accident.
 * <p>
 * A transport should not walk the mechanisms itself. Both shipped ones did, in
 * near-identical code, and the rules below are easy to get subtly wrong.
 */
public final class AuthenticationChain {

    private static final Logger LOGGER = LoggerFactory.getLogger(AuthenticationChain.class);

    private static final String RANKING = "service.ranking";
    private static final String SERVICE_ID = "service.id";

    /** How many schemes are reported; a client inventing more cannot fill the log. */
    static final int SCHEMES_REPORTED = 16;

    /** The longest word read as a scheme; the registered ones are far shorter. */
    private static final int SCHEME_LENGTH = 32;

    private final List<Entry> entries = new CopyOnWriteArrayList<>();

    /** The schemes reported as unclaimed, in lower case; the empty string for no readable one. */
    private final Set<String> unclaimed = ConcurrentHashMap.newKeySet();

    private record Entry(XmlaAuthenticator mechanism, int ranking, long serviceId) {
    }

    /**
     * @param properties the OSGi service properties the mechanism was registered
     *                   with
     */
    public void add(XmlaAuthenticator mechanism, Map<String, ?> properties) {
        entries.add(
                new Entry(mechanism, intOf(properties, RANKING, 0), longOf(properties, SERVICE_ID, Long.MAX_VALUE)));
        entries.sort(Comparator.comparingInt(Entry::ranking).reversed().thenComparingLong(Entry::serviceId));
    }

    public void remove(XmlaAuthenticator mechanism) {
        entries.removeIf(entry -> entry.mechanism() == mechanism);
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /** The mechanisms in the order they are asked. */
    public List<XmlaAuthenticator> ranked() {
        return entries.stream().map(Entry::mechanism).toList();
    }

    /**
     * Every challenge worth offering a client that has not authenticated, in chain
     * order.
     * <p>
     * A mechanism that cannot be asked for - a trusted proxy header is presented by
     * the proxy or not at all - contributes nothing.
     */
    public List<String> challenges() {
        List<String> offered = new ArrayList<>();
        for (Entry entry : entries) {
            String challenge = entry.mechanism().challenge();
            if (challenge != null && !challenge.isBlank()) {
                offered.add(challenge);
            }
        }
        return List.copyOf(offered);
    }

    /**
     * Asks each mechanism in turn and reports what the transport should do.
     * <p>
     * A {@link XmlaAuthenticator.Result.Fallback} is held aside until every
     * mechanism has answered {@code NotMine}, which is what makes a stand-in
     * identity incapable of displacing a mechanism that would have authenticated
     * the caller for real.
     */
    public Outcome run(XmlaRequest request) {
        AuthenticatedIdentity fallback = null;
        for (Entry entry : entries) {
            XmlaAuthenticator.Result result = entry.mechanism().authenticate(request);
            if (result instanceof XmlaAuthenticator.Result.Authenticated authenticated) {
                XmlaRequest identified = request.withIdentity(authenticated.identity(), IdentitySource.MECHANISM);
                String answer = authenticated.responseHeaderValue();
                return new Outcome.Proceed(identified,
                        answer == null || answer.isBlank() ? List.of() : List.of(answer));
            }
            if (result instanceof XmlaAuthenticator.Result.Challenge challenge) {
                return new Outcome.Reject(List.of(challenge.headerValue()), "the handshake continues");
            }
            if (result instanceof XmlaAuthenticator.Result.Refused refused) {
                return new Outcome.Reject(challenges(), refused.reason());
            }
            if (result instanceof XmlaAuthenticator.Result.Fallback stand && fallback == null) {
                fallback = stand.identity();
            }
        }
        unclaimed(request).ifPresent(LOGGER::warn);
        if (fallback != null) {
            return new Outcome.Proceed(request.withIdentity(fallback, IdentitySource.FALLBACK), List.of());
        }
        return new Outcome.Proceed(request, List.of());
    }

    /**
     * What to log about credentials no registered mechanism reads, the first time
     * a request brings their scheme to this chain.
     * <p>
     * Such a request is served as if it carried none, so a client that sends a
     * login to an endpoint with no mechanism for it is served anonymously and
     * cannot tell. Once per scheme and chain - the chain lives as long as the
     * endpoint's activation - and never with the credentials: only the scheme is
     * named, and only where it stands in front of them as a scheme does. A
     * mechanism registered for the scheme that passed on the request had its say,
     * and is not reported.
     */
    Optional<String> unclaimed(XmlaRequest request) {
        String authorization = request.header("Authorization");
        if (authorization == null || authorization.isBlank()) {
            return Optional.empty();
        }
        String scheme = schemeOf(authorization.strip());
        if (scheme != null && entries.stream().anyMatch(entry -> scheme.equalsIgnoreCase(entry.mechanism().scheme()))) {
            return Optional.empty();
        }
        if (unclaimed.size() >= SCHEMES_REPORTED
                || !unclaimed.add(scheme == null ? "" : scheme.toLowerCase(Locale.ROOT))) {
            return Optional.empty();
        }
        if (scheme == null) {
            return Optional.of("A request carries an Authorization header with no readable scheme; it is served as "
                    + "if it carried none. Reported once.");
        }
        return Optional.of("A request carries an Authorization header with the scheme " + scheme
                + ", but no authenticator is registered for " + scheme
                + "; such requests are served as if they carried none. Reported once per scheme.");
    }

    /**
     * The scheme in front of the credentials, or {@code null} where none stands
     * there: a single word may be the credentials themselves.
     */
    private static String schemeOf(String authorization) {
        int end = 0;
        while (end < authorization.length() && !Character.isWhitespace(authorization.charAt(end))) {
            end++;
        }
        if (end == authorization.length() || end > SCHEME_LENGTH) {
            return null;
        }
        String scheme = authorization.substring(0, end);
        // RFC 9110 token characters, so nothing else reaches the log.
        for (int i = 0; i < scheme.length(); i++) {
            char c = scheme.charAt(i);
            if (!(c < 128 && (Character.isLetterOrDigit(c) || "!#$%&'*+-.^_`|~".indexOf(c) >= 0))) {
                return null;
            }
        }
        return scheme;
    }

    /** What the transport does with the answer. */
    public sealed interface Outcome {

        /**
         * Serve the request as this caller.
         *
         * @param responseHeaders {@code WWW-Authenticate} values to write on the
         *                        successful response - what SPNEGO's mutual
         *                        authentication needs in order to complete
         */
        record Proceed(XmlaRequest request, List<String> responseHeaders) implements Outcome {
        }

        /** Answer 401 with these challenges rather than serving the request. */
        record Reject(List<String> challenges, String reason) implements Outcome {
        }
    }

    private static int intOf(Map<String, ?> properties, String name, int fallback) {
        Object value = properties == null ? null : properties.get(name);
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return value == null ? fallback : Integer.parseInt(value.toString().trim());
        } catch (NumberFormatException notANumber) {
            return fallback;
        }
    }

    private static long longOf(Map<String, ?> properties, String name, long fallback) {
        Object value = properties == null ? null : properties.get(name);
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return value == null ? fallback : Long.parseLong(value.toString().trim());
        } catch (NumberFormatException notANumber) {
            return fallback;
        }
    }
}

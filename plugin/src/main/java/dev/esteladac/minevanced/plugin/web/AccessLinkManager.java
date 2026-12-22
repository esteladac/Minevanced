package dev.esteladac.minevanced.plugin.web;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.function.LongSupplier;

/**
 * In-memory single-use link and browser-bound session store.
 *
 * <p>Links are one-time tokens that become a session cookie on first use. The
 * raw tokens are never stored, only their SHA-256 hashes. Sessions are bound to
 * the User-Agent that consumed the link and expire after an idle timeout.</p>
 */
public final class AccessLinkManager {
    private static final int TOKEN_BYTES = 32;
    private static final int MAX_PENDING_LINKS = 128;
    private static final int MAX_SESSIONS = 64;

    private final LongSupplier clock;
    private final SecureRandom random;
    private final Map<String, PendingLink> pendingLinks = new HashMap<>();
    private final Map<String, SessionState> sessions = new HashMap<>();

    public AccessLinkManager() {
        this(System::currentTimeMillis, new SecureRandom());
    }

    AccessLinkManager(LongSupplier clock, SecureRandom random) {
        this.clock = clock;
        this.random = random;
    }

    public synchronized String createLink(DashboardIdentity identity, long ttlMillis) {
        long now = clock.getAsLong();
        purgeLocked(now);
        if (pendingLinks.size() >= MAX_PENDING_LINKS) {
            throw new IllegalStateException("Too many pending dashboard links.");
        }
        String token = randomToken();
        pendingLinks.put(hash(token), new PendingLink(identity, now + Math.max(1L, ttlMillis)));
        return token;
    }

    public synchronized Optional<Session> consumeLink(String rawToken, String userAgent, long sessionTtlMillis) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        long now = clock.getAsLong();
        purgeLocked(now);
        String tokenHash = hash(rawToken);
        PendingLink link = pendingLinks.remove(tokenHash);
        if (link == null || now >= link.expiresAt()) {
            return Optional.empty();
        }
        if (sessions.size() >= MAX_SESSIONS) {
            return Optional.empty();
        }

        String sessionToken = randomToken();
        SessionState state = new SessionState(
                link.identity(),
                randomToken(),
                hash(normalizeUserAgent(userAgent)),
                now,
                now,
                Math.max(1L, sessionTtlMillis));
        sessions.put(hash(sessionToken), state);
        return Optional.of(new Session(sessionToken, state.identity(), state.csrfToken(), now, now));
    }

    public synchronized Optional<Session> authenticate(String rawSessionToken, String userAgent) {
        if (rawSessionToken == null || rawSessionToken.isBlank()) {
            return Optional.empty();
        }
        long now = clock.getAsLong();
        purgeLocked(now);
        SessionState state = sessions.get(hash(rawSessionToken));
        if (state == null) {
            return Optional.empty();
        }
        if (!state.userAgentHash().equals(hash(normalizeUserAgent(userAgent)))) {
            return Optional.empty();
        }
        state.lastSeen = now;
        return Optional.of(new Session(rawSessionToken, state.identity(), state.csrfToken(),
                state.createdAt(), state.lastSeen));
    }

    public synchronized boolean revokeSession(String rawSessionToken) {
        if (rawSessionToken == null || rawSessionToken.isBlank()) {
            return false;
        }
        return sessions.remove(hash(rawSessionToken)) != null;
    }

    public synchronized void revokeAll() {
        sessions.clear();
        pendingLinks.clear();
    }

    public synchronized void clearPendingLinks() {
        pendingLinks.clear();
    }

    public synchronized int activeSessions() {
        purgeLocked(clock.getAsLong());
        return sessions.size();
    }

    public synchronized int pendingLinks() {
        purgeLocked(clock.getAsLong());
        return pendingLinks.size();
    }

    private void purgeLocked(long now) {
        Iterator<Map.Entry<String, PendingLink>> linkIterator = pendingLinks.entrySet().iterator();
        while (linkIterator.hasNext()) {
            if (now >= linkIterator.next().getValue().expiresAt()) {
                linkIterator.remove();
            }
        }
        Iterator<Map.Entry<String, SessionState>> sessionIterator = sessions.entrySet().iterator();
        while (sessionIterator.hasNext()) {
            SessionState state = sessionIterator.next().getValue();
            if (now - state.lastSeen >= state.sessionTtlMillis()) {
                sessionIterator.remove();
            }
        }
    }

    private String randomToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String normalizeUserAgent(String userAgent) {
        return userAgent == null ? "" : userAgent;
    }

    private static String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    public record Session(
            String token,
            DashboardIdentity identity,
            String csrfToken,
            long createdAt,
            long lastSeen) {
    }

    private record PendingLink(DashboardIdentity identity, long expiresAt) {
    }

    private static final class SessionState {
        private final DashboardIdentity identity;
        private final String csrfToken;
        private final String userAgentHash;
        private final long createdAt;
        private final long sessionTtlMillis;
        private long lastSeen;

        private SessionState(DashboardIdentity identity, String csrfToken, String userAgentHash,
                             long createdAt, long lastSeen, long sessionTtlMillis) {
            this.identity = identity;
            this.csrfToken = csrfToken;
            this.userAgentHash = userAgentHash;
            this.createdAt = createdAt;
            this.lastSeen = lastSeen;
            this.sessionTtlMillis = sessionTtlMillis;
        }

        private DashboardIdentity identity() {
            return identity;
        }

        private String csrfToken() {
            return csrfToken;
        }

        private String userAgentHash() {
            return userAgentHash;
        }

        private long createdAt() {
            return createdAt;
        }

        private long sessionTtlMillis() {
            return sessionTtlMillis;
        }
    }
}

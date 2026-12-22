package dev.esteladac.minevanced.plugin.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.SecureRandom;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class AccessLinkManagerTest {
    private static final DashboardIdentity IDENTITY = new DashboardIdentity(
            "player-id", "Moderator", false, Set.of(DashboardPermissions.DASHBOARD));

    @Test
    void linkIsSingleUseAndCreatesBrowserBoundSession() {
        AtomicLong now = new AtomicLong(1_000);
        AccessLinkManager manager = new AccessLinkManager(now::get, new SecureRandom());

        String link = manager.createLink(IDENTITY, 5_000);
        assertEquals(1, manager.pendingLinks());

        AccessLinkManager.Session session = manager.consumeLink(link, "Browser-A", 10_000).orElseThrow();
        assertFalse(session.csrfToken().isBlank());
        assertEquals("Moderator", session.identity().displayName());
        assertFalse(session.identity().has(DashboardPermissions.SETTINGS_UPDATER));

        // The URL is single use: a second browser gets nothing.
        assertTrue(manager.consumeLink(link, "Browser-B", 10_000).isEmpty());
        assertEquals(0, manager.pendingLinks());

        // The cookie only works with the same browser User-Agent.
        assertTrue(manager.authenticate(session.token(), "Browser-B").isEmpty());
        assertTrue(manager.authenticate(session.token(), "Browser-A").isPresent());
        assertEquals(1, manager.activeSessions());
    }

    @Test
    void linkExpiresAfterTtl() {
        AtomicLong now = new AtomicLong(500);
        AccessLinkManager manager = new AccessLinkManager(now::get, new SecureRandom());

        String link = manager.createLink(IDENTITY, 100);
        now.addAndGet(100);
        assertTrue(manager.consumeLink(link, "Browser-A", 10_000).isEmpty());
        assertEquals(0, manager.pendingLinks());
    }

    @Test
    void sessionUsesSlidingIdleTimeout() {
        AtomicLong now = new AtomicLong(0);
        AccessLinkManager manager = new AccessLinkManager(now::get, new SecureRandom());
        String link = manager.createLink(IDENTITY, 1_000);
        AccessLinkManager.Session session = manager.consumeLink(link, "Browser-A", 100).orElseThrow();

        now.set(50);
        assertTrue(manager.authenticate(session.token(), "Browser-A").isPresent());
        now.set(149);
        assertTrue(manager.authenticate(session.token(), "Browser-A").isPresent());
        now.set(249);
        assertTrue(manager.authenticate(session.token(), "Browser-A").isEmpty());
        assertEquals(0, manager.activeSessions());
    }

    @Test
    void sessionsCanBeRevokedAndTokensAreUnique() {
        AccessLinkManager manager = new AccessLinkManager(System::currentTimeMillis, new SecureRandom());
        String linkOne = manager.createLink(IDENTITY, 5_000);
        String linkTwo = manager.createLink(IDENTITY, 5_000);
        assertNotEquals(linkOne, linkTwo);

        AccessLinkManager.Session session = manager.consumeLink(linkOne, "Browser-A", 10_000).orElseThrow();
        assertTrue(manager.revokeSession(session.token()));
        assertTrue(manager.authenticate(session.token(), "Browser-A").isEmpty());
        assertFalse(manager.revokeSession(session.token()));

        String second = manager.consumeLink(linkTwo, "Browser-A", 10_000).orElseThrow().token();
        assertTrue(manager.authenticate(second, "Browser-A").isPresent());
        manager.revokeAll();
        assertTrue(manager.authenticate(second, "Browser-A").isEmpty());
        assertEquals(0, manager.pendingLinks());
    }
}

package dev.esteladac.minevanced.plugin.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CloudflaredTunnelTest {
    @Test
    void extractsQuickTunnelUrlFromCloudflaredOutput() {
        assertEquals("https://soft-words-1234.trycloudflare.com",
                CloudflaredTunnel.parseUrl("INF |  https://soft-words-1234.trycloudflare.com  |").orElseThrow());
        assertTrue(CloudflaredTunnel.parseUrl("INF Starting tunnel").isEmpty());
        assertTrue(CloudflaredTunnel.parseUrl("https://example.com/not-a-tunnel").isEmpty());
    }
}

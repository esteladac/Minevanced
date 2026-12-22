package dev.esteladac.minevanced.plugin.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VersionTest {
    @Test
    void parsesAndNormalizesVersions() {
        assertEquals("1.2.3", Version.parse("v1.2.3").toString());
        assertEquals("0.1.0", Version.parse(" 0.1.0 ").toString());
        assertEquals("1.2.3-beta.2", Version.parse("1.2.3-beta.2+build.7").toString());
        assertTrue(Version.parse("1.2.3-beta.1").isPrerelease());
        assertFalse(Version.parse("1.2.3").isPrerelease());
    }

    @Test
    void comparesSemanticVersions() {
        assertTrue(Version.parse("1.2.4").compareTo(Version.parse("1.2.3")) > 0);
        assertTrue(Version.parse("1.3.0").compareTo(Version.parse("1.2.99")) > 0);
        assertTrue(Version.parse("2.0.0").compareTo(Version.parse("1.99.99")) > 0);
        assertEquals(0, Version.parse("1.2.3").compareTo(Version.parse("v1.2.3+build.5")));
    }

    @Test
    void followsPrereleaseOrdering() {
        assertTrue(Version.parse("1.0.0-alpha").compareTo(Version.parse("1.0.0-alpha.1")) < 0);
        assertTrue(Version.parse("1.0.0-alpha.1").compareTo(Version.parse("1.0.0-alpha.beta")) < 0);
        assertTrue(Version.parse("1.0.0-beta.2").compareTo(Version.parse("1.0.0-beta.11")) < 0);
        assertTrue(Version.parse("1.0.0-rc.1").compareTo(Version.parse("1.0.0")) < 0);
    }

    @Test
    void rejectsInvalidVersions() {
        assertThrows(IllegalArgumentException.class, () -> Version.parse(null));
        assertThrows(IllegalArgumentException.class, () -> Version.parse(""));
        assertThrows(IllegalArgumentException.class, () -> Version.parse("1.2"));
        assertThrows(IllegalArgumentException.class, () -> Version.parse("latest"));
    }
}

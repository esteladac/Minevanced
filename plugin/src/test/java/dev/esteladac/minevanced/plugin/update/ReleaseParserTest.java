package dev.esteladac.minevanced.plugin.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ReleaseParserTest {
    private static final String SINGLE = """
            {
              "tag_name": "v1.2.0",
              "prerelease": false,
              "draft": false,
              "assets": [
                {"name": "Minevanced-1.2.0.jar", "browser_download_url": "https://example.invalid/jar", "size": 1234, "digest": "sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"},
                {"name": "Minevanced-1.2.0.jar.sha256", "browser_download_url": "https://example.invalid/sha"}
              ]
            }
            """;

    @Test
    void parsesLatestReleaseWithChecksumAsset() throws Exception {
        ReleaseInfo info = GitHubReleaseSource.parseRelease(SINGLE, false);
        assertEquals("1.2.0", info.version().toString());
        assertEquals("Minevanced-1.2.0.jar", info.jarName());
        assertEquals("https://example.invalid/jar", info.assetUrl());
        assertEquals("https://example.invalid/sha", info.checksumUrl());
        assertNotNull(info.digest());
        assertEquals(1234, info.size());
    }

    @Test
    void acceptsDigestWithoutChecksumAsset() throws Exception {
        String json = """
                {
                  "tag_name": "v1.2.0",
                  "assets": [
                    {"name": "Minevanced-1.2.0.jar", "browser_download_url": "https://example.invalid/jar", "digest": "sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"}
                  ]
                }
                """;
        ReleaseInfo info = GitHubReleaseSource.parseRelease(json, false);
        assertNull(info.checksumUrl());
        assertNotNull(info.digest());
    }

    @Test
    void refusesReleaseWithoutAnyChecksum() {
        String json = """
                {
                  "tag_name": "v1.2.0",
                  "assets": [
                    {"name": "Minevanced-1.2.0.jar", "browser_download_url": "https://example.invalid/jar"}
                  ]
                }
                """;
        UpdateException exception = assertThrows(UpdateException.class,
                () -> GitHubReleaseSource.parseRelease(json, false));
        assertTrue(exception.getMessage().contains("SHA-256"));
    }

    @Test
    void skipsPrereleasesInArrayUnlessAllowed() throws Exception {
        String array = """
                [
                  {
                    "tag_name": "v1.3.0-beta.1",
                    "prerelease": true,
                    "draft": false,
                    "assets": [
                      {"name": "Minevanced-1.3.0-beta.1.jar", "browser_download_url": "https://example.invalid/beta", "digest": "sha256:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"}
                    ]
                  },
                  {
                    "tag_name": "v1.2.0",
                    "prerelease": false,
                    "draft": false,
                    "assets": [
                      {"name": "Minevanced-1.2.0.jar", "browser_download_url": "https://example.invalid/stable", "digest": "sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"}
                    ]
                  }
                ]
                """;
        assertEquals("1.2.0", GitHubReleaseSource.parseRelease(array, false).version().toString());
        assertEquals("1.3.0-beta.1", GitHubReleaseSource.parseRelease(array, true).version().toString());
    }

    @Test
    void rejectsJarWithoutMatchingVersionAsset() {
        String json = """
                {
                  "tag_name": "v1.2.0",
                  "assets": [
                    {"name": "Minevanced-1.2.0-sources.jar", "browser_download_url": "https://example.invalid/src", "digest": "sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"}
                  ]
                }
                """;
        assertThrows(UpdateException.class, () -> GitHubReleaseSource.parseRelease(json, false));
    }
}

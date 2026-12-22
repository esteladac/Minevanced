package dev.esteladac.minevanced.plugin.update;

import java.nio.file.Path;

public record UpdateState(
        String latestVersion,
        String downloadedVersion,
        Path downloadedJar,
        boolean restartRequired,
        String lastError) {

    public static UpdateState empty() {
        return new UpdateState(null, null, null, false, null);
    }

    public UpdateState withLatest(String version) {
        if (version != null && version.equals(downloadedVersion)) {
            return new UpdateState(version, downloadedVersion, downloadedJar, restartRequired, null);
        }
        return new UpdateState(version, null, null, false, null);
    }

    public UpdateState withDownloaded(String version, Path jar) {
        return new UpdateState(latestVersion, version, jar, restartRequired, null);
    }

    public UpdateState withRestartRequired(boolean required) {
        return new UpdateState(latestVersion, downloadedVersion, downloadedJar, required, lastError);
    }

    public UpdateState withError(String error) {
        return new UpdateState(latestVersion, downloadedVersion, downloadedJar, restartRequired, error);
    }
}

package dev.esteladac.minevanced.plugin.update;

public record UpdateResult(
        Status status,
        String currentVersion,
        String latestVersion,
        String detail) {

    public enum Status {
        UP_TO_DATE,
        UPDATE_AVAILABLE,
        DOWNLOADED,
        APPLIED,
        RESTART_REQUIRED,
        DISABLED,
        BUSY,
        ERROR
    }

    public static UpdateResult upToDate(String currentVersion) {
        return new UpdateResult(Status.UP_TO_DATE, currentVersion, currentVersion, null);
    }

    public static UpdateResult available(String currentVersion, String latestVersion) {
        return new UpdateResult(Status.UPDATE_AVAILABLE, currentVersion, latestVersion, null);
    }

    public static UpdateResult downloaded(String currentVersion, String latestVersion) {
        return new UpdateResult(Status.DOWNLOADED, currentVersion, latestVersion, null);
    }

    public static UpdateResult applied(String currentVersion, String latestVersion, String detail) {
        return new UpdateResult(Status.APPLIED, currentVersion, latestVersion, detail);
    }

    public static UpdateResult restartRequired(String currentVersion, String latestVersion, String detail) {
        return new UpdateResult(Status.RESTART_REQUIRED, currentVersion, latestVersion, detail);
    }

    public static UpdateResult disabled() {
        return new UpdateResult(Status.DISABLED, null, null, null);
    }

    public static UpdateResult busy() {
        return new UpdateResult(Status.BUSY, null, null, null);
    }

    public static UpdateResult error(String detail) {
        return new UpdateResult(Status.ERROR, null, null, detail);
    }
}

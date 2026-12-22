package dev.esteladac.minevanced.plugin.web;

public final class WebException extends Exception {
    private final int status;

    public WebException(String message) {
        this(500, message, null);
    }

    public WebException(int status, String message) {
        this(status, message, null);
    }

    public WebException(String message, Throwable cause) {
        this(500, message, cause);
    }

    public WebException(int status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public int status() {
        return status;
    }
}

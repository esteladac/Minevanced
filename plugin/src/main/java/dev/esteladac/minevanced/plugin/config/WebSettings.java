package dev.esteladac.minevanced.plugin.config;

public record WebSettings(
        boolean enabled,
        String bindAddress,
        int port,
        int linkTtlMinutes,
        int sessionTtlMinutes,
        boolean autoDownloadCloudflared,
        String cloudflaredPath) {

    public static final String DEFAULT_BIND_ADDRESS = "127.0.0.1";
    public static final int DEFAULT_PORT = 8765;
    public static final int DEFAULT_LINK_TTL_MINUTES = 5;
    public static final int DEFAULT_SESSION_TTL_MINUTES = 30;
    public static final String DEFAULT_CLOUDFLARED_PATH = "cloudflared";

    public static WebSettings defaults() {
        return new WebSettings(
                true,
                DEFAULT_BIND_ADDRESS,
                DEFAULT_PORT,
                DEFAULT_LINK_TTL_MINUTES,
                DEFAULT_SESSION_TTL_MINUTES,
                true,
                DEFAULT_CLOUDFLARED_PATH);
    }
}

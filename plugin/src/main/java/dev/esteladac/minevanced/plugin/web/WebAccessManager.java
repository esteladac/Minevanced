package dev.esteladac.minevanced.plugin.web;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.esteladac.minevanced.plugin.MinevancedPlugin;
import dev.esteladac.minevanced.plugin.config.Settings;
import dev.esteladac.minevanced.plugin.config.WebSettings;
import dev.esteladac.minevanced.plugin.update.UpdateResult;
import dev.esteladac.minevanced.plugin.update.UpdateState;
import dev.esteladac.minevanced.plugin.update.Version;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.command.CommandSender;

/**
 * Embedded dashboard HTTP server, one-time link issuer and Cloudflare tunnel
 * controller. The HTTP server only binds to the configured loopback address by
 * default; public access goes through the tunnel.
 */
public final class WebAccessManager {
    private static final String SESSION_COOKIE = "minevanced_session";
    private static final int MAX_BODY_BYTES = 32 * 1024;
    private static final long ACTION_TIMEOUT_SECONDS = 120;
    private static final Gson GSON = new Gson();

    private final MinevancedPlugin plugin;
    private final Logger logger;
    private final AccessLinkManager links = new AccessLinkManager();
    private final CloudflaredTunnel tunnel;
    private final CloudflaredInstaller cloudflaredInstaller;
    private final ExecutorService ioExecutor = Executors.newVirtualThreadPerTaskExecutor();
    private final ExecutorService httpExecutor = Executors.newVirtualThreadPerTaskExecutor();
    private final Object settingsLock = new Object();
    private final StaticAssets assets;

    private volatile HttpServer server;
    private volatile int boundPort;
    private volatile String startupError;
    private volatile boolean shuttingDown;

    public WebAccessManager(MinevancedPlugin plugin) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
        this.tunnel = new CloudflaredTunnel(logger);
        this.cloudflaredInstaller = new CloudflaredInstaller(plugin.getDataFolder().toPath(), logger);
        this.assets = loadAssets();
    }

    public void start() {
        WebSettings web = plugin.settings().web();
        if (!web.enabled()) {
            logger.info("Dashboard web server is disabled in config.yml.");
            return;
        }
        try {
            ensureServer();
        } catch (WebException exception) {
            startupError = exception.getMessage();
            logger.log(Level.WARNING, "Dashboard web server could not start: " + exception.getMessage(), exception);
        }
    }

    public void shutdown() {
        shuttingDown = true;
        HttpServer current = server;
        server = null;
        if (current != null) {
            current.stop(0);
        }
        tunnel.stop();
        links.revokeAll();
        ioExecutor.shutdownNow();
        httpExecutor.shutdownNow();
    }

    public CompletableFuture<String> createAccessLink(CommandSender sender) {
        DashboardIdentity identity = DashboardIdentity.capture(sender);
        long linkTtlMillis = plugin.settings().web().linkTtlMinutes() * 60_000L;
        return CompletableFuture.supplyAsync(() -> {
            try {
                if (shuttingDown) {
                    throw new WebException(503, "Plugin is disabling.");
                }
                ensureServer();
                WebSettings web = plugin.settings().web();
                String tunnelUrl = tunnel.publicUrl();
                if (tunnelUrl == null) {
                    Path executable = cloudflaredInstaller.resolveExecutable(
                            web.cloudflaredPath(), web.autoDownloadCloudflared());
                    tunnelUrl = tunnel.ensureStarted(executable.toString(), boundPort);
                }
                String token = links.createLink(identity, linkTtlMillis);
                logger.info("Issued a dashboard link for " + identity.displayName()
                        + " (valid for " + web.linkTtlMinutes() + " min, single use).");
                return tunnelUrl + "/auth?token=" + token;
            } catch (WebException exception) {
                throw new CompletionException(exception);
            } catch (RuntimeException exception) {
                throw new CompletionException(new WebException(500,
                        exception.getMessage() == null ? "Dashboard error." : exception.getMessage(), exception));
            }
        }, ioExecutor);
    }

    public void stopTunnel() {
        tunnel.stop();
        links.revokeAll();
        logger.info("Dashboard tunnel stopped and sessions revoked.");
    }

    public void revokeAll() {
        links.revokeAll();
        logger.info("All dashboard sessions and pending links revoked.");
    }

    public boolean tunnelRunning() {
        return tunnel.isRunning();
    }

    public String tunnelUrl() {
        return tunnel.publicUrl();
    }

    public int activeSessions() {
        return links.activeSessions();
    }

    public int pendingLinks() {
        return links.pendingLinks();
    }

    public String localAddress() {
        HttpServer current = server;
        if (current == null) {
            return null;
        }
        return "http://" + plugin.settings().web().bindAddress() + ":" + boundPort;
    }

    public String startupError() {
        return startupError;
    }

    private synchronized void ensureServer() throws WebException {
        if (shuttingDown) {
            throw new WebException(503, "Plugin is disabling.");
        }
        if (server != null) {
            return;
        }
        WebSettings web = plugin.settings().web();
        if (!web.enabled()) {
            throw new WebException(503, "Dashboard web server is disabled in config.yml.");
        }

        HttpServer created = null;
        try {
            created = HttpServer.create(new InetSocketAddress(web.bindAddress(), web.port()), 0);
            created.createContext("/", this::handleRequest);
            created.setExecutor(httpExecutor);
            created.start();
            this.server = created;
            this.boundPort = created.getAddress().getPort();
            this.startupError = null;
            logger.info("Dashboard web server listening on http://" + web.bindAddress() + ":" + boundPort + ".");
        } catch (IOException | RuntimeException exception) {
            if (created != null) {
                created.stop(0);
            }
            startupError = exception.getMessage();
            throw new WebException(503, "Could not start dashboard web server on " + web.bindAddress()
                    + ":" + web.port() + ": " + exception.getMessage(), exception);
        }
    }

    private void handleRequest(HttpExchange exchange) {
        try {
            addSecurityHeaders(exchange);
            String method = exchange.getRequestMethod().toUpperCase(Locale.ROOT);
            String path = exchange.getRequestURI().getPath();
            if (path == null || path.isEmpty()) {
                path = "/";
            }

            switch (path) {
                case "/", "/dashboard" -> {
                    requireMethod(exchange, method, "GET");
                    sendBytes(exchange, 200, "text/html; charset=utf-8", assets.dashboardHtml().getBytes(StandardCharsets.UTF_8));
                }
                case "/assets/styles.css" -> {
                    requireMethod(exchange, method, "GET");
                    sendBytes(exchange, 200, "text/css; charset=utf-8", assets.styles().getBytes(StandardCharsets.UTF_8));
                }
                case "/assets/app.js" -> {
                    requireMethod(exchange, method, "GET");
                    sendBytes(exchange, 200, "application/javascript; charset=utf-8", assets.appJs().getBytes(StandardCharsets.UTF_8));
                }
                case "/favicon.ico" -> {
                    requireMethod(exchange, method, "GET");
                    exchange.sendResponseHeaders(204, -1);
                }
                case "/auth" -> {
                    requireMethod(exchange, method, "GET");
                    handleAuth(exchange);
                }
                case "/api/dashboard" -> {
                    requireMethod(exchange, method, "GET");
                    handleDashboard(exchange);
                }
                case "/api/settings" -> {
                    requireMethod(exchange, method, "POST");
                    handleSettings(exchange);
                }
                case "/api/actions/reload" -> {
                    requireMethod(exchange, method, "POST");
                    handleActionReload(exchange);
                }
                case "/api/actions/update-check" -> {
                    requireMethod(exchange, method, "POST");
                    handleActionUpdate(exchange, false);
                }
                case "/api/actions/update-apply" -> {
                    requireMethod(exchange, method, "POST");
                    handleActionUpdate(exchange, true);
                }
                case "/api/logout" -> {
                    requireMethod(exchange, method, "POST");
                    handleLogout(exchange);
                }
                default -> throw new ApiException(404, "not_found", "Not found.");
            }
        } catch (ApiException exception) {
            sendApiError(exchange, exception.status, exception.code, exception.getMessage());
        } catch (Throwable throwable) {
            logger.log(Level.WARNING, "Dashboard request failed", throwable);
            sendApiError(exchange, 500, "internal_error", "Internal server error.");
        } finally {
            exchange.close();
        }
    }

    private void handleAuth(HttpExchange exchange) throws IOException {
        String token = queryParameter(exchange, "token");
        if (token == null || token.isBlank()) {
            sendAuthError(exchange, 400, "This dashboard link is invalid.");
            return;
        }
        String userAgent = exchange.getRequestHeaders().getFirst("User-Agent");
        long sessionTtlMillis = plugin.settings().web().sessionTtlMinutes() * 60_000L;
        Optional<AccessLinkManager.Session> session = links.consumeLink(token, userAgent, sessionTtlMillis);
        if (session.isEmpty()) {
            sendAuthError(exchange, 410, "This dashboard link is invalid, expired or has already been used. "
                    + "Run /minevanced web in-game to get a new one.");
            return;
        }

        AccessLinkManager.Session created = session.get();
        long maxAgeSeconds = plugin.settings().web().sessionTtlMinutes() * 60L;
        exchange.getResponseHeaders().add("Set-Cookie",
                sessionCookie(created.token(), maxAgeSeconds, isSecureRequest(exchange)));
        exchange.getResponseHeaders().set("Location", "/dashboard");
        exchange.sendResponseHeaders(303, -1);
        logger.info("Dashboard session opened for " + created.identity().displayName() + ".");
    }

    private void handleDashboard(HttpExchange exchange) throws IOException {
        AccessLinkManager.Session session = authenticate(exchange);
        JsonObject view = DashboardView.build(plugin.settings(), session.identity(), session.csrfToken(), runtimeInfo());
        sendJson(exchange, 200, view);
    }

    private void handleSettings(HttpExchange exchange) throws IOException {
        AccessLinkManager.Session session = authenticate(exchange);
        requireCsrf(exchange, session);
        JsonObject body = readJsonBody(exchange);
        JsonElement valuesElement = body.get("values");
        if (valuesElement == null || !valuesElement.isJsonObject()) {
            throw new ApiException(400, "invalid_request", "Request must contain a 'values' object.");
        }
        JsonObject values = valuesElement.getAsJsonObject();

        synchronized (settingsLock) {
            if (shuttingDown) {
                throw new ApiException(503, "disabling", "Plugin is disabling.");
            }
            Settings updated;
            try {
                updated = DashboardSettingsBinder.apply(plugin.settings(), session.identity().permissions(), values);
            } catch (DashboardSettingsBinder.ValidationException exception) {
                throw new ApiException(exception.status(), exception.code(), exception.getMessage());
            }
            try {
                plugin.updateSettings(updated).get(15, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new ApiException(503, "interrupted", "Settings save was interrupted.");
            } catch (ExecutionException exception) {
                Throwable cause = exception.getCause();
                String detail = cause == null || cause.getMessage() == null
                        ? "unknown error" : cause.getMessage();
                throw new ApiException(500,
                        cause instanceof IOException ? "config_write_failed" : "reload_failed",
                        "Could not save settings: " + detail);
            } catch (TimeoutException exception) {
                throw new ApiException(504, "reload_timeout", "Timed out waiting for settings to reload.");
            }
        }

        JsonObject view = DashboardView.build(plugin.settings(), session.identity(), session.csrfToken(), runtimeInfo());
        sendJson(exchange, 200, view);
    }

    private void handleActionReload(HttpExchange exchange) throws IOException {
        AccessLinkManager.Session session = authenticate(exchange);
        requireCsrf(exchange, session);
        requirePermission(session, DashboardPermissions.ACTIONS_RELOAD);
        synchronized (settingsLock) {
            if (shuttingDown) {
                throw new ApiException(503, "disabling", "Plugin is disabling.");
            }
            reloadOnGlobal();
        }
        JsonObject response = new JsonObject();
        response.addProperty("ok", true);
        sendJson(exchange, 200, response);
    }

    private void handleActionUpdate(HttpExchange exchange, boolean apply) throws IOException {
        AccessLinkManager.Session session = authenticate(exchange);
        requireCsrf(exchange, session);
        requirePermission(session, DashboardPermissions.ACTIONS_UPDATE);

        boolean download = apply || plugin.settings().updater().autoDownload();
        CompletableFuture<UpdateResult> future;
        try {
            future = plugin.updateManager().checkAsync(download, apply, true);
        } catch (RuntimeException exception) {
            throw new ApiException(500, "update_failed", "Could not start update task: " + exception.getMessage());
        }

        UpdateResult result;
        try {
            result = future.get(ACTION_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ApiException(503, "interrupted", "Update request was interrupted.");
        } catch (ExecutionException exception) {
            Throwable cause = exception.getCause();
            throw new ApiException(500, "update_failed",
                    cause == null || cause.getMessage() == null ? "Update failed." : cause.getMessage());
        } catch (TimeoutException exception) {
            throw new ApiException(504, "update_timeout", "Timed out waiting for the update operation.");
        }

        JsonObject response = new JsonObject();
        response.addProperty("status", result.status().name());
        putNullable(response, "currentVersion", result.currentVersion());
        putNullable(response, "latestVersion", result.latestVersion());
        putNullable(response, "detail", result.detail());
        sendJson(exchange, 200, response);
    }

    private void handleLogout(HttpExchange exchange) throws IOException {
        AccessLinkManager.Session session = authenticate(exchange);
        requireCsrf(exchange, session);
        links.revokeSession(session.token());
        exchange.getResponseHeaders().add("Set-Cookie",
                sessionCookie("", 0, isSecureRequest(exchange)));
        JsonObject response = new JsonObject();
        response.addProperty("ok", true);
        sendJson(exchange, 200, response);
    }

    private void reloadOnGlobal() throws ApiException {
        try {
            plugin.callOnGlobal(() -> {
                plugin.reloadAll();
                return null;
            }).get(15, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ApiException(503, "interrupted", "Reload was interrupted.");
        } catch (ExecutionException exception) {
            Throwable cause = exception.getCause();
            throw new ApiException(500, "reload_failed",
                    "Could not reload Minevanced: " + (cause == null || cause.getMessage() == null
                            ? "unknown error" : cause.getMessage()));
        } catch (TimeoutException exception) {
            throw new ApiException(504, "reload_timeout", "Timed out waiting for Minevanced to reload.");
        }
    }

    private AccessLinkManager.Session authenticate(HttpExchange exchange) {
        String token = sessionCookie(exchange);
        if (token == null || token.isBlank()) {
            throw new ApiException(401, "unauthorized", "Dashboard session required.");
        }
        String userAgent = exchange.getRequestHeaders().getFirst("User-Agent");
        Optional<AccessLinkManager.Session> session = links.authenticate(token, userAgent);
        if (session.isEmpty()) {
            throw new ApiException(401, "unauthorized", "Dashboard session is invalid or expired.");
        }
        return session.get();
    }

    private void requireCsrf(HttpExchange exchange, AccessLinkManager.Session session) {
        String supplied = exchange.getRequestHeaders().getFirst("X-CSRF-Token");
        if (supplied == null || !constantTimeEquals(supplied, session.csrfToken())) {
            throw new ApiException(403, "csrf_failed", "Invalid CSRF token.");
        }
    }

    private void requirePermission(AccessLinkManager.Session session, String permission) {
        if (!session.identity().has(permission)) {
            throw new ApiException(403, "forbidden", "You do not have permission to perform this action.");
        }
    }

    private DashboardView.RuntimeInfo runtimeInfo() {
        UpdateState state = plugin.updateManager() == null ? UpdateState.empty() : plugin.updateManager().state();
        String currentCoreVersion = plugin.coreManager().currentVersion();
        boolean updateAvailable = false;
        if (state.latestVersion() != null) {
            try {
                updateAvailable = Version.parse(state.latestVersion())
                        .compareTo(Version.parse(currentCoreVersion)) > 0;
            } catch (IllegalArgumentException ignored) {
                updateAvailable = false;
            }
        }
        return new DashboardView.RuntimeInfo(
                plugin.getPluginMeta().getVersion(),
                currentCoreVersion,
                state.latestVersion(),
                updateAvailable,
                state.restartRequired(),
                state.lastError(),
                boundPort,
                tunnel.isRunning(),
                tunnel.publicUrl(),
                links.activeSessions(),
                links.pendingLinks(),
                plugin.pauseManager() != null && plugin.pauseManager().isPaused());
    }

    private JsonObject readJsonBody(HttpExchange exchange) {
        try {
            byte[] body = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1);
            if (body.length > MAX_BODY_BYTES) {
                throw new ApiException(413, "payload_too_large", "Request body is too large.");
            }
            JsonElement parsed = JsonParser.parseString(new String(body, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) {
                throw new ApiException(400, "invalid_json", "Request body must be a JSON object.");
            }
            return parsed.getAsJsonObject();
        } catch (ApiException exception) {
            throw exception;
        } catch (IOException exception) {
            throw new ApiException(400, "invalid_body", "Could not read request body.");
        } catch (RuntimeException exception) {
            throw new ApiException(400, "invalid_json", "Could not parse JSON body.");
        }
    }

    private void requireMethod(HttpExchange exchange, String actual, String expected) {
        if (!actual.equals(expected)) {
            exchange.getResponseHeaders().set("Allow", expected);
            throw new ApiException(405, "method_not_allowed", "Method not allowed.");
        }
    }

    private void addSecurityHeaders(HttpExchange exchange) {
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Security-Policy",
                "default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self' data:; "
                        + "connect-src 'self'; font-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'");
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("X-Frame-Options", "DENY");
        headers.set("Referrer-Policy", "no-referrer");
        headers.set("Cache-Control", "no-store, max-age=0");
        headers.set("Pragma", "no-cache");
        headers.set("Cross-Origin-Opener-Policy", "same-origin");
        headers.set("Cross-Origin-Resource-Policy", "same-origin");
        if (isSecureRequest(exchange)) {
            headers.set("Strict-Transport-Security", "max-age=31536000");
        }
    }

    private void sendAuthError(HttpExchange exchange, int status, String message) throws IOException {
        String html = "<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>Minevanced Dashboard</title></head><body>"
                + "<h1>Minevanced Dashboard</h1><p>" + message + "</p>"
                + "<p>Ce lien est invalide, expiré ou a déjà été utilisé. "
                + "Exécutez /minevanced web en jeu pour en obtenir un nouveau.</p></body></html>";
        sendBytes(exchange, status, "text/html; charset=utf-8", html.getBytes(StandardCharsets.UTF_8));
    }

    private void sendApiError(HttpExchange exchange, int status, String code, String message) {
        try {
            JsonObject error = new JsonObject();
            error.addProperty("error", code);
            error.addProperty("message", message == null ? "" : message);
            sendJson(exchange, status, error);
        } catch (IOException | RuntimeException ignored) {
            // Response may already be committed or client disconnected.
        }
    }

    private void sendJson(HttpExchange exchange, int status, JsonObject json) throws IOException {
        byte[] bytes = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
        sendBytes(exchange, status, "application/json; charset=utf-8", bytes);
    }

    private void sendBytes(HttpExchange exchange, int status, String contentType, byte[] bytes) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", contentType);
        if (bytes.length == 0 && status == 204) {
            exchange.sendResponseHeaders(status, -1);
            return;
        }
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    private String sessionCookie(HttpExchange exchange) {
        String header = exchange.getRequestHeaders().getFirst("Cookie");
        if (header == null) {
            return null;
        }
        for (String part : header.split(";")) {
            int separator = part.indexOf('=');
            if (separator < 0) {
                continue;
            }
            String name = part.substring(0, separator).trim();
            if (SESSION_COOKIE.equals(name)) {
                return part.substring(separator + 1).trim();
            }
        }
        return null;
    }

    private String sessionCookie(String value, long maxAgeSeconds, boolean secure) {
        return SESSION_COOKIE + "=" + value
                + "; Path=/; HttpOnly; SameSite=Strict; Max-Age=" + maxAgeSeconds
                + (secure ? "; Secure" : "");
    }

    private static boolean isSecureRequest(HttpExchange exchange) {
        String forwardedProto = exchange.getRequestHeaders().getFirst("X-Forwarded-Proto");
        if (forwardedProto != null && forwardedProto.equalsIgnoreCase("https")) {
            return true;
        }
        String visitor = exchange.getRequestHeaders().getFirst("CF-Visitor");
        return visitor != null && visitor.toLowerCase(Locale.ROOT).contains("\"https\"");
    }

    private static String queryParameter(HttpExchange exchange, String name) {
        String query = exchange.getRequestURI().getRawQuery();
        if (query == null || query.isEmpty()) {
            return null;
        }
        for (String pair : query.split("&")) {
            int separator = pair.indexOf('=');
            String rawKey = separator >= 0 ? pair.substring(0, separator) : pair;
            try {
                String key = URLDecoder.decode(rawKey, StandardCharsets.UTF_8);
                if (name.equals(key)) {
                    return separator >= 0 ? URLDecoder.decode(pair.substring(separator + 1), StandardCharsets.UTF_8) : "";
                }
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
        return null;
    }

    private static boolean constantTimeEquals(String left, String right) {
        if (left == null || right == null) {
            return false;
        }
        return MessageDigest.isEqual(left.getBytes(StandardCharsets.UTF_8), right.getBytes(StandardCharsets.UTF_8));
    }

    private static void putNullable(JsonObject object, String key, String value) {
        if (value == null) {
            object.add(key, JsonNull.INSTANCE);
        } else {
            object.addProperty(key, value);
        }
    }

    private StaticAssets loadAssets() {
        return new StaticAssets(
                readResource("web/dashboard.html"),
                readResource("web/styles.css"),
                readResource("web/app.js"));
    }

    private static String readResource(String name) {
        try (InputStream input = WebAccessManager.class.getClassLoader().getResourceAsStream(name)) {
            if (input == null) {
                throw new IllegalStateException("Missing dashboard resource: " + name);
            }
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read dashboard resource: " + name, exception);
        }
    }

    private static final class ApiException extends RuntimeException {
        private final int status;
        private final String code;

        private ApiException(int status, String code, String message) {
            super(message);
            this.status = status;
            this.code = code;
        }
    }

    private record StaticAssets(String dashboardHtml, String styles, String appJs) {
    }
}

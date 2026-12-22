package dev.esteladac.minevanced.plugin.web;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Starts and stops a Cloudflare Quick Tunnel ({@code cloudflared}) pointing to
 * the local dashboard server.
 */
public final class CloudflaredTunnel {
    private static final Pattern URL_PATTERN = Pattern.compile("https://[a-zA-Z0-9-]+\\.trycloudflare\\.com");
    private static final long START_TIMEOUT_SECONDS = 30;

    private final Logger logger;
    private Process process;
    private String publicUrl;

    public CloudflaredTunnel(Logger logger) {
        this.logger = logger;
    }

    public synchronized String ensureStarted(String executable, int localPort) throws WebException {
        if (isRunningLocked() && publicUrl != null) {
            return publicUrl;
        }
        stopLocked();

        String target = "http://127.0.0.1:" + localPort;
        ProcessBuilder builder = new ProcessBuilder(
                executable,
                "tunnel",
                "--url", target,
                "--no-autoupdate");
        builder.redirectErrorStream(true);

        Process started;
        try {
            started = builder.start();
        } catch (IOException exception) {
            throw new WebException(502,
                    "Could not start cloudflared ('" + executable
                            + "'). Install cloudflared and make sure it is on PATH or configure web.tunnel.cloudflared-path.",
                    exception);
        }
        this.process = started;

        CompletableFuture<String> urlFuture = new CompletableFuture<>();
        Thread.ofVirtual().name("Minevanced-cloudflared-reader").start(() -> readOutput(started, urlFuture));

        try {
            String url = urlFuture.get(START_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!started.isAlive()) {
                stopLocked();
                throw new WebException(502, "cloudflared exited before the tunnel was ready.");
            }
            url = url.replaceAll("/+$", "");
            this.publicUrl = url;
            logger.info("Dashboard tunnel started: " + url);
            return url;
        } catch (TimeoutException exception) {
            stopLocked();
            throw new WebException(504, "Timed out waiting for the cloudflared tunnel URL.");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            stopLocked();
            throw new WebException(503, "Interrupted while starting the cloudflared tunnel.", exception);
        } catch (ExecutionException exception) {
            stopLocked();
            Throwable cause = exception.getCause();
            String detail = cause == null || cause.getMessage() == null ? exception.getMessage() : cause.getMessage();
            throw new WebException(502, "cloudflared failed to start: " + detail, cause);
        }
    }

    public synchronized boolean isRunning() {
        return isRunningLocked();
    }

    public synchronized String publicUrl() {
        return isRunningLocked() ? publicUrl : null;
    }

    public synchronized void stop() {
        stopLocked();
    }

    private boolean isRunningLocked() {
        return process != null && process.isAlive();
    }

    private void stopLocked() {
        Process current = process;
        process = null;
        publicUrl = null;
        if (current == null) {
            return;
        }
        current.destroy();
        try {
            if (!current.waitFor(3, TimeUnit.SECONDS)) {
                current.destroyForcibly();
                current.waitFor(2, TimeUnit.SECONDS);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            current.destroyForcibly();
        }
    }

    private void readOutput(Process started, CompletableFuture<String> urlFuture) {
        String detected = null;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(started.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (logger.isLoggable(Level.FINE)) {
                    logger.fine("[cloudflared] " + line);
                }
                if (detected == null) {
                    Optional<String> found = parseUrl(line);
                    if (found.isPresent()) {
                        detected = found.get();
                        urlFuture.complete(detected);
                    }
                }
            }
        } catch (IOException ignored) {
            // Process terminated or stream closed.
        }

        if (!urlFuture.isDone()) {
            urlFuture.completeExceptionally(new IOException("cloudflared exited before printing a public URL."));
        }

        synchronized (this) {
            if (this.process == started && this.publicUrl != null) {
                logger.warning("cloudflared tunnel exited unexpectedly.");
                this.process = null;
                this.publicUrl = null;
            }
        }
    }

    static Optional<String> parseUrl(String line) {
        if (line == null) {
            return Optional.empty();
        }
        Matcher matcher = URL_PATTERN.matcher(line);
        return matcher.find() ? Optional.of(matcher.group()) : Optional.empty();
    }
}

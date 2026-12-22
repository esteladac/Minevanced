# Minevanced

Base plugin for **Folia 26.3** with:

- GitHub Releases auto-updates (verified downloads, automatic apply),
- a hot-swappable core loaded in a dedicated `ClassLoader` (no restart for core updates),
- an embedded Material 3 Expressive web dashboard (violet/rose theme) exposed through a single-use, browser-bound link and a Cloudflare Quick Tunnel,
- permission-gated dashboard settings and actions,
- an in-game chest GUI (`/minevanced gui`) using the same permission-gated settings and actions,
- an optional Material 3 Expressive resource pack that restyles the chest GUI (auto-downloaded by clients that accept the prompt),
- automatic pause of world simulation while no players are connected, with instant resume on connection,
- English by default and an optional French translation (`language: fr`),
- Folia-safe scheduling (`GlobalRegionScheduler` / `AsyncScheduler`).

## Requirements

- Folia 26.3 (built against `dev.folia:folia-api:26.3.build.31-stable`).
- Java 25 (required by the Folia 26.3 API).
- [cloudflared](https://developers.cloudflare.com/cloudflare-one/connections/connect-networks/downloads/) is **optional**: if no executable is found, the plugin auto-downloads the official binary into `plugins/Minevanced/tunnel/` (verified with the GitHub SHA-256 digest). You can also install it on `PATH` or set `web.tunnel.cloudflared-path`.

## Installation

1. Download `Minevanced-<version>.jar` from [GitHub Releases](https://github.com/esteladac/Minevanced/releases).
2. Put it in the server's `plugins/` directory.
3. Start the server. Files are created in `plugins/Minevanced/`:
   - `config.yml`
   - `lang/en.yml`, `lang/fr.yml`
   - `runtime/` (versioned core jars used by the hot-swapper)
   - `updates/` (staged update jars)
   - `cache/` (GitHub release cache)
   - `tunnel/` (auto-downloaded `cloudflared` binary and version metadata)

## Configuration

`plugins/Minevanced/config.yml`:

```yaml
# en (default) or fr
language: en

notify-admins-on-join: true

pause-when-empty:
  enabled: true
  delay-seconds: 1

updater:
  enabled: true
  repository: esteladac/Minevanced
  check-on-startup: true
  initial-delay-seconds: 10
  check-interval-minutes: 360
  auto-download: true
  auto-apply: true
  include-prereleases: false

web:
  enabled: true
  bind-address: 127.0.0.1
  port: 8765
  link-ttl-minutes: 5
  session-ttl-minutes: 30
  tunnel:
    auto-download: true
    cloudflared-path: cloudflared

resource-pack:
  enabled: true
  offer-on-join: true
  force: false
  url: ''
  sha1: ''
```

`cloudflared-path` can be a command name on `PATH`, an absolute path, or `auto` to force the managed binary in `plugins/Minevanced/tunnel/`.

### Languages

- English is the default.
- Set `language: fr` to switch player-facing messages, command responses and the dashboard to French.
- Defaults are bundled in the jar. Edit `plugins/Minevanced/lang/en.yml` or `fr.yml` to override messages (MiniMessage format). Missing keys fall back to English.
- Run `/minevanced reload` after editing configuration or language files.

## Commands

| Command | Permission | Description |
| --- | --- | --- |
| `/minevanced gui` | `minevanced.gui` | Open the chest GUI control panel (players only). |
| `/minevanced pack` | — (players) | Resend the optional resource pack offer. |
| `/minevanced web` | `minevanced.dashboard` | Start/reuse the tunnel and get a single-use dashboard link. |
| `/minevanced web status` | `minevanced.dashboard` | Show dashboard server, tunnel and session status. |
| `/minevanced web stop` | `minevanced.admin` | Stop the tunnel and revoke dashboard sessions/links. |
| `/minevanced web revoke` | `minevanced.admin` | Revoke all dashboard sessions and pending links. |
| `/minevanced version` | `minevanced.admin` | Show bootstrap, core, API and server versions. |
| `/minevanced reload` | `minevanced.admin` | Reload `config.yml` and language files, and call the core reload hook. |
| `/minevanced status` | `minevanced.admin` | Show language, core version, updater state and pending update. |
| `/minevanced update check` | `minevanced.admin` | Check GitHub Releases now. |
| `/minevanced update apply` | `minevanced.admin` | Download, verify and apply the latest release. |

`minevanced.admin` is granted to ops by default and is the parent of all `minevanced.dashboard.*` permissions.

## Web dashboard

When `web.enabled` is `true`, the plugin starts an embedded HTTP server on `web.bind-address:web.port` (loopback `127.0.0.1:8765` by default) during `onEnable`. It does **not** expose the dashboard directly to the internet.

1. Run `/minevanced web` in-game or from the console.
2. The plugin resolves `cloudflared`: configured path / `PATH` first, otherwise (when `web.tunnel.auto-download: true`) it downloads the latest official release from `cloudflare/cloudflared` into `plugins/Minevanced/tunnel/cloudflared` (or `cloudflared.exe` on Windows), verifies the SHA-256 digest from the GitHub API, marks it executable and stores `cloudflared.version`. Supported downloads: Linux amd64/arm64/arm/386, Windows amd64/386, macOS amd64/arm64 (tar.gz extraction).
3. The plugin starts (or reuses) a Cloudflare Quick Tunnel with:
   `cloudflared tunnel --url http://127.0.0.1:<port> --no-autoupdate`
4. It replies with a URL of the form `https://<random>.trycloudflare.com/auth?token=<random>`.
5. The **first browser** that opens the link consumes the token and receives an `HttpOnly`, `SameSite=Strict` session cookie, then is redirected to `/dashboard`.
6. The token is stored hashed and is invalidated immediately. Opening the URL again (or from another browser) returns `410 Gone`.
7. The session is bound to the browser's `User-Agent`, expires after the configured idle timeout (`web.session-ttl-minutes`), and can be ended with the **Log out** button, `/minevanced web revoke`, or `/minevanced web stop`.

Security details:

- Links expire after `web.link-ttl-minutes` and are single-use.
- Link and session tokens are 256-bit random values; only their SHA-256 hashes are stored server-side.
- Mutating dashboard requests require the session's CSRF token (`X-CSRF-Token`).
- The dashboard sends a strict Content-Security-Policy, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer` and `Cache-Control: no-store`.
- Request bodies are capped at 32 KiB; sessions are capped at 64 and pending links at 128.
- The HTTP server binds to loopback unless you change `web.bind-address`.
- If the tunnel is stopped, sessions and pending links are revoked.
- The auto-downloaded cloudflared binary is only downloaded over HTTPS from the official GitHub release API, requires the release's `sha256:` digest, is size-limited (150 MiB max) and is written atomically inside `plugins/Minevanced/tunnel/`.

### Dashboard permissions

Permissions are captured when the single-use link is generated. The dashboard only returns sections/actions allowed by that permission snapshot, and the server enforces every change again.

| Permission | Allows |
| --- | --- |
| `minevanced.gui` | Open the chest GUI control panel. |
| `minevanced.dashboard` | Generate a dashboard link and open the dashboard. |
| `minevanced.dashboard.settings.general` | View/edit general settings (language, notify admins on join). |
| `minevanced.dashboard.settings.server` | View/edit server pause-when-empty settings. |
| `minevanced.dashboard.settings.updater` | View/edit updater settings (repository, auto-download/apply, intervals). |
| `minevanced.dashboard.settings.web` | View administrator web/tunnel settings (read-only in the dashboard). |
| `minevanced.dashboard.actions.reload` | Trigger a configuration reload from the dashboard. |
| `minevanced.dashboard.actions.update` | Check for and apply updates from the dashboard. |

`minevanced.admin` grants all of the above by default (ops).

Example for a moderator group with a permissions plugin such as LuckPerms:

```text
/lp group moderator permission set minevanced.gui true
/lp group moderator permission set minevanced.dashboard true
/lp group moderator permission set minevanced.dashboard.settings.general true
/lp group moderator permission set minevanced.dashboard.actions.reload true
```

Moderators configured this way only see the **General** panel and the reload action (in the web dashboard and in the chest GUI). They do not receive the server/updater/web administrator sections or update actions; crafting a request for a forbidden setting returns `403 forbidden`.

Web server settings are read-only in the dashboard; edit the `web` section in `config.yml` and restart the server to apply changes. Server pause settings are editable live from the dashboard **Server** section by users with `minevanced.dashboard.settings.server`.

## Chest GUI

`/minevanced gui` opens a 27-slot chest menu for players with `minevanced.gui` (ops get it through `minevanced.admin`):

- **General**: click the language item to switch English/French, click the notification item to toggle admin join notices.
- **Server & pause**: toggle pause-when-empty and adjust the delay (left click `+1`, right click `-1`, Shift `+/-60`), with live paused/running state.
- **Updater**: toggle updater, startup check, auto-download, auto-apply and pre-releases; adjust startup delay and check interval; display the repository.
- **Web & tunnel** (read-only): web enabled/address/port, link/session TTL, cloudflared auto-download/path, tunnel state/URL and session counts.
- **Actions**: reload configuration, check for updates and download/apply the latest release.

Every entry is gated by the same permission nodes as the web dashboard (`minevanced.dashboard.settings.*` and `minevanced.dashboard.actions.*`). Edits are written to `config.yml` and reloaded live; the GUI updates immediately and includes the same success/error feedback as the commands. The web section stays read-only and points to `config.yml`.

## Optional resource pack (styled GUI)

Minevanced ships an optional Material 3 Expressive resource pack:

- Players receive a **non-forced** resource pack prompt on join when `resource-pack.enabled` and `resource-pack.offer-on-join` are true. Accepting makes the client download it automatically; declining keeps the vanilla fallback icons and vanilla chest look. `/minevanced pack` resends the offer at any time.
- When loaded, the pack provides:
  - custom violet/rose 64×64 icons for every `/minevanced gui` item (applied via custom `item_model` components only while the pack is active);
  - a recolored violet/rose chest container background (`generic_54.png`) — this affects chest-style containers while the pack is active;
  - a pack icon.
- An open Minevanced GUI refreshes immediately when the pack finishes loading, and the GUI keeps working without the pack using base material icons.
- By default `resource-pack.url` is empty (auto): the plugin points to the GitHub Release asset `Minevanced-ResourcePack-<version>.zip` for the running version, and `resource-pack.sha1` is empty (auto): it uses the SHA-1 bundled inside the plugin jar at build time. Set both values to host your own copy.
- `resource-pack.force` defaults to `false`; keep it false to keep the pack optional.

Resource pack sources live in `resourcepack/`:

- `resourcepack/art/svg/*.svg` — editable vector sources for all icons and the pack icon;
- `resourcepack/src/main/resources/` — rasterized PNGs, item model JSON definitions and `pack.mcmeta` (resource pack format 97.1 for 26.3).

The build generates `plugin/build/resourcepack/Minevanced-ResourcePack-<version>.zip` and embeds its SHA-1 as `resourcepack.sha1` inside the plugin jar. The release workflow uploads the zip and its `.sha1` alongside the plugin jar and verifies the hash.

## Pause when empty

`pause-when-empty` freezes world simulation when no players are online and resumes automatically when a connection arrives:

```yaml
pause-when-empty:
  enabled: true
  delay-seconds: 1
```

- `delay-seconds` is counted from the moment the last player leaves (minimum 1 second). The default pauses almost immediately.
- While paused, Folia keeps handling network connections, console commands, global scheduler tasks and the web dashboard, but world simulation stops: world time/weather, block and fluid ticks, entity/block-entity ticking and chunk/random ticks.
- On a player connection (`AsyncPlayerPreLoginEvent` / `PlayerJoinEvent`), the server is unfrozen immediately before the player joins.
- The dashboard overview shows the server as **paused** or **running**, and the **Server** section lets authorized admins change the pause settings live.
- Folia 26.3 disabled Paper's built-in `pause-when-empty` and `/tick` freeze. This feature therefore uses the `ServerTickManager` API and calls Folia's tick-rate manager `tick()` via reflection so its `runGameElements` flag follows the frozen state. If a future Folia build changes that internal, the plugin logs a warning and leaves the server running normally until the integration is updated.
- Disabling the feature or disabling the plugin while paused resumes the server immediately. `server.properties`/`pause-when-empty-seconds` is not modified.

## Updates and hot-swap

- Releases are read from `https://api.github.com/repos/esteladac/Minevanced/releases` (public repository).
- Each release must contain `Minevanced-<version>.jar` and `Minevanced-<version>.jar.sha256` (or a GitHub `sha256:` asset digest). Downloads without a SHA-256 checksum are refused.
- Checks run asynchronously with Folia's async scheduler. The periodic check is rescheduled when the configuration is reloaded.
- A newer core that is compatible with the running bootstrap is swapped live:
  1. listeners from the old core are unregistered and its tracked tasks are cancelled;
  2. the old core is disabled and its `ClassLoader` is closed;
  3. the new core is loaded child-first from the versioned runtime jar and enabled;
  4. on failure, the previous core is reloaded automatically (rollback).
- The plugin jar on disk is also replaced for the next restart, and the newest compatible runtime jar is selected on startup, so the update persists even if the live jar could not be replaced while running.
- **Bootstrap changes:** if a future release requires a newer bootstrap API, the core cannot be swapped into the old bootstrap; the jar is downloaded and staged, and a server restart is required. Bootstrap features are versioned with the core API: the web dashboard requires API 2 (0.2.0), cloudflared auto-download requires API 3 (0.2.1), pause-when-empty requires API 4 (0.3.0), the chest GUI requires API 5 (0.4.0), the violet/rose Material 3 Expressive web redesign requires API 6 (0.4.1), the field-label translation fix requires API 7 (0.4.2) and the optional resource pack / styled GUI requires API 8 (0.5.0), so updating an older release asks for a restart.
- Old `ClassLoader`s are closed and become eligible for garbage collection, but the JVM does not unload classes instantly. Like any plugin hot-reload, repeated swaps in the same JVM hold more memory than a restart.

## Building

```bash
./gradlew build
```

The plugin jar is written to `plugin/build/libs/Minevanced-<version>.jar`.

Project layout:

- `api/` — stable contracts shared by the bootstrap and the hot-swappable core.
- `core/` — core implementation loaded in a child-first `ClassLoader` (`dev.esteladac.minevanced.core.*`).
- `plugin/` — Folia plugin bootstrap: config, languages, commands, updater, swap manager, web dashboard, tunnel, chest GUI and resource pack manager.
- `resourcepack/` — optional Material 3 Expressive GUI resource pack (SVG sources, textures, models, `pack.mcmeta`).

## Releasing

1. Update `version` in `gradle.properties` (for example `0.5.1`).
2. Commit and push the change.
3. Push a matching tag: `git tag v0.5.1 && git push origin v0.5.1`.
4. The `Release` GitHub Actions workflow builds, tests, publishes the plugin jar + `.sha256` and the resource pack zip + `.sha1`, then creates the GitHub release. Minecraft servers running an older version can then hot-update from it.

## License

No license has been chosen for this repository yet.

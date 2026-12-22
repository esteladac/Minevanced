# Minevanced

Base plugin for **Folia 26.3** with:

- GitHub Releases auto-updates (verified downloads, automatic apply),
- a hot-swappable core loaded in a dedicated `ClassLoader` (no restart for core updates),
- English by default and an optional French translation (`language: fr`),
- Folia-safe scheduling (`GlobalRegionScheduler` / `AsyncScheduler`).

## Requirements

- Folia 26.3 (built against `dev.folia:folia-api:26.3.build.31-stable`).
- Java 25 (required by the Folia 26.3 API).

## Installation

1. Download `Minevanced-<version>.jar` from [GitHub Releases](https://github.com/esteladac/Minevanced/releases).
2. Put it in the server's `plugins/` directory.
3. Start the server. Files are created in `plugins/Minevanced/`:
   - `config.yml`
   - `lang/en.yml`, `lang/fr.yml`
   - `runtime/` (versioned core jars used by the hot-swapper)
   - `updates/` (staged update jars)
   - `cache/` (GitHub release cache)

## Configuration

`plugins/Minevanced/config.yml`:

```yaml
# en (default) or fr
language: en

notify-admins-on-join: true

updater:
  enabled: true
  repository: esteladac/Minevanced
  check-on-startup: true
  initial-delay-seconds: 10
  check-interval-minutes: 360
  auto-download: true
  auto-apply: true
  include-prereleases: false
```

### Languages

- English is the default.
- Set `language: fr` to switch player-facing messages and command responses to French.
- Defaults are bundled in the jar. Edit `plugins/Minevanced/lang/en.yml` or `fr.yml` to override messages (MiniMessage format). Missing keys fall back to English.
- Run `/minevanced reload` after editing configuration or language files.

## Commands

Permission: `minevanced.admin` (default: op).

| Command | Description |
| --- | --- |
| `/minevanced version` | Show bootstrap, core, API and server versions. |
| `/minevanced reload` | Reload `config.yml` and language files, and call the core reload hook. |
| `/minevanced status` | Show language, core version, updater state and pending update. |
| `/minevanced update check` | Check GitHub Releases now. |
| `/minevanced update apply` | Download, verify and apply the latest release. |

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
- **Bootstrap changes:** if a future release requires a newer bootstrap API, the core cannot be swapped into the old bootstrap; the jar is downloaded and staged, and a server restart is required.
- Old `ClassLoader`s are closed and become eligible for garbage collection, but the JVM does not unload classes instantly. Like any plugin hot-reload, repeated swaps in the same JVM hold more memory than a restart.

## Building

```bash
./gradlew build
```

The plugin jar is written to `plugin/build/libs/Minevanced-<version>.jar`.

Project layout:

- `api/` — stable contracts shared by the bootstrap and the hot-swappable core.
- `core/` — core implementation loaded in a child-first `ClassLoader` (`dev.esteladac.minevanced.core.*`).
- `plugin/` — Folia plugin bootstrap: config, languages, commands, updater, swap manager.

## Releasing

1. Update `version` in `gradle.properties` (for example `0.2.0`).
2. Commit and push the change.
3. Push a matching tag: `git tag v0.2.0 && git push origin v0.2.0`.
4. The `Release` GitHub Actions workflow builds, tests, generates the `.sha256` file and publishes the GitHub release. Minecraft servers running an older version can then hot-update from it.

## License

No license has been chosen for this repository yet.

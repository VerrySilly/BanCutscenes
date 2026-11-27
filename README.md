# PaperMC-Plugins

Minimal Paper plugin scaffold: builds a JAR that loads on the server and logs enable/disable only.

## Requirements

- **JDK 21** (matches Paper 1.21.x toolchains)
- Paper (or compatible fork) server for **1.21.11** — keep `paper-api` in `build.gradle.kts` aligned with your server build

## Build

```bat
gradlew.bat build
```

Output: `build/libs/NothingPlugin-1.0.0-SNAPSHOT.jar`

## Install

Copy the JAR into your server’s `plugins/` folder and restart (or use a plugin manager reload if you know what you’re doing).

## Project layout

| Path | Purpose |
|------|---------|
| `src/main/java/.../NothingPlugin.java` | Plugin entry (`JavaPlugin`) |
| `src/main/resources/plugin.yml` | Bukkit/Paper metadata (`main`, `api-version`, etc.) |
| `build.gradle.kts` | Gradle + `paper-api` compile dependency |

## Match your server version

If the server is not on **1.21.11**, change the `paper-api` line in `build.gradle.kts` to match your Paper version, then rebuild.

## ban-cutscenes (BanCutscenes)

Cinematic bans on top of **EssentialsX**. Build: `gradlew.bat :ban-cutscenes:build` → `ban-cutscenes/build/libs/BanCutscenes-1.0.0.jar`.

Usage: `/ban <player> <reason...> guillotine` — the executor drops a guillotine blade on the player, the whole server is told, then the player is banned via Essentials' `/ban`. Without a cutscene name, `/ban` behaves exactly as before.

- Permissions: `essentials.ban` + `bancutscene.guillotine` (default true). `essentials.ban.exempt` players are protected.
- Messages/timings: `plugins/BanCutscenes/config.yml` (MiniMessage).
- The target must be online and standing on solid ground. Add more styles by implementing `Cutscene` and registering it in `BanCutscenesPlugin`.

### /banpanel

Opens a native dialog screen (Paper Dialog API) with: the player to ban (dropdown of online players), a reason, the cutscene (or "No cutscene (instant ban)") and a slider for the cutscene length in seconds.

- Permission: `bancutscene.banpanel` (default: op). The cutscene chosen also needs its own `bancutscene.<id>` permission (guillotine: default true). `essentials.ban.exempt` players are not listed.
- The length is the total time from start to the actual ban; it stretches the build-up before the blade drops (minimum effective length is about 4 s with the default `aftermath-ticks`). Slider bounds/default: `panel.*` in `config.yml`.
- Requires a Paper server with the Dialog API (1.21.7+).

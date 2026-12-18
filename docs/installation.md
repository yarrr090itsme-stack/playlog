[← Wiki home](README.md)

# Installation

## Requirements

| | |
|---|---|
| Minecraft | **26.2** |
| Mod loader | **Fabric Loader** 0.20 or newer |
| Dependency | **[Fabric API](https://modrinth.com/mod/fabric-api)** (required) |
| Java | 25 (the same Java your 26.2 server already uses) |

PlayLog runs **only on the server**. It does not load on a client or in singleplayer, and players join with an ordinary vanilla client.

## Installing

1. Set up a Fabric server: <https://fabricmc.net/use/server/>
2. Download `playlog-1.0.0.jar` from [Modrinth](https://modrinth.com/mod/playlog) or [GitHub Releases](https://github.com/yarrr090itsme-stack/playlog/releases).
3. Put it into the server's `mods` folder, next to Fabric API.
4. Start the server. In the console you should see:
   ```
   PlayLog: writing logs to .../player-logs (cleared every 48 h, mode full)
   ```

On first start PlayLog creates:

| Path | What it is |
|---|---|
| `player-logs/` | The log files, one folder per day ([details](log-files.md)) |
| `config/playlog.properties` | Settings ([details](configuration.md)) |
| `config/playlog-access.txt` | Moderators and admins ([details](permissions.md)) |

## Updating

Stop the server, replace the old `playlog-*.jar` with the new one, start the server. Logs, settings and the access list are kept.

## Removing

Delete the jar from `mods`. You can also delete `player-logs/` and the `config/playlog*` files.

## Building from source

Requires JDK 25.

```
git clone https://github.com/yarrr090itsme-stack/playlog.git
cd playlog
./gradlew build
```

The jar appears in `build/libs/`.

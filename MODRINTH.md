# Texts for Modrinth (copy from here)

## General → Name
PlayLog

## General → Summary
Server-side logger: see who opened, looted, broke or blew up chests, who killed whom, and where every player stood. No client install needed.

---

## Description (paste everything below the line)

---

# PlayLog

**PlayLog** is a lightweight **server-side only** logging mod for Fabric. Players join with a normal vanilla client: nothing to install on their side.

Find out who stole from a chest, who griefed a base with TNT, or where a player was standing at 14:30 yesterday, all with simple in-game commands.

## What it logs

- 📦 **Chests & containers**: who opened a chest, barrel, shulker box, furnace, hopper, ender chest, chest minecart or chest boat, and **exactly which items they took or put in**
- 🪓 **Broken containers**: who broke a chest, where, and what was inside
- 💥 **Explosions**: who lit the TNT, where it blew up, how many blocks and chests were destroyed, and what was inside them
- ⚔️ **Kills & deaths**: who killed whom, with which weapon, and the coordinates of both players
- 📍 **Player positions**: every player's coordinates every 10 seconds, plus join and leave

Logs are plain text files in `player-logs/<date>/` inside the server folder, written with readable item names (for example "Diamond Sword" instead of `minecraft:diamond_sword`), including items from other mods.

## Commands

| Command | What it shows |
|---|---|
| `/plog inv <player>` | Opens the player's inventory (view only) |
| `/plog ender <player>` | Opens the player's ender chest (view only) |
| `/plog pos <player> [minutes]` | Where the player was in the last N minutes |
| `/plog at <player> 14:30 [yesterday]` | Where the player stood at that time (±2 min) |
| `/plog chest <x y z>` | Everyone who opened, looted, broke or blew up that container |
| `/plog opened <player>` | All containers the player used |
| `/plog taken <player>` | Everything the player took from containers |
| `/plog tnt [player]` | Recent explosions |
| `/plog kills [player]` | Recent kills and deaths |
| `/plog status` | Log folder and next auto-clear time |
| `/plog language en_us` or `ru_ru` | Change the mod language (admins only) |
| `/plog clear confirm` | Delete all logs now (admins only) |

## Permissions

Server operators can always use `/plog`. Admins can give access to staff without giving them OP:

- `/plog access add <player> moder`: can view logs and inventories
- `/plog access add <player> admin`: can also clear logs and manage access
- `/plog access remove <player>`, `/plog access list`

## Automatic cleanup

Logs are deleted automatically every **48 hours**, so they never fill up your disk. You can change the interval, or switch to "only delete entries older than 48 h", in `config/playlog.properties`.

## Notes

- Requires **Fabric API**.
- **English by default.** Russian is built in: `/plog language ru_ru` (or `language=ru_ru` in `config/playlog.properties`). Switch back with `/plog language en_us`.
- In English the mod makes **no network requests**. When Russian is turned on, the vanilla Russian translation is downloaded **once** from Mojang's official servers (`piston-meta.mojang.com` / `resources.download.minecraft.net`) and cached in `config/playlog-lang/`.
- If TNT is lit by redstone, the game doesn't record who did it. Use `/plog at` to see who was nearby.

---

## License
MIT

## Tags
- Categories: **Utility**, **Management**
- Environment: **Server-side only** (Client: Unsupported, Server: Required)

## Versions → Upload a version
- File: `playlog-1.0.0.jar`
- Version number: `1.0.0`
- Version title: `PlayLog 1.0.0`
- Release channel: Release
- Loaders: **Fabric**
- Game versions: **26.2**
- Dependencies: **Fabric API**, Required
- Changelog: `First public release.`

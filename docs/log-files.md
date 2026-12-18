[← Wiki home](README.md)

# Log files

Logs are plain text files in the server folder:

```
player-logs/
├── 2026-12-18/
│   ├── chests.log
│   ├── explosions.log
│   ├── kills.log
│   └── positions.log
├── 2026-12-19/
│   └── ...
└── last-clear.txt
```

Each line starts with the time, `[HH:MM:SS]`. Coordinates are block coordinates `x y z`, followed by the dimension. Item, block and mob names are written as players see them in game, including items from other mods.

## chests.log

Containers: chests, trapped chests, barrels, shulker boxes, furnaces, smokers, blast furnaces, hoppers, droppers, dispensers, brewing stands, ender chests, chest minecarts, hopper minecarts and chest boats.

```
[14:02:11] Steve opened "Chest" — 120 64 -340 and 121 64 -340, Overworld
[14:02:19] Steve took from "Chest": 32 Diamond, 5 Iron Ingot — 120 64 -340 and 121 64 -340, Overworld
[14:05:40] Alex put into "Barrel": 64 Cobblestone — 3 70 8, Overworld
[14:07:02] Alex broke "Chest" — 10 64 -5, Overworld. Inside: 3 Diamond
[14:09:55] "Chest" — 0 -60 0, Overworld — BLOWN UP. By: Alex (TNT). Inside: 7 Diamond
```

- **took from / put into** is written when the player **closes** the window. It is the difference between what was inside when they opened it and when they closed it.
- A double chest lists both halves.
- Renamed items show the custom name in quotes: `1 Diamond Sword "Excalibur"`.

## explosions.log

All TNT explosions, every explosion caused by a player, and any explosion that destroyed a container.

```
[14:09:55] Alex blew up TNT — 2 -60 0, Overworld. Blocks destroyed: 93, containers: 1
[15:30:12] TNT exploded (unknown who lit it, maybe redstone) — 40 63 12, Overworld. Blocks destroyed: 100
```

Creeper explosions that destroyed no containers are not logged.

## kills.log

All player deaths, and mobs killed by players.

```
[16:11:03] Alex killed Steve (Diamond Sword) — 12 64 21, Overworld. Killer stood at 10 64 20
[16:20:47] Steve died (Steve fell from a high place) — 30 70 -5, Overworld
[16:25:00] Steve killed Cow (Iron Sword) — 50 64 50, Overworld. Killer stood at 49 64 50
```

By default, killing hostile mobs (zombies, skeletons…) is **not** logged to avoid spam. See [Configuration](configuration.md).

## positions.log

Every online player's position every **10 seconds**, plus joining and leaving.

```
[17:00:00] Steve joined the server — 0 70 0, Overworld
[17:00:10] Steve — 4 70 -2, Overworld
[17:42:31] Steve left the server — 210 65 -80, Nether
```

## last-clear.txt

The time of the last full clear. PlayLog uses it to know when the next [automatic clear](configuration.md#automatic-cleanup) is due, even across restarts. Don't edit it.

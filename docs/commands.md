[← Wiki home](README.md)

# Commands

All commands start with `/plog`. They can be used by [moderators and admins](permissions.md), and from the server console. Press **Tab** while typing for suggestions.

Search commands show the **last 30 matching entries**, oldest first, with the date and time of each one. They search everything that is still stored (up to 48 hours by default).

## Players

### `/plog inv <player>`
Opens the player's inventory in a chest window.

- Top 3 rows: main inventory. 4th row: hotbar. Bottom row: helmet, chestplate, leggings, boots, (empty), offhand.
- **View only.** Items cannot be taken out or moved.
- The player must be online.
- From the console it prints the items as a list instead.

### `/plog ender <player>`
Opens the player's ender chest. Same rules as `/plog inv`.

### `/plog pos <player> [minutes]`
Where the player was during the last N minutes (default **10**).

```
/plog pos Steve
/plog pos Steve 60
```

### `/plog at <player> <HH:MM> [yesterday]`
Where the player stood at a given time, **±2 minutes**. Server time is used.

```
/plog at Steve 14:30
/plog at Steve 23:10 yesterday
/plog at Steve 23:10 1        (1 = one day ago, same as "yesterday")
```

## Containers

### `/plog chest <x y z>`
The whole history of one container: who opened it, what they took and put in, who broke it, whether it was blown up. For a double chest, either half's coordinates work.

```
/plog chest 120 64 -340
/plog chest ~ ~-1 ~           (the block under you)
```

### `/plog opened <player>`
Every container the player opened, plus what they took, put in and broke.

### `/plog taken <player>`
Only what the player **took** from containers. The fastest way to check a theft.

## Explosions and kills

### `/plog tnt [player]`
Recent explosions. With a player name: only explosions caused by that player.

### `/plog kills [player]`
Recent kills and deaths. With a player name: entries where that player killed or died.

## Admin commands

These need the **admin** role (or operator level 3+).

| Command | What it does |
|---|---|
| `/plog access add <player> moder` | Make a player a moderator |
| `/plog access add <player> admin` | Make a player an admin |
| `/plog access remove <player>` | Remove access |
| `/plog access list` | Show moderators and admins |
| `/plog language` | Show the current language |
| `/plog language en_us` / `ru_ru` | Switch the mod to English / Russian |
| `/plog clear` | Shows a warning only |
| `/plog clear confirm` | **Deletes all logs** right now |

### `/plog status`
Available to moderators too. Shows where the logs are stored, how often they are cleared, when the next automatic clear happens, and the current language.

[← Wiki home](README.md)

# Investigating griefing

Common situations and the commands that answer them.

## "Someone stole from my chest"

1. Stand next to the chest, look at it and press **F3** to read its coordinates (or use `~ ~ ~`).
2. See its whole history:
   ```
   /plog chest 120 64 -340
   ```
3. Look for `took from` lines. They show who took what and when.
4. Check what else that player took:
   ```
   /plog taken Steve
   ```
5. If they are online, check whether they still have the items:
   ```
   /plog inv Steve
   /plog ender Steve
   ```

## "My chest is gone"

`/plog chest x y z` shows whether it was **broken** (by whom, and what was inside) or **blown up** (by whom, and what was inside).

## "Someone blew up my base"

1. See recent explosions and find the one at your base:
   ```
   /plog tnt
   ```
2. If it says `Steve blew up TNT`, you know who lit it.
3. If it says `unknown who lit it, maybe redstone`, the TNT was set off by redstone, fire or another explosion, and the game doesn't record who did that. Check who was standing nearby at that time:
   ```
   /plog at Steve 15:30
   /plog at Alex 15:30
   ```

## "Who killed me?"

```
/plog kills YourName
```

Shows the killer, the weapon, where you died and where the killer stood.

## "Where was this player?"

```
/plog pos Steve 60        last hour
/plog at Steve 03:15      around 03:15 today
/plog at Steve 03:15 yesterday
```

## Tips

- Act quickly: by default logs are kept for **48 hours** ([change it](configuration.md)).
- Search results show the last 30 entries. For older details, open the files in `player-logs/` directly.
- Moderators can do all of this without being operators. See [Permissions](permissions.md).

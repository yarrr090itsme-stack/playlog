[← Wiki home](README.md)

# FAQ & limitations

## Do players need to install PlayLog?
No. It runs only on the server. Players use a normal vanilla client.

## Does it work in singleplayer?
No. It is a server-side mod and does not load on a client.

## Does it slow the server down?
Writing and reading log files happens on a separate thread, so the game itself does not wait for the disk. The extra work per tick is small.

## How much disk space do logs use?
Plain text lines, cleared every 48 hours by default. Even a busy server stays at a few megabytes.

## Can players see that they are being logged?
No messages are shown to players. Only moderators and admins can use `/plog`. It is good practice to mention logging in your server rules.

## Does the mod connect to the internet?
In English (the default): never. With Russian turned on: once, to download the game's Russian translation from Mojang. See [Configuration](configuration.md#language).

## Known limitations

- **TNT lit by redstone, fire or other explosions** has no recorded owner, because the game doesn't store one. Use `/plog at` to see who was nearby.
- **"took / put" is a before-and-after comparison.** If a hopper moves items while a player has the chest open, that change is counted as the player's. If two players have the same chest open at once, their changes can be mixed up.
- **"opened" is logged on click.** If the chest can't actually open (for example a block is on top of it), an "opened" line is still written, but no "took/put" line follows.
- **`/plog inv` and `/plog ender`** only work for players who are online.
- **Search shows the last 30 entries.** Older entries are still in the files in `player-logs/`.
- With `clear_mode=full`, all logs are deleted at once every 48 hours. Use `clear_mode=rolling` to always keep recent history.

## I found a bug / have an idea
Open an issue: <https://github.com/yarrr090itsme-stack/playlog/issues>

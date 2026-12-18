[← Wiki home](README.md)

# Configuration

Settings are in `config/playlog.properties`, created on first start. Edit the file while the server is **stopped**, then start it again. The language can also be changed in game.

```properties
language=en_us
clear_every_hours=48
clear_mode=full
position_interval_seconds=10
log_mob_kills=true
log_hostile_mob_kills=false
```

| Setting | Default | Meaning |
|---|---|---|
| `language` | `en_us` | `en_us` = English, `ru_ru` = Russian. Affects log lines, command messages and item names. |
| `clear_every_hours` | `48` | How often logs are cleared, in hours. |
| `clear_mode` | `full` | `full` or `rolling`, see below. |
| `position_interval_seconds` | `10` | How often every player's position is recorded. |
| `log_mob_kills` | `true` | Log players killing animals, villagers, pets and other mobs. |
| `log_hostile_mob_kills` | `false` | Also log players killing hostile mobs (zombies, skeletons…). Creates a lot of lines. |

## Automatic cleanup

| `clear_mode` | What happens |
|---|---|
| `full` | Every `clear_every_hours`, **all** logs are deleted at once and recording starts over. |
| `rolling` | Only days whose entries are all older than `clear_every_hours` are deleted, so recent history is always kept. |

With `full`, something that happened a minute before the clear is gone after it. If you want recent history always available, use `rolling`.

`/plog status` shows when the next full clear will happen. `/plog clear confirm` deletes everything immediately.

## Language

```
/plog language ru_ru
/plog language en_us
```

The change applies immediately and is saved to the config. Older log lines stay in the language they were written in. Searches find lines in both languages.

In English the mod makes **no network requests**. When Russian is turned on, the vanilla Russian translation is downloaded **once** from Mojang's official servers (`piston-meta.mojang.com`, `resources.download.minecraft.net`) and cached in `config/playlog-lang/`. Items from other mods use their own Russian translation if they have one, otherwise English.

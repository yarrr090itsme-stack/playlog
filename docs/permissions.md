[← Wiki home](README.md)

# Permissions

PlayLog has two roles. You don't have to make someone an operator to let them check logs.

| | Moderator | Admin |
|---|:---:|:---:|
| Search logs (`pos`, `at`, `chest`, `opened`, `taken`, `tnt`, `kills`) | ✅ | ✅ |
| View inventories and ender chests (`inv`, `ender`) | ✅ | ✅ |
| `/plog status` | ✅ | ✅ |
| Delete all logs (`/plog clear confirm`) | ❌ | ✅ |
| Change the language (`/plog language`) | ❌ | ✅ |
| Give and remove access (`/plog access`) | ❌ | ✅ |

## Who has access automatically

| | Role |
|---|---|
| Server console | Admin |
| Operator level **3 or 4** | Admin |
| Operator level **2** | Moderator |
| Everyone else | Nothing, unless added to the list |

## Giving access

```
/plog access add Steve moder
/plog access add Alex admin
/plog access remove Steve
/plog access list
```

- If the player is online, the `/plog` command appears for them immediately and they get a chat message.
- You can add a player **while they are offline**. Access starts working when they join.
- Access is tied to the player's account, not only to the name. When the player first joins after being added, PlayLog remembers their UUID, so changing their name keeps access and someone else taking the old name does not get it.

## The access file

The list is stored in `config/playlog-access.txt`. Using commands is easier, but the file can be edited by hand while the server is stopped:

```
# role name [uuid]
moder Steve 069a79f4-44e9-4726-a5be-fca90e38aaf5
admin Alex
```

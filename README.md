# COOP-Support-Melodies

A Hytale server mod that turns [Ymmersive Melodies](https://conczin.net/) instruments into support tools.
While you play a song, you and nearby players gain:

- **Movement speed**
- **Mining power:** more damage per hit on blocks
- **Attack damage:** melee, projectile and elemental

## Install

You need a Hytale 0.8.x server (0.8.3 or newer) and the Ymmersive Melodies mod.

1. Download `COOP-Support-Melodies-<version>.jar` from the [Releases page](https://github.com/Aetherbard/COOP-Support-Melodies/releases).
2. Put it in the server's `mods` folder, next to the Ymmersive Melodies jar.
3. Start the server.

## Songs

Right-click with an instrument to open the song list, then click a song to pick it.

**To add your own MIDI files,** press **Upload a song**. It links to a
[web page](https://aetherbard.github.io/COOP-Support-Melodies/) that turns a file into text to paste into the game.
Files can be up to 100 KB. Everyone on the server can play every uploaded song.

To rename or delete one, pick it and press **Edit**. Only its uploader, operators and the host of a co-op world can.
Server owners can allow others with the permission `coopsupportmelodies.editanysong`.

## Playlists

Press **Playlists** in the song list to make and edit your own. Tick songs to add them, and drag them into order.
Click a playlist in the song list to play it. It starts over after the last song until you stop it, and it can shuffle.
Playlists are saved with your player on that server, and only you can see them.

## Settings

The first start creates `COOP-Support-Melodies.json` in this mod's own folder inside `mods`.
Edit it, then restart the server.

| Section | Setting | Meaning |
|---|---|---|
| | `ModVersion` | Set by the mod. Leave it as it is |
| `Detection` | `CheckIntervalSeconds` | How often to check who is playing |
| | `SongTimeoutMs` | How long a song can stall before it counts as stopped |
| `Aura` | `RadiusBlocks` | How far the buffs reach |
| | `RefreshIntervalSeconds` | How often buffs are renewed. Keep it shorter than every `DurationSeconds` |
| | `AffectsMusician` | Whether musicians get their own buffs |
| `SpeedBuff` | `DurationSeconds` | How long the buff lasts after the music stops |
| | `SpeedMultiplier` | `2.0` is twice as fast |
| `MiningBuff` | `DurationSeconds` | How long the buff lasts after the music stops |
| | `BlockDamageMultiplier` | `1.5` is 50% more |
| `AttackBuff` | `DurationSeconds` | How long the buff lasts after the music stops |
| | `DamageMultiplier` | `1.5` is 50% more |
| `Messages` | `ShowStartAndStop` | Chat messages when playing starts or stops |
| | `ShowBuffGained` | Chat and console messages when someone gains a buff |

**Updating the mod resets this file.** Each new version replaces every setting with its own defaults.
Your previous file is kept next to it as `COOP-Support-Melodies.old.json`.

Working on the mod itself? See [MAINTAINING.md](MAINTAINING.md).

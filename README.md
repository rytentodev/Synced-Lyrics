# Synced Lyrics

A client-side Fabric mod for Minecraft 1.21.11. It shows synced lyrics for whatever is playing on Windows (Spotify, Apple Music, browsers, anything that shows up in the Windows media overlay) as animated text placed in the world.

## Requirements

- Windows 10/11
- Minecraft 1.21.11, Fabric Loader 0.17+, Fabric API
- Cloth Config 21.11.x (required) and Mod Menu (optional, for the config button)

## Build

Requires JDK 21. Nothing else is needed: the media helper is compiled with the C# compiler that ships with Windows (.NET Framework 4.8).

```
gradlew build
```

Output in `build/dist/`:

- `synced-lyrics-1.0.0.jar` - the mod
- `SyncedLyricsHelper.exe` - the media helper (also bundled inside the jar)

To build only the helper, run `helper\build.cmd`. It writes `helper\bin\SyncedLyricsHelper.exe`.

## Install

1. Put `synced-lyrics-1.0.0.jar`, Fabric API and Cloth Config in `.minecraft/mods`.
2. Start the game. The mod unpacks the helper to `.minecraft/syncedlyrics/SyncedLyricsHelper.exe` and runs it in the background.

You don't need to copy the exe yourself. If you'd rather use your own build, put it at `.minecraft/syncedlyrics/SyncedLyricsHelper.exe`. The mod overwrites that file whenever it differs from the copy in the jar, so to keep a custom build there, remove `helper/SyncedLyricsHelper.exe` from the jar.

The helper exits when the game closes or crashes, because it watches its stdin pipe.

## Use

- Press `K` to toggle lyrics.
- Press `]` to show lyrics 50 ms earlier and `[` to show them 50 ms later, while a song plays. This saves to the timing offset.
- Rebind keys under Controls > Synced Lyrics.
- Settings: Mod Menu > Synced Lyrics, or edit `config/syncedlyrics.json`.

| Setting | What it does |
| --- | --- |
| Layout | `LINES`: stacked sentences in front of you. `SCATTER`: big words float at their own spots across your view, and each line fades out fully when the next starts |
| Distance | How far in front of you new lines are placed (it moves closer if a wall is in the way) |
| Height offset | Vertical offset from eye level |
| Text scale | Text size. It stays the same size on screen when you change your FOV |
| Text color | Text color |
| Show lines early | Off by default. On shows each line faintly 0.6 s before it's sung, and each word lights up on its beat |
| Color key words | On by default. Words like love, kill, blue, gold, money or night get their own color, and places like Paris, London or Japan get their flag's colors. At most three per line, and a word colored in one line isn't colored again in the next |
| Censor swear words | Off by default. Hides a letter or two (`fu*k`, `sh*t`) instead of starring the whole word |
| Animation style | `WORD`, `LETTER` or `LINE` reveal |
| Text effect | `SHADOW`, `GLOW` or `NONE` |
| Max lines shown | How many old lines stay visible above the current one (`LINES` only) |
| Timing offset | In ms, for players other than Apple Music. Positive shows lyrics earlier. Words already start fading in 80 ms before their timestamp so they are fully visible on the beat |
| Apple Music timing offset | 1050 ms by default, because Apple Music reports its position about a second behind what you hear. `[` and `]` change this one while Apple Music is playing |
| Show timing info | Off by default. Shows what the media player reports and where the lyrics are, in the top left |

## How it works

- `SyncedLyricsHelper.exe` polls the Windows media session (GlobalSystemMediaTransportControlsSessionManager) about every 150 ms and prints one JSON line per poll to stdout: title, artist, album, duration, position and play state.
- Some players (Apple Music) only report whole seconds, rounded down, so the raw position runs up to a second behind. The helper starts by adding half a second. Their update timer runs slightly slower than once a second, so every minute or two the position jumps by 2 s. That tick shows where the song is inside the second, and the correction locks to within about 10 ms.
- The mod smooths the position between polls. Seeks, pauses and track changes are applied right away.
- Track info is cleaned before the lookup: Apple Music's "Artist — Album" artist field is split, stylized letters (JAŸ-Z) are folded, starred titles are filled back in, and versions within a few seconds of the song's length are preferred.
- Lyrics come from LRCLIB (`/api/get`, falling back to `/api/search`). They're cached in `.minecraft/syncedlyrics/cache`. When a song has no lyrics, it's checked again after 3 days.
- Plain (unsynced) lyrics are spread evenly across the song.
- When a line only has a line timestamp, word timing is estimated from how fast the nearby lines are sung.
- Held words grow, up to 35% bigger for a note held over two seconds, and stay that size until their line fades. This is exact for lyrics with word timestamps. Otherwise the hold is estimated from the gap before the next line.
- Text is drawn through the vanilla world render queue (`WorldRenderEvents.BEFORE_ENTITIES` + `submitText`), so it's depth tested like normal world geometry: blocks hide it and it never shows through walls.

## Test

`gradlew runClientGameTest` starts the game, loads a test world, plays a known song through the mod and saves screenshots to `build/run/clientGameTest/screenshots`.

## Timing trace

To see exactly what your media player reports, run this while playing, pausing and resuming:

```
helper\bin\SyncedLyricsHelper.exe --trace 40 > trace.csv
```

It records every timeline change for 40 seconds: when it was seen, play state, reported position and the player's own update time.

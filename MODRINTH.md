# Publishing Synced Lyrics on Modrinth

A step-by-step checklist for the first release. Do these in order.

## 1. Before you upload

- [x] **Source on GitHub.** The repo is https://github.com/rytentodev/Synced-Lyrics. To push new changes later:
  ```
  git add .
  git commit -m "What changed"
  git push
  ```
- [x] **Links in `fabric.mod.json`.** Source, issues and the Modrinth page are filled in. If you pick a different Modrinth URL than `synced-lyrics`, change `homepage`.
- [x] **Icon.** Done. The mod uses `src/main/resources/assets/syncedlyrics/icon.png`. Upload `modrinth-icon.png` (512x512) from the project folder as the Modrinth project icon.
- [x] **License.** MIT, matching the LICENSE file on GitHub.
- [ ] **Release build (made by GitHub, not your PC).** Modrinth asks for the bundled exe to be built by public automation, so the jar you upload must come from GitHub Actions (`.github/workflows/build.yml`). To make a release:
  ```
  git tag v1.0.0
  git push origin v1.0.0
  ```
  A few minutes later the GitHub release page (Releases > v1.0.0) has the jar, the exe and `SHA256SUMS.txt`. Download that jar and upload it to Modrinth. Don't upload a jar built locally.
- [ ] **Test on a fresh instance.** Use a new Modrinth App profile with only Fabric API, Cloth Config, Mod Menu and the jar. Check that:
  - lyrics show for Spotify and for Apple Music
  - `K`, `[` and `]` work
  - the settings screen opens from Mod Menu
  - after closing the game, `SyncedLyricsHelper.exe` is gone from Task Manager

## 2. Take screenshots for the gallery

Take 3 to 5 good ones, in a nice-looking spot with a well-known song playing:
- LINES layout with the GLOW effect
- SCATTER layout, with a colored word or a flag word in view
- the settings screen
- optionally, a short clip of words fading in (link it in the description)

Turn off "Show timing info" before you take them.

## 3. Create the project

On modrinth.com: **Create a project**, type **Mod**.

| Field | Value |
| --- | --- |
| Name | Synced Lyrics |
| URL (slug) | synced-lyrics |
| Summary | Synced lyrics for whatever you're playing on Windows, shown as animated 3D text in the world. |
| Visibility | Public, or Unlisted if you want to test the page first |

Then in the project settings:

- **Categories:** Utility, Decoration. Add Social as an extra if you like.
- **Environment:** Client side required, Server side unsupported.
- **License:** MIT.
- **Links:** Source https://github.com/rytentodev/Synced-Lyrics, Issues https://github.com/rytentodev/Synced-Lyrics/issues
- **Gallery:** upload the screenshots and pick one as featured.

## 4. Content disclosures (required)

Modrinth requires these whenever a mod connects to other programs or sends data to a third party. Leaving them out is a common reason for rejection.

- **External system interactions: yes.**
  Explain: "The mod extracts a small helper program (SyncedLyricsHelper.exe, source included) to .minecraft/syncedlyrics and runs it in the background. It reads the song currently shown in the Windows media controls (title, artist, album, position) and prints it for the mod. It closes when the game closes."
- **Telemetry or data sent to third parties: yes.**
  Explain: "To find lyrics, the song's title, artist, album and length are sent to the public LRCLIB API (lrclib.net). Results are cached locally. Nothing else is sent, and nothing about you or your Minecraft account is sent."
  - Consent model: **Opt-out**. Lookups only happen while lyrics are turned on, so turning them off with `K` stops all requests.
  - Link LRCLIB's site, https://lrclib.net, as the third party.

## 5. Description (paste and edit)

Modrinth requires the description to say what the mod does, why someone would want it, and anything critical a user must know. Don't put body text in headers.

```markdown
Synced Lyrics shows the lyrics of whatever you're listening to as animated text placed in the world in front of you. It works with Spotify, Apple Music, browsers and anything else that shows up in the Windows media controls.

**Windows 10/11 only.** The mod reads the Windows media controls, so it does nothing on macOS or Linux.

**Features**

- Lyrics timed to the song, from the free LRCLIB database
- Two layouts: stacked lines in front of you, or single words scattered around your view
- Words fade and slide in, held notes grow bigger, old lines drift up and fade away
- Key words get their own color (love is red, blue is blue), and some places get their flag's colors
- Optional swear word censoring (fu\*k style, not \*\*\*\*)
- Text is part of the world: walls hide it and it never shows through blocks
- Keeps up with pausing, seeking and skipping
- Separate timing offset for Apple Music, which reports its position about a second late

**Keys**

- K: show or hide lyrics
- ] and [: show lyrics earlier or later in 50 ms steps (Apple Music has its own offset)

Every setting is in Mod Menu > Synced Lyrics: layout, distance, height, size, color, animation, text effect, offsets and more.

**Requirements:** Fabric API, Cloth Config. Mod Menu is optional.

**How it works and privacy**

The mod includes a small helper program (source on GitHub) that reads the song shown in the Windows media controls. It runs in the background while the game is open and closes with it. To find lyrics, the song's title, artist, album and length are sent to lrclib.net. Nothing about you or your account is sent. Lyrics are cached in .minecraft/syncedlyrics.

If no lyrics show for a song, LRCLIB probably doesn't have them.

Antivirus programs sometimes flag small unsigned helper programs. The full source is on GitHub if you want to check it or build it yourself.
```

## 6. Upload the version

In the project, choose **Versions > Create a version**.

| Field | Value |
| --- | --- |
| File | `build/libs/synced-lyrics-1.0.0.jar` |
| Version number | 1.0.0 |
| Version name | Synced Lyrics 1.0.0 |
| Release channel | Release, or Beta if you want early feedback first |
| Loaders | Fabric |
| Game versions | 1.21.11 |
| Dependencies | Fabric API (required), Cloth Config API (required), Mod Menu (optional) |

Changelog: `First release.`

Add the dependencies by searching each project on Modrinth, so the Modrinth App installs them automatically.

## 7. Submit for review

- Click **Submit for review** on the project page. The project stays private until it's approved.
- Expect a **manual technical review** because of the bundled exe. That can take days instead of hours.
- If a moderator asks about the exe, tell them:
  - it reads the Windows media controls
  - it's built from `helper/MediaHelper.cs` with the C# compiler that ships with Windows
  - it never downloads anything
  - it exits when the game closes, because it watches its stdin pipe
  - then link the exact file on GitHub
- Reply in the project's moderation thread. Don't make a new project.

## 8. After approval

- Post the link and a short clip wherever you like.
- For every update:
  1. Bump `mod_version` in `gradle.properties`, then commit and push.
  2. Tag it, for example `git tag v1.0.1` then `git push origin v1.0.1`.
  3. Download the jar from that GitHub release and upload it to Modrinth with a changelog.
- When a new Minecraft version comes out, update `minecraft_version`, `fabric_api_version` and `cloth_version` in `gradle.properties`, plus the `minecraft` range in `fabric.mod.json`. Rebuild, test, and upload as a new version.

## Things to know

- **Lyrics copyright.** The mod doesn't ship any lyrics. It fetches them at runtime from LRCLIB, the same way other lyrics apps do. Don't put full lyrics in your screenshots or description; a line or two in a screenshot is normal.
- **Antivirus false positives.** The exe is unsigned, so some antivirus programs may flag it. The description already covers this. Signing it needs a paid certificate and isn't required.
- **Profanity.** The censor word list lives in the code, which is fine. Keep the project page itself clean (Modrinth rule 1.10).
- **Windows only.** The page says so in bold. Expect some questions from Mac and Linux users anyway.

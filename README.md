# Surf Tracking

<img src="docs/icon.png" width="96" alt="Surf Tracking icon"/>

Android application to keep and browse surf sessions: stats, pictures and videos, year after year.

- One tab per year, with the surfed days only, month after month.
- Each session shows its conditions (tide, swell, wind, wave height and energy...), score and waves ridden.
- Pictures and videos of the session in full screen, with pinch to zoom and video playback.
- Position of the session on a map, read from its pictures.
- Fast with years of sessions: the folder is indexed once, then only what changed is read again, and previews are
  kept on the device.
- Light and dark themes, English and French.

<img src="docs/screenshot-year.png" width="240" alt="Sessions of a year"/> <img src="docs/screenshot-session.png" width="240" alt="A session"/>

## Sessions folder

The application reads a folder of your choice, on the device or on its SD card. It never modifies it.

```
Surf/
├── sessions.xml        stats of the sessions (optional)
├── 2024/
│   ├── 07/
│   │   ├── 14/         pictures and videos of July 14th, 2024
│   │   ├── 20-1/       first session of July 20th
│   │   └── 20-2/       second session of July 20th
```

- Pictures (`jpg`, `png`, `webp`, `heic`) and videos (`mp4`, `mov`, `webm`, `mkv`...) are shown sorted by name.
- The cover of a session is its first picture, unless a `thumb.txt` file in its folder names another one.
- A day folder without stats is shown too, and so is a session without pictures.

The folder is the only thing the application is given access to. Showing a session on the map is the exception: since
Android 10 the position stored in pictures is only readable with access to the pictures of the device, which is asked
the first time the map is opened and can be refused.

### sessions.xml

One element per year, named with the year after an underscore, holding one element per session in chronological order.
When a day holds several sessions, they match the folders `DD-1`, `DD-2`... in the same order.

```xml
<sessions>
  <_2024>
    <session date="07-14" start="10:30" time="1:30" Md="1.2" Mf="2.4" coef="85"
             Hm="0.8" HM="1.2" P="11" Hdir="NO" Vdir="_E" Bft="2" S="3" Vp="12"/>
  </_2024>
</sessions>
```

| Attribute | Meaning |
|-----------|---------|
| `date` | Month and day of the session, as `MM-DD` |
| `start` | Start time |
| `time` | Duration, such as `1:30` or `1h30` |
| `Md`, `Mf` | Tide height at the start and at the end, in meters |
| `coef` | Tide coefficient |
| `Hm`, `HM` | Minimum and maximum wave height, in meters |
| `P` | Wave period, in seconds |
| `Hdir`, `Vdir` | Where swell and wind come from: `_N`, `NE`, `_E`, `SE`, `_S`, `SO`, `_O`, `NO` (or `SW`, `W`, `NW`) |
| `Bft` | Wind force, in Beaufort |
| `S` | Score of the session |
| `Vp` | Waves ridden |

All attributes but `date` are optional. The wave energy is computed from `HM` and `P`.

## Build

Requires a JDK 17 or later, and the Android SDK (platform 37.2).

```bash
./gradlew assembleDebug
```

```bash
./gradlew testDebugUnitTest lintDebug
```

[AGENTS.md](AGENTS.md) describes how the code is organized, its conventions and how to check a change on an emulator,
for coding agents as well as for people. The `tools` folder holds a sample sessions folder generator and an emulator
helper.

## Release

The signed APK is built on demand by the [Release](.github/workflows/release.yml) workflow: *Actions > Release > Run
workflow*, optionally with the version to release. It publishes the APK as a GitHub release tagged with the version.

It needs these repository secrets:

| Secret | Content |
|--------|---------|
| `KEYSTORE_B64` | The keystore, encoded in base 64 |
| `KEYSTORE_PASS` | Password of the keystore and of its key |
| `KEYSTORE_ALIAS` | Name of the key in the keystore |

To build a signed APK locally, provide the same through the environment variables `KEYSTORE_FILE` (path of the
keystore), `KEYSTORE_PASS` and `KEYSTORE_ALIAS`, then run `./gradlew assembleRelease`.

## License

[GNU General Public License v3](LICENSE)

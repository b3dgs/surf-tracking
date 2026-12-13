# Agent guide

Surf Tracking is a single-module Android application (Kotlin, Jetpack Compose, Material 3) that browses surf sessions
stored in a folder of the device: stats from a `sessions.xml` file, pictures and videos from `YYYY/MM/DD[-n]/` folders.
Sessions are added, edited and deleted in the application, which writes `sessions.xml` (and its backup
`sessions.xml.bak`) and nothing else: pictures and videos are never modified, moved or deleted. The data format is
described in [README.md](README.md) and must stay compatible: users already own years of sessions in that layout.

## Commands

A JDK 21 or later (the workflows use 21, 25 works too) and the Android SDK are needed (`ANDROID_HOME`, or `sdk.dir` in
`local.properties`), with the packages `platforms;android-37.2`, `build-tools;36.0.0` and `platform-tools`.

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug   # what the Build workflow runs, run it before any push
./gradlew testDebugUnitTest --tests '*LibraryScannerTest'   # a single test class
./gradlew assembleRelease                              # minified with R8, unsigned unless KEYSTORE_* are set
```

- Lint must stay at 0 issues (`app/build/reports/lint-results-debug.txt`). Fix the cause; suppress only with a comment
  that says why.
- Unit tests only exist for the debug variant: there is no `testReleaseUnitTest` task.
- A release is signed when `KEYSTORE_FILE`, `KEYSTORE_PASS` (store and key) and `KEYSTORE_ALIAS` are in the
  environment. Never commit a keystore or a password. For a local signed build, create a throwaway keystore with
  `keytool` outside of the repository.
- The version is `appVersionName` in `gradle.properties` (or `-PappVersionName=x.y.z`); the version code is derived
  from it as `major * 10000 + minor * 100 + patch`.
- Dependency versions are all in `gradle/libs.versions.toml`.

## Layout

```
app/src/main/kotlin/com/b3dgs/surftracking/
├── data/     model, sessions.xml parsing and editing, folder scan, cache: no Compose, almost no Android
├── media/    previews of pictures and videos (Coil fetcher, disk cache)
└── ui/       Compose screens: home/ (year tabs), session/ (stats and media), edit/ (session form),
              viewer/ (full screen), theme/
app/src/test/kotlin/                     JVM unit tests (JUnit 4), no emulator needed
tools/                                   sample data generator and emulator helper
.github/workflows/build.yml              tests, lint and debug build on push and pull request
.github/workflows/release.yml            manual signed release, published as a GitHub release
```

How the data flows:

1. `SafDocumentTree` lists the folder picked by the user through the Storage Access Framework. It implements
   `DocumentTree`, which tests replace with `FileDocumentTree` over a temporary folder.
2. `LibraryScanner` produces a `LibrarySnapshot` (sessions of `sessions.xml` + content of the day folders). A scan is
   incremental: a day folder or the XML file is only read again when its last modification changed.
3. `SnapshotCodec` stores the snapshot in `files/library.bin` so that the next start shows the sessions at once.
4. `buildLibrary()` merges stats and folders into `Library` > `YearSessions` > `MonthSessions` > `Session`.
5. `LibraryViewModel` exposes a `LibraryUiState`; `SurfTrackingApp` holds the navigation between the screens.
6. A change made in `ui/edit/` goes the other way: `LibraryViewModel.save()` / `delete()` >
   `LibraryRepository.change()` > `SessionsFile` (reads the file, checks it, keeps a backup, writes) >
   `SessionsXmlEditor` (changes the text). The snapshot is then updated from what was written, without a new scan.

## Rules that are easy to break

- **Speed with many sessions is the point of the application.** Nothing may read the folder or decode a picture on
  the main thread, lists stay lazy, and previews go through `Thumbnail` (cached on disk), never through the full
  picture. After a change in `data/` or `media/`, compare the `SurfTracking` log lines ("Known sessions shown in",
  "Sessions folder read in") before and after with the large sample data.
- **Changing what `LibrarySnapshot` stores requires bumping `MAGIC` in `SnapshotCodec`**, so that old caches are
  dropped instead of misread.
- **Sessions of the same day**: the n-th `<session>` of a day in XML order matches the folder `DD-n`; the first one
  falls back to the plain `DD` folder. `LibraryBuilderTest` covers the cases, extend it rather than guessing.
- **`sessions.xml` belongs to the user and is edited in place, never regenerated.** `SessionsXmlEditor` works on the
  text and only touches the element concerned, so that comments, layout, unknown attributes and values as typed
  (`1h30`, `SW`, `1,5`) survive. It parses its own result and refuses to return it if any other session changed.
  `SessionsFile` refuses to write when the file no longer holds the sessions of the snapshot
  (`SessionsChangedException`), keeps the previous content in `sessions.xml.bak`, and reads the file back after
  writing. Keep these checks, and never write anything else in the folder: no picture or video is modified, renamed or
  deleted. A new attribute goes in `SessionAttributes`, which the parser and the editor share.
- **Deleting a session must not shift the next ones of the day** away from their `DD-n` folders: a
  `<session date="MM-DD"/>` placeholder is left when a folder would be affected (`LibrarySnapshot.edit`).
- **Storage goes through the Storage Access Framework only.** No broad storage permission to list or show files. The
  single exception is the position of a session: Android 10+ strips the GPS position from pictures opened through the
  folder picker, so `LibraryRepository.location()` asks the media library for the original, which needs picture
  access and `ACCESS_MEDIA_LOCATION`, requested only when the user taps the map action.
- `compileSdk` needs the minor API level (`release(37) { minorApiLevel = 2 }`): Compose and Coil require 37.1 or more.
- Texts shown to the user live in `res/values/strings.xml` and `res/values-fr/strings.xml`: always update both.
- The release build is minified: a class reached by reflection or serialization needs a rule in
  `app/proguard-rules.pro`, and a change in navigation routes, Coil or Media3 usage has to be checked with the
  release build on a device, not only the debug one.

## Conventions

- Every Kotlin source file starts with the GPL header found in the existing files (`Copyright (C) 2018-2026 ...`); the
  last year follows the year of the latest change of the project, in every file at once.
- KDoc on classes and on anything not obvious; comments explain why, not what. Lines up to 120 characters.
- Composables receive state and callbacks; only `SurfTrackingApp` knows the view model and the navigation.
- A behaviour change in `data/` comes with a unit test.
- Commit messages are one sentence in the past passive voice ending with a period, such as
  `Year tabs kept when the folder is refreshed.`, prefixed with `#<issue>: ` when an issue exists.
- Update `README.md` when the folder layout, the `sessions.xml` attributes, the build or the release change.

## Checking on an emulator

Unit tests do not cover the screens. For a change in `ui/`, `media/` or the storage access, run the application:

```bash
python3 tools/sample-data.py /tmp/Surf            # 72 sessions; add --large for about 500 (needs Pillow and ffmpeg)
tools/emulator.sh create 31                       # once: system image and device "api31"
tools/emulator.sh start 31                        # headless, waits until Android is started
adb push /tmp/Surf /sdcard/Surf
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.b3dgs.surftracking/.MainActivity
tools/emulator.sh ui                              # texts on screen with the coordinates of their centre
tools/emulator.sh tap 540 1300
tools/emulator.sh shot /tmp/home.png
adb logcat -d -s SurfTracking:I AndroidRuntime:E  # timings and crashes
tools/emulator.sh stop
```

- The folder picker opens from "Choose folder" on first start. On API 26: "More options" > "Show internal storage",
  "Show roots" > the device, `Surf`, "SELECT". On API 29 or more: "Show roots" > the device, `Surf`, "USE THIS FOLDER",
  "ALLOW". `tools/emulator.sh ui` gives the coordinates to tap at each step.
- Editing needs write access to the folder: a folder chosen before the application could edit shows "Allow changes"
  on the first change, which opens the picker in that folder. After a change made on the emulator, compare the file
  with the one pushed: `adb pull /sdcard/Surf/sessions.xml /tmp/after.xml && diff /tmp/Surf/sessions.xml /tmp/after.xml`
  must show the edited session only, and `sessions.xml.bak` must hold the previous content.
- No map application is installed on the emulator: the map action is checked with
  `adb logcat -d | grep "geo:"`, which shows the position sent.
- Without hardware acceleration (no `/dev/kvm`, the usual case in a cloud container) the script falls back to
  software emulation, 30 to 50 times slower than a phone: API 26 is comfortable, API 31 is usable with the default
  sample data once it has settled, a few minutes after "Started" (tap "Wait" on "not responding" dialogs), API 34 and
  above do not get to a usable state. Timings measured there only compare with other timings measured there.
- Check at least API 26 (the minimum) and one of API 29 or more, where storage rules differ.
- French texts are checked on API 26, where the system restarts quickly:
  `adb root && adb shell "setprop persist.sys.locale fr-FR; stop; sleep 3; start"` (`en-US` to come back).

## Pull requests

- Pull requests target `main`. Once every check of the pull request is green on its head commit (the Build workflow:
  tests, lint and debug build), with no conflict and no review comment left open, squash-merge it without asking
  (owner decision of 2026-12-13), then check the Build run of `main` for the merge commit.
- Never merge with a red check, and never a pull request you did not open unless asked. A release (the Release
  workflow) is started by the owner only.

## Before handing over

- `./gradlew testDebugUnitTest lintDebug assembleDebug` passes with 0 lint issues.
- Screens touched were looked at on an emulator, or the hand-over says they were not.
- Both languages updated, `README.md` updated when relevant, no secret and no generated file committed.

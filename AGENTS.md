# AGENTS.md — AntennaPod Desktop

Guidance for coding agents working in this repository. Current version: **0.4.8**.

## What this is

A native Windows port of [AntennaPod](https://github.com/AntennaPod/AntennaPod).
The Java engine (feed parser, model, sync, storage) was ported out of the
Android app and rebuilt on top of a JavaFX desktop UI. No Android runtime —
the Android/Androidx APIs the engine needs are re-implemented as JVM shims
inside `core`.

## Modules

- `core/` — Java library: ported AntennaPod engine
  (`de.danoeh.antennapod.*` under `core/src/main/java`)
  - `UpdateChecker` / `UpdateDownloader` — finds and fetches a newer release from
    the project's own GitHub releases; `UpdateInstaller` writes the hidden
    PowerShell helper that waits for the app to exit, runs the setup exe with
    `/qn` into the same folder and starts the app again (see Updates below)
  - `model/` (feed, playback, download), `parser/` (feed, transcript),
    `net/` (discovery: Apple/fyyd/PodcastIndex, sync: gPodder/Nextcloud, ssl),
    `storage/` (SQLite-backed desktop storage, import/export OPML, preferences)
  - `android/` + `androidx/` — hand-written compatibility shims the ported
    engine depends on (Log, XML, media, collections). Keep them minimal.
  - 39 test classes (JUnit 4) in `core/src/test`.
- `app/` — JavaFX UI (24 classes under
  `app/src/main/java/de/danoeh/antennapod/desktop`): `DesktopApp` (scenes),
  `PlaybackManager` (JavaFX media playback), `TrayManager` (system tray),
  `WindowChrome` (the app-drawn title bar; the stage is undecorated),
  `WindowsTaskbar` + `ThumbBar` (ITaskbarList3 via JNA: taskbar progress and
  the media buttons under the taskbar thumbnail), `MediaKeys` (the keyboard's
  media keys), `SmtcManager` + `SmtcArtwork` (the episode in the Windows volume
  flyout and media card via WinRT SMTC), `TaskbarIcon` (the playing episode's
  artwork drawn into the
  window icon), `ThemeManager`/`SystemTheme`, `ImageCache`, `Icons`, `Launcher`
  (entry point / main class), `AppIdentity` (the process AppUserModelID),
  `SeekAccent` (artwork colour for the seek bar), `FeedInput` (search-or-subscribe
  field), `StartupRegistration` (start with Windows), `EpisodeScrollMarker` (keeps
  the playing episode in view), `MiddleClickScroll` (middle-click panning),
  `UpdatePill` (the floating card a background update reports through),
  `SilenceScout` (the muted second player that scans ahead for skip silence),
  `InstalledCopy` (whether this exe is the installed copy, from its Uninstall entry).
  27 test classes in `app/src/test`.

## Build, test, run

Requires JDK 17+ (CI uses Microsoft Build of OpenJDK 21). Gradle wrapper only.

```bat
gradlew :core:test :app:test :app:installDist   :: build + all tests (what CI runs)
gradlew :app:run                                :: run the app from source
app\build\install\app\bin\app.bat               :: run the installed distribution
```

- Both modules use the Java 17 toolchain; JavaFX 21.0.4 via the
  `org.openjfx.javafxplugin` Gradle plugin (`app` only).
- Run task adds `--enable-native-access=javafx.media`; keep that flag when
  launching directly. It also adds `-Dfile.encoding=COMPAT` (as do
  `package.ps1` and `applicationDefaultJvmArgs`): AWT draws the tray menu,
  tooltip and balloon through the platform encoding, and JDK 18+ defaults
  `file.encoding` to UTF-8 (JEP 400), which renders Chinese text as boxes.
  Keep the flag whenever the JVM is launched directly; code IO stays explicit
  UTF-8 and does not rely on the default charset.
- `gradlew :app:run -Pportable=<folder>` runs on a separate profile (portable
  mode: library, downloads and settings in that folder). Use it to try anything
  that subscribes, syncs or deletes; a plain run works on the real library in
  `%APPDATA%\AntennaPod` and the real settings (registry), sync account included.
- Tests must not write the real settings: pass settings in and out explicitly
  (see `ProfileBackupTest`) rather than calling `DesktopPreferences.importAll`.
- Tests are JUnit 4 (`useJUnit()` in both build files). `core` tests are pure
  JVM; `app` tests cover theme/tray/UI helpers.
- `DesktopIntegrationTest` exercises the full storage + engine flow end to
  end — run it after touching `core/storage` or the sync engine.

## Workflow

- Every change gets committed and pushed to `main` when done. Do not ask for
  confirmation and do not wait to be told — commit with a clear message and push.

## Conventions

- Windows-first: paths, packaging (jpackage), tray and taskbar integration
  assume Windows 10/11. User data lives in `%APPDATA%\AntennaPod`.
- Native integration degrades to doing nothing rather than failing, and each
  piece has an escape hatch: `-Dantennapod.desktop.customchrome=false` restores
  the system title bar, `-Dantennapod.desktop.taskbar=false` drops the taskbar
  progress, `-Dantennapod.desktop.thumbbar=false` leaves the window procedure
  unsubclassed, `-Dantennapod.desktop.tray=false` disables the tray,
  `-Dantennapod.desktop.icon=false` leaves the playing episode's artwork off
  the taskbar button's corner badge (the button itself always shows the
  shortcut's icon for our AppUserModelID, so the badge is the only place it can go),
  `-Dantennapod.desktop.mediakeys=false` ignores the keyboard's media keys (they
  otherwise follow the active player through the media card; with the card off
  they fall back to claimed hotkeys),
  `-Dantennapod.desktop.smtc=false` hides the episode from the
  Windows volume flyout and media card,
  `-Dantennapod.desktop.appid=false` leaves the process without an explicit
  AppUserModelID (taskbar group, toasts and the media card fall back to
  exe-path identity). Use these
  to isolate a fault before changing the native code.
- Hiding the stage (closing to the tray) destroys its native window and showing it
  creates a new HWND. Anything bound to the window - `WindowsTaskbar`/`ThumbBar`,
  `SmtcManager` - re-binds on `WindowEvent.WINDOW_SHOWN` and replays what it last
  showed; never cache an HWND for the life of the process.
- App identity is `AntennaPod.AntennaPodDesktop`, claimed on the process by
  `AppIdentity` (first thing in `Launcher`) and stamped as
  `System.AppUserModel.ID` on the installed shortcuts by the `ApodStampAumid`
  custom action in `main.wxs` (payload: `packaging/windows/stamp-shortcuts.ps1`,
  embedded base64; re-encode as its header says after changing it). Keep the id
  in step in both places and never version it, or pinned shortcuts group apart
  from the running window.
- `core` must not depend on JavaFX; UI code lives in `app`.
- Toolbar keeps only primary actions direct (subscribe, search, refresh, sync);
  views live under the Library menu, occasional actions under More.
- The episode list scrolls the playing episode into the middle on open and on
  episode switches, once per episode, without touching the selection.
- Each subscription keeps its own episode sort, defaulting to newest-first;
  reads of legacy `sort_code` values fall back to newest, never null.
- Buttons behind background work (subscribe, search, refresh, sync-now,
  test-login) show a spinner and disable until done.
- JavaFX hands out no samples, so everything that reacts to the audio works on the
  spectrum listener, set up in one place (`PlaybackManager.watchSpectrum`). The
  spectrum is tapped after the equalizer and before the volume, some 300 ms ahead
  of what is heard. The audio compressor (`AudioCompressor`, the toggle next to
  skip silence) sets its gain on the equalizer bands, on top of the volume boost,
  and takes that gain back out of what it reads and of what skip silence hears.
- Skip silence never jumps into audio nobody has looked at. `SilenceScout`, a
  second player at volume 0 and 8x, runs ahead and draws the `SilenceMap`; a skip
  goes from inside a mapped silence to just before its end, and only while the
  playing player hears silence too (`SilenceMap.Heard`). No map, no skip. The
  scout is never seeked - after a seek an MP3's spectrum frames are stamped with
  the time played, not the place in the file - so it is replaced by a new one
  started at the position (`setStartTime`) whenever playback leaves what it has
  scanned. It reads the local copy (download or finished cache file), or the
  stream itself only when the playback cache is off. Do not go back to judging
  silence from what the playing player just heard and jumping a fixed step: that
  cut the start of the sentence after nearly every pause.
- Episode state is written through the narrow `DesktopDatabase` writers
  (`updatePlaybackState`, `setMediaDownloaded`, `clearMediaDownload`,
  `setMediaCacheFile`, `updateMediaFromFeed`). The player, downloader, cache
  and refresh each hold their own `FeedMedia` copy, and `updateMedia` rewrites
  every column from whichever copy it is given, undoing the others' changes.
  Changes spanning several statements go through `inTransaction`.
- Files are deleted only through `LocalFolderFeeds.isAppOwned`: the app's media
  and cache folders, nothing else. Local-folder subscriptions (`antennapod_local:`
  feeds, `file:` episode URLs) are the user's own files: never deleted,
  downloaded, listed as downloads, synced or exported to OPML.
- Feed logins live in `feed_credentials` (never in a feed URL) and are answered
  only on a 401 challenge, via `FeedCredentials` (OkHttp interceptor + the
  default `java.net.Authenticator` for JavaFX streaming).
- Modals close on Escape, their close button and a click on the backdrop; the
  episode header drops its controls to a second row when the pane is narrow.
- No database queries or `MediaPlayer` calls from list cells or other FX-thread
  hot paths: load what cells show in the background (see `feedCounts`,
  `syncedPositions` in `DesktopApp`) and let the cells read the snapshot.
- Shared dependencies are declared in `core/build.gradle` (OkHttp, RxJava3,
  org.json, commons-lang3/io, jsoup, xpp3, sqlite-jdbc, slf4j) and exposed via
  `api`, so `app` inherits them. `app` adds only what is desktop-specific: JNA
  (`jna`, `jna-platform`) for the Windows shell calls, which must not leak into
  `core`.
- UTF-8 encoding is forced on all compile tasks; keep sources ASCII-safe or
  encoded UTF-8.
- The seek bar's played run and thumb follow the artwork's dominant color,
  extracted Color-Thief-style (median-cut quantization, most populous box wins)
  and kept raw - even grey/white/black. Null only when there is no artwork.
  Do not reintroduce vivid-boost or theme-blue fallback logic in `SeekAccent`.

## Updates

- "Update now" closes the dialog and downloads in the background behind
  `UpdatePill` (bottom-right, above the player bar): progress and size, close
  cancels. Nothing about the update blocks the window.
- When the download is in and `InstalledCopy.installDir()` finds this exe's
  folder in an `AntennaPod-Desktop` Uninstall entry, the update installs
  quietly: a 10 s countdown (Not now / Restart now), held while an episode is
  playing - a restart never cuts playback off. `UpdateInstaller.launch` starts
  the helper and the app quits; the helper runs the setup exe (jpackage's
  wrapper forwards its arguments to `msiexec /i`) with
  `/qn /norestart INSTALLDIR="<same folder>"`, logs to `updates\install.log`,
  and on success starts the exe again. Any other exit code opens the normal
  wizard, so a failed quiet install is never silent.
- "Not now" keeps a Restart-now card and installs on quit (no restart).
  `installingUpdateVersion` in the settings lets the next start report
  "Updated to ..." and clear the update folder.
- A portable zip, a moved folder or a run from source is not the installed
  copy: it gets the setup wizard when the download is in, as before.
- Windows Installer cannot draw a CheckBox over the wizard backdrop (it paints
  a light square behind the rounded tick box), so the finished page uses an
  Open button instead. Keep it that way.

## Releases / CI

- `.github/workflows/release.yml` — every push to `main` builds + tests and
  uploads artifacts; pushing a `v*` tag publishes a GitHub release
  (portable zip + WiX installer via `jpackage`).
- Both workflows package through `packaging/windows/package.ps1`. Change the
  jpackage options there, never inline in a workflow, so the tag release and
  the auto release cannot ship different installers. It also runs locally
  (`-SkipInstaller` builds the zip without WiX).
- `.github/workflows/auto-release.yml` — runs every 30 minutes: if no commit
  has landed for 30 minutes and the `version` in `app/build.gradle` has no
  `v<version>` tag, it releases that version automatically. To cut a release:
  bump `version = '...'` in `app/build.gradle`, push, and stop committing —
  it appears on its own.
- Version is defined only in `app/build.gradle`; the CI reads it from there.
- `packaging/windows/main.wxs` is jpackage's own WiX template (JDK 21) with the
  setup wizard replaced by ours (`ApodUI`): Welcome (Install / Options...) ->
  Progress -> Finished, worded as an update when an older version is installed
  (`JP_UPGRADABLE_FOUND`) and as Repair / Remove when this version is. It is
  passed with `--resource-dir`; `package.ps1` leaves out `--win-dir-chooser`, so
  jpackage's `JpUI` is empty and WixUIExtension is not linked - every dialog,
  including the error, cancel and files-in-use ones Windows Installer needs, is
  in `main.wxs`. Keep the rest of the file in step if the JDK's template
  changes; jpackage says `Using custom package resource [Main WiX project file]`
  when it picks it up. WiX 3 is needed to build an installer locally.
- Wizard text over the backdrop is transparent: never put text that changes
  while a page is up there (it smears), and test any new text colour - Windows
  Installer drew `236,232,247` as near black, while white and `169,162,200` work.

## Installer branding (done)

The app icon on the setup exe and the themed setup wizard are in place, and
verified against a locally built installer:

- `--icon icons/app.ico` already brands more than the app exe: jpackage's
  `ExecutableRebrander.rebrandInstaller` swaps the icon of the setup
  bootstrapper it emits from `msiwrapper.exe` too, so the setup exe carries the
  app icon (checked by extracting it from a built
  `AntennaPod-Desktop-Setup-*.exe`). `main.wxs` `JpIcon` covers the ARP icon.
  No extra resource is needed for the setup exe.
- Wizard backdrop: `packaging/windows/setup-backdrop.bmp` (493x360, the
  370x270-unit pages at 100% scaling), drawn by
  `packaging/windows/generate-installer-bitmaps.ps1` from the icon's gradient
  mesh with `icons/app.ico` top left and the icon's waveform badge at the centre
  of its broadcast rings. `main.wxs` embeds it as the
  `ApodBackdrop` binary, and `icons/app.ico` as `ApodIcon` for the error dialog.
- The binary paths use `$(env.APOD_BITMAP_DIR)`, which `package.ps1` sets to
  the absolute resource dir. WiX expands `$(env.VAR)` at candle time to an
  absolute path; a plain relative name cannot work because jpackage copies only
  `main.wxs`, `overrides.wxi`, the `.wxl` files and the post-image script into
  its per-build config dir - extra resource-dir files are not staged there (and
  a `-post-image.wsf` runs before the config dir exists/next to `JpAppImageDir`,
  not in it).
- Regenerating: run
  `powershell -ExecutionPolicy Bypass -File packaging/windows/generate-installer-bitmaps.ps1`
  after changing colours or the icon; the BMP is checked in.
- `--win-menu-group 'AntennaPod'` names the Start menu folder; without it
  jpackage files the shortcut under "Unknown".
- App icon designs live in `icons/icon-designs.ps1` and, for the redesign round,
  `icons/icon-designs-redesigns.ps1`. The shipped one is `$ShippedDesign` there
  (`mesh-wave`: the gradient mesh behind a waveform badge in the mesh colours;
  it replaced `gradient-mesh`). `icons/generate-icons.ps1` exports it, or any
  `-Design <key>`, to `app.ico` and the runtime PNGs;
  `icons/generate-candidates.ps1 [-Set redesigns]` renders a round to
  `icons/candidates/` or `icons/redesigns/` with a contact sheet. After a new
  icon, rerun `generate-installer-bitmaps.ps1` too. See `icons/README.md`.
- WiX 3.14.1 is installed on this machine via winget
  (`WiXToolset.WiXToolset`) with
  `C:\Program Files (x86)\WiX Toolset v3.14\bin` appended to the machine PATH.
  The release workflows get WiX preinstalled on `windows-latest`, so
  `package.ps1` needs no changes there. If jpackage ever reports
  "Can not find WiX tools (light.exe, candle.exe)", that PATH is what is
  missing.
- End-to-end check used here: `gradlew :core:test :app:test :app:installDist`
  then `pwsh packaging/windows/package.ps1`, then inspect
  `AntennaPod-Desktop-Setup-<version>.exe` (icon, wizard pages, exit page with
  the "Open AntennaPod Desktop" button). The wizard can be exercised without
  installing by opening the setup exe and cancelling; per-user install, so no
  admin rights are needed. On a machine that already has the same version
  installed, opening it does not reach the welcome page: build a preview with
  another `JpProductCode` (candle `-d`) to see it, and never press Install there.

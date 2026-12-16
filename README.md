# TVBrave

**A Brave-style web browser for Android TV, driven entirely by the remote.**

TVBrave wraps Android WebView in a 10-foot user interface with an on-screen
mouse cursor controlled by the D-pad, a built-in ad & tracker blocker,
HTTPS upgrades, tabs, bookmarks, history and fullscreen video — everything
you expect from a modern browser, tuned for the couch.

[![Build](https://github.com/aswew2432/Browse-android-tv/actions/workflows/build.yml/badge.svg)](../../actions/workflows/build.yml)
[![Release](https://github.com/aswew2432/Browse-android-tv/actions/workflows/release.yml/badge.svg)](../../actions/workflows/release.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

## Screenshots

| TV launcher banner | App icon |
| --- | --- |
| ![TVBrave banner](app/src/main/res/drawable-xhdpi/tv_banner.png) | ![TVBrave icon](app/src/main/res/mipmap-xxxhdpi/ic_launcher.png) |

> Device screenshots (browsing, tab switcher, settings) will be added after the
> first on-device capture; see the feature list below for what they show. The TV
> launcher banner (320×180) and app icon ship with the repo.

## Features

### Remote cursor (the core feature)
- Custom arrow-pointer overlay drawn on top of the page.
- **D-pad moves the cursor** — hold a direction to accelerate from ~8 px/frame
  up to ~40 px/frame.
- **OK / ENTER clicks** at the cursor position (synthetic touch events).
- **Hold OK for a long-press** → context menu (open in new tab, copy link…).
- **Top/bottom edge scrolling**: push the cursor past the top or bottom edge
  and the page scrolls instead.
- Cursor auto-hides after 5 s of inactivity, reappears on any input.
- Configurable **cursor size, speed and colour** (Settings).
- **Real USB/Bluetooth mouse** works too — the overlay follows the pointer,
  right-click opens the context menu, the scroll wheel scrolls.

### Browser
- Multiple tabs with a full-screen tab switcher grid.
- Auto-hiding top bar: back, forward, reload, home, address/search bar,
  tabs and menu — all clickable with the cursor.
- On-screen keyboard (IME) support for the address bar on the TV.
- Bookmarks & history backed by Room.
- Search engines: **Brave Search** (default), Google, DuckDuckGo, Bing.
- Fullscreen video (`onShowCustomView`) — BACK exits fullscreen first.
- File downloads via `DownloadManager`.
- Zoom controls (menu + pinch on touch devices).
- Desktop / mobile user-agent toggle (**desktop by default** — many TV sites
  still serve better desktop pages).
- Dark theme, big text, ≥48 dp focus targets (10-foot UI).

### Privacy (Brave-style)
- **Ad & tracker blocker** with a bundled EasyList-style filter list applied
  through `shouldInterceptRequest` (domain-level blocking, e.g.
  `doubleclick.net` also blocks `ad.doubleclick.net`).
- **Blocked-items counter** in the toolbar, per page.
- **HTTPS upgrade** — `http://` navigations try `https://` first and only
  fall back when the upgrade fails.
- **Third-party cookies blocked** by default (toggleable).
- **Clear data on exit** option (cookies, cache, storage, history).
- Geolocation prompts are always denied.

### Engineering
- Kotlin, Gradle Kotlin DSL, minSdk 21 / targetSdk 34.
- MVVM (`ViewModel`, `StateFlow`, coroutines) with a clean package layout:
  `ui/`, `browser/`, `cursor/`, `data/`, `adblock/`, `settings/`.
- The engine sits behind a `BrowserEngine` interface — GeckoView can be
  swapped in without touching the UI layer.
- Unit tests for cursor movement, URL parsing and filter-list parsing.

## Remote controls

| Input | Cursor Mode (default) | Native Focus Mode |
| --- | --- | --- |
| D-pad ↑ ↓ ← → | Move cursor (hold to accelerate) | Navigate focus / scroll page |
| OK (CENTER) / gamepad A | Left click at cursor | Activate focused item |
| ENTER (keyboard) | Passes through to text fields | Activate focused item |
| Hold OK | Long-press / context menu | Long-press |
| Cursor at top/bottom edge + ↑/↓ | Scroll the page | — |
| MEDIA_PLAY_PAUSE or MENU | Toggle ⇄ Native Focus Mode | Toggle ⇄ Cursor Mode |
| BACK | Back in history | Back in history |
| Hold BACK (0.7 s) or BACK at page root | Exit confirmation dialog | Exit confirmation dialog |
| BACK during fullscreen video | Exit fullscreen | Exit fullscreen |
| RED key | New tab | New tab |
| GREEN key | Bookmarks | Bookmarks |
| YELLOW key | History | History |
| BLUE key | Settings | Settings |

Remote mic button: voice search (when the device has a speech recognizer).
Address bar: focus selects all, ENTER searches, the ✕ button clears.

Mouse (USB/Bluetooth): move = cursor follows, left click = click,
right click = context menu, wheel = scroll.

## Changelog

### v1.0.4
- **Fixed: searching a second time.** The top bar no longer auto-hides while
  the address bar is being edited, focusing the address bar selects all
  (typing replaces the old URL instead of appending), ENTER/IME-GO can no
  longer double-fire one submission, and ENTER now reaches web text fields so
  a page's own search box works. The top bar pushes the page down instead of
  covering it. The address bar got a clear (✕) button.
- **Settings redesigned** as a two-pane TV layout: category sidebar
  (General / Cursor / Privacy & Shields / Search / Appearance / About),
  rounded cards with icons, Material 3 dark theme with Brave-orange accents,
  cursor speed/size sliders with a live pointer preview, colour swatches and
  an engine picker. Strong D-pad focus (scale 1.05 + glowing border).
  BACK returns to the sidebar before exiting.
- **UI polish:** vector-icon top bar, pill address bar, Shields badge with
  the blocked count, styled menu side sheet (replaces the dialog menu),
  a new-tab page (search + favourites + recent history), restyled tab
  switcher / bookmarks / history cards, cursor soft shadow and click ripple,
  slimmer progress bar.
- **Extras:** colour-key shortcuts (RED new tab, GREEN bookmarks, YELLOW
  history, BLUE settings), voice search, restore tabs on launch, GitHub
  update check on the About screen.

### v1.0.3
- Release workflow: treat a blank `KEYSTORE_FILE` as missing so fallback
  signing works without GitHub Secrets. Build-log annotations on failure.

### v1.0.2
- Release workflow: always publish an APK — debug (fallback) signing when
  the keystore secrets are not configured.

### v1.0.1
- README screenshots use the committed banner and icon.

### v1.0.0
- Initial release: TV browser with remote cursor overlay, tabs, bookmarks,
  history, Brave Search default, ad-block, HTTPS upgrade, cookie blocking,
  fullscreen video, downloads, zoom and desktop UA.

## Build instructions

Requirements: **JDK 17**, Android SDK 34 (the `ANDROID_HOME` of Android
Studio or the `cmdline-tools` is enough — Gradle resolves the rest).

```bash
git clone https://github.com/aswew2432/Browse-android-tv.git
cd Browse-android-tv
./gradlew assembleDebug          # debug APK  -> app/build/outputs/apk/debug/
./gradlew assembleRelease        # release APK (debug-signed without secrets)
./gradlew lintDebug testDebugUnitTest   # what CI runs
```

## CI/CD

| Workflow | Trigger | What it does |
| --- | --- | --- |
| `build.yml` | `pull_request`, push to any branch except `main` | JDK 17 + Gradle cache, `lintDebug testDebugUnitTest assembleDebug`, uploads the debug APK artifact |
| `release.yml` | tag `v*.*.*` or manual dispatch | decodes the keystore from secrets, builds `assembleRelease`, renames to `TVBrave-<version>.apk`, writes a `.sha256` checksum, publishes a GitHub Release with both attached |
| `auto-release.yml` | merge to `main` | computes the next SemVer from conventional commits (`feat` → minor, `fix`/`chore`/`docs` → patch, `feat!`/`BREAKING CHANGE` → major), bumps `versionCode`/`versionName`, tags, and triggers `release.yml` |

### Required GitHub Secrets

Create these under **Settings → Secrets and variables → Actions** before the
first release:

| Secret | Content |
| --- | --- |
| `KEYSTORE_BASE64` | the keystore file, base64-encoded (`base64 -w0 tvbrave-release.p12`) |
| `KEYSTORE_PASSWORD` | keystore password |
| `KEY_ALIAS` | key alias, e.g. `tvbrave` |
| `KEY_PASSWORD` | key password |

> **Until these secrets exist, releases still publish** — the workflow signs
> the APK with a cached CI fallback key (a generated debug keystore kept in the
> Actions cache so the signature stays stable) and marks the release notes with
> a warning. Configure the secrets and re-run the workflow to re-publish the
> version signed with the official release key.

Generate a keystore with **keytool** (JDK 17):

```bash
keytool -genkeypair -v \
  -keystore tvbrave-release.p12 \
  -storetype pkcs12 \
  -alias tvbrave \
  -keyalg RSA -keysize 4096 \
  -validity 10000 \
  -storepass '<KEYSTORE_PASSWORD>' \
  -keypass '<KEY_PASSWORD>' \
  -dname "CN=TVBrave, OU=TV, O=TVBrave, L=Al Jubayl, ST=Eastern Province, C=SA"
```

> **Never commit the keystore.** It is matched by `*.p12` / `*.jks` /
> `*.keystore` in `.gitignore`; CI decodes it from `KEYSTORE_BASE64` at
> build time. The same alias/passwords must be set in the secrets above.

### Branch protection (recommended)

Protect `main` under **Settings → Branches → Branch protection rules**:

- Require a pull request before merging
- Require status checks to pass: **`build`** (`Lint, test & assemble debug`)
- Require conversation resolution before merging
- Do not allow force pushes or deletions
- Restrict who can push matching `v*` tags to maintainers (optional)

## Install on an Android TV

1. Enable **Developer options** on the TV (Settings → About → tap *Build*
   7 times) and turn on **USB/network debugging (ADB)**.
2. Find the TV's IP (Settings → Network), then from your computer:

```bash
adb connect <tv-ip>:5555       # accept the debugging prompt on the TV
adb devices                    # must list the TV
adb install TVBrave-1.0.0.apk  # release APK from the GitHub Releases page
adb shell am start -n com.example.tvbrave/.ui.MainActivity   # optional: launch
```

If the TV refuses the connection, toggle *Network debugging* off/on and
retry `adb connect`. To uninstall: `adb uninstall com.example.tvbrave`.

## Git workflow (from an empty folder)

```bash
git clone https://github.com/aswew2432/Browse-android-tv.git
cd Browse-android-tv
git checkout -b feature/initial-tvbrave        # or work on the tracked branch
# ... make changes ...
git add -A
git commit -m "feat: initial TVBrave browser"
git push -u origin feature/initial-tvbrave

gh pr create --base main --title "feat: TVBrave initial release" \
  --body "Initial TVBrave implementation. See README for features and controls."
gh pr checks            # wait for the build workflow to pass
gh pr merge --squash    # squash-merge into main

git fetch origin
git tag v1.0.0 origin/main && git push origin v1.0.0   # triggers release.yml
```

(If `auto-release.yml` is enabled, the tag is created automatically when the
PR merges — the manual tag then becomes a no-op.)

## Project structure

```
app/src/main/java/com/example/tvbrave/
├── TvBraveApp.kt          # Application, singletons
├── browser/               # BrowserEngine interface, WebViewEngine, tabs, UrlUtils, ViewModel
├── cursor/                # CursorMovement (pure math), CursorView, CursorController
├── adblock/               # FilterParser (pure), AdBlocker + bundled filter list
├── data/                  # Room database, DAOs, repositories
├── settings/              # SettingsRepository, settings screen
└── ui/                    # MainActivity, tab switcher, bookmarks, history
app/src/test/java/         # JVM unit tests (cursor, URL parsing, filter parsing)
.github/workflows/         # build / release / auto-release
```

## License

[MIT](LICENSE)

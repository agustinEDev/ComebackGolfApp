<div align="center">

<a href="https://www.comebackgolf.com">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/brand/wordmark-acid.svg">
    <source media="(prefers-color-scheme: light)" srcset="assets/brand/wordmark-deep.svg">
    <img alt="Comeback Golf" src="assets/brand/wordmark-deep.svg" width="260">
  </picture>
</a>

### The app, in your pocket

The Android and iOS apps of Comeback Golf: amateur golf tournaments among friends,<br>
quick rounds and hole-by-hole scoring that keeps working without coverage.

<a href="https://www.comebackgolf.com"><strong>www.comebackgolf.com</strong></a>
&nbsp;·&nbsp;
<a href="https://github.com/agustinEDev/ComebackGolfWeb">Web app</a>
&nbsp;·&nbsp;
<a href="https://github.com/agustinEDev/ComebackGolfApi">Backend API</a>
&nbsp;·&nbsp;
<a href="CHANGELOG.md">Changelog</a>

<br>

[![CI](https://img.shields.io/github/actions/workflow/status/agustinEDev/ComebackGolfApp/ci.yml?branch=develop&style=flat-square&label=CI&labelColor=222D24&logo=githubactions&logoColor=DDF478)](https://github.com/agustinEDev/ComebackGolfApp/actions/workflows/ci.yml)
[![Coverage gate](https://img.shields.io/badge/coverage%20gate-%E2%89%A590%25%20lines%20%26%20branches-DDF478?style=flat-square&labelColor=222D24)](android/app/build.gradle)
[![Security](https://img.shields.io/badge/security-OWASP%20%C2%B7%20Semgrep%20%C2%B7%20signed%20commits-DDF478?style=flat-square&labelColor=222D24)](#-security)

[![Capacitor](https://img.shields.io/badge/Capacitor-8.6-E8DDCE?style=flat-square&labelColor=222D24&logo=capacitor&logoColor=E8DDCE)](https://capacitorjs.com)
[![Android](https://img.shields.io/badge/Android-7%20to%2016-E8DDCE?style=flat-square&labelColor=222D24&logo=android&logoColor=E8DDCE)](#-getting-started)
[![iOS](https://img.shields.io/badge/iOS-17.4%2B%2C%20App%20Store-E8DDCE?style=flat-square&labelColor=222D24&logo=apple&logoColor=E8DDCE)](https://apps.apple.com/app/comeback-golf/id6842559469)
[![Version](https://img.shields.io/badge/version-1.3.0-E8DDCE?style=flat-square&labelColor=222D24)](CHANGELOG.md)
[![License](https://img.shields.io/badge/license-all%20rights%20reserved-E8DDCE?style=flat-square&labelColor=222D24)](LICENSE)

</div>

<br>

<table align="center">
  <tr>
    <td align="center" width="25%">
      <img src="assets/icon-only.png" alt="Comeback Golf app icon: the Deep Forest stamp on Acid Lime" width="150"><br>
      <sub><b>The icon</b>, the same as the installed web app</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/images/launch-screen.png" alt="Launch screen with the icon on Off White" width="170"><br>
      <sub><b>Launch</b>, in the brand colours</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/images/scoring.webp" alt="Scoring screen of a fourball quick match on hole 1" width="170"><br>
      <sub><b>Scoring</b>, hole by hole</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/images/offline-page.png" alt="Page shown when the app cannot load: Comeback Golf could not load, try again" width="170"><br>
      <sub><b>No coverage</b> on the very first launch</sub>
    </td>
  </tr>
</table>

---

## Contents

- [What it is](#-what-it-is)
- [How it works](#%EF%B8%8F-how-it-works)
- [Security](#-security)
- [Quality gates](#-quality-gates)
- [Getting started](#-getting-started)
- [Project structure](#-project-structure)
- [Icons and launch screen](#-icons-and-launch-screen)
- [Signing in with Google](#-signing-in-with-google)
- [Sign in with Apple on Android](#-sign-in-with-apple-on-android)
- [Links that open the app](#-links-that-open-the-app)
- [Release bundle for Google Play](#-release-bundle-for-google-play)
- [iOS](#-ios)
- [Roadmap](#%EF%B8%8F-roadmap)
- [Branches](#-branches)

## ⛳ What it is

Comeback Golf is a platform to play golf among friends: tournaments with teams and
captains, quick matches, live leaderboards and scoring on the course, even without
coverage. It already runs as an installable web app; this repository turns it into
the apps people find in the **App Store** (since 1.0) and, next, in **Google Play**.

The app is the product people already know, not a second one to maintain: every
release of the web reaches the app the moment it is published, with no store update
in between.

## 🏗️ How it works

```
┌─────────────── Android app (com.comebackgolf.app) ───────────────┐
│                                                                  │
│   Native shell (Capacitor 8)                                     │
│   · icon, launch screen, back button, permissions, no backups    │
│   · blocking plugins: no native HTTP, cookies or server path     │
│   · Google and Apple sign-in in a browser tab, back by App Link  │
│                                                                  │
│   ┌──────────────── WebView ─────────────────┐                   │
│   │  https://www.comebackgolf.com/start      │ ── session ──▶ api.comebackgolf.com
│   │  the published web app + service worker  │   (__Host- cookies, same site)
│   └──────────────────────────────────────────┘                   │
│                                                                  │
│   www/error.html — shown if the very first launch has no network │
└──────────────────────────────────────────────────────────────────┘
```

- **The web app is loaded, not bundled** (`server.url` with `appStartPath: /start`). The
  session cookies stay same-site with the API, so sign-in works as on the web, and the
  service worker keeps the app working offline once it has loaded.
- **The web app knows it runs inside the app:** the user agent ends in
  `ComebackGolfApp`.
- **A local page** covers the one case the service worker cannot: a first launch with
  no network, or an error of the server.

## 🔒 Security

The app went through an independent security and architecture review before its
first line reached `develop`. What it guarantees, and how it is checked:

| Risk                                                             | Defence                                                                                                                                                                                                                                                                                                                                                                                                                     | Checked by                                   |
| ---------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------- |
| A frame of another origin calling native code                    | The bridge only listens to the main frame of `www.comebackgolf.com` (origin-only `server.url`)                                                                                                                                                                                                                                                                                                                              | Configuration tests                          |
| Injected script reading the httpOnly session through native HTTP | `CapacitorHttp` and `CapacitorCookies` replaced by plugins that reject every call; their JavaScript interfaces removed                                                                                                                                                                                                                                                                                                      | Robolectric + configuration tests            |
| Injected script staying in the app after a restart               | The `WebView` plugin blocked: no `setServerBasePath` or `persistServerBasePath`                                                                                                                                                                                                                                                                                                                                             | Robolectric + configuration tests            |
| The session cloned through a backup or a phone transfer          | No backup and no device transfer of any app data                                                                                                                                                                                                                                                                                                                                                                            | Configuration tests + release manifest check |
| Cleartext traffic or mixed content                               | HTTPS only, no mixed content, no network security config opening cleartext                                                                                                                                                                                                                                                                                                                                                  | Configuration tests + build                  |
| Another app driving ours                                         | Only the launcher activity is exported; from an Intent it takes the sign-in returns, a share or invite link, and a tapped notification's route, and drops the extras                                                                                                                                                                                                                                                        | Robolectric + configuration tests            |
| A crafted link making the app load something else                | Only `https` + the authority of the app's site + `/auth/google/app-callback` or `/auth/apple/app-callback`, compared as written; a query only of what Google writes, or only `ticket`, `state` and `error` in the API's form (bounded, each once); rebuilt before loading. A `/c/` or `/i/` link is never loaded: only its rebuilt route reaches the web app (`EnlaceDeLaWeb`)                                              | Robolectric + configuration tests            |
| Any app or link throwing away the screen the user is on          | A return is only taken while the app has just opened that provider (ten minutes) with that `state`, once; one replayed from the recent apps is ignored; Google's and Apple's waits are apart; an Apple error with no `state` is shown while Apple is awaited but never uses up that wait                                                                                                                                    | Robolectric tests                            |
| The app taking the returns of the web's own sign-in              | It claims addresses the web never uses (`/auth/{google,apple}/app-callback`), and besides only `/c/` and `/i/` of www, pages the app opens (not `app.comebackgolf.com`: no `assetlinks.json`)                                                                                                                                                                                                                               | Configuration tests                          |
| Another app answering for Google's or Apple's sign-in page       | The Custom Tab is sent to a browser by name, not left open; without Custom Tabs, the default browser by name or nothing, never a chooser                                                                                                                                                                                                                                                                                    | Robolectric + configuration tests            |
| A wider JavaScript bridge to open Google or Apple                | Native code with no methods of its own: it only decides that the sign-in opens in a Custom Tab                                                                                                                                                                                                                                                                                                                              | Robolectric + configuration tests            |
| Apple's sign-in loading inside the WebView                       | Every navigation to it that Android reports (`appleid.apple.com/auth/…`, however written) is taken natively: a Custom Tab, the default browser, or refused; never handed back to Capacitor. Form posts are not reported: the site's `form-action 'self'` covers them                                                                                                                                                        | Robolectric + configuration tests            |
| JavaScript calling native code                                   | Only the methods of three plugins of ours: `BarrasDelSistema.ponTema` (`claro` or `oscuro`, only paints the system bars), `AvisosDelMovil` (below) and `CompartirDelMovil.comparte` (only the link of a share, a message of up to 1000 characters and, optionally, a PNG of up to 3 MB); anything else is rejected                                                                                                          | Robolectric + configuration tests            |
| JavaScript reaching the notifications                            | `AvisosDelMovil`: `estado` and `pide` (the permission, asked only once, and the FCM token), `ponNumero` (0 to 99; 0 clears the app's notifications from the tray), `abreAjustes` (the app's notification settings) and the `route` of a tapped notification (only a path: one `/`, no `//`, no `\`); the Firebase service is not exported, and nothing is logged ([docs/push-notifications.md](docs/push-notifications.md)) | Robolectric + configuration tests            |
| Files of the device shared with other apps                       | The FileProvider only covers the cache and the app's own camera photos, and is not exported                                                                                                                                                                                                                                                                                                                                 | Configuration tests                          |
| The signing key published                                        | Keys never tracked; the CI checks the tree and the whole history                                                                                                                                                                                                                                                                                                                                                            | CI guard with its own tests                  |

On iOS the same guarantees, in Swift (`ios/App/App`). The CI checks them with the
configuration tests; the rules that decide what the app accepts (`ios/App/ReglasNativas`)
have their own tests, run on a Mac with `swift test` (not in the CI yet), and the iOS
build is checked on a Mac too:

| Risk                                                             | Defence on iOS                                                                                                                                                                                                                                                                                                                                                             |
| ---------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| A frame of another origin calling native code                    | Every message to the bridge is checked: only the main frame of the site's origin reaches a plugin (`SoloElSitio`)                                                                                                                                                                                                                                                          |
| Native HTTP, cookies, server path or system bars from JavaScript | Only five plugins are reachable, by name: `AvisosDelMovil`, `BarrasDelSistema`, `CompartirDelMovil`, `EntrarConApple` and Capacitor's `Console` log. No class name (Capacitor would build a core plugin from one), no Cordova call. `CapacitorHttp` and `CapacitorCookies` are off in the configuration; HTTP, cookies and WebView replaced by plugins that deny all calls |
| The WebView leaving the site                                     | App-bound domains: the site and its API only (also what lets the service worker run in a `WKWebView`)                                                                                                                                                                                                                                                                      |
| The session cloned through a backup                              | Documents and Library (but its caches) excluded from iCloud and computer backups, at launch and on leaving the foreground                                                                                                                                                                                                                                                  |
| Cleartext traffic                                                | App Transport Security as it comes: no exception of any kind                                                                                                                                                                                                                                                                                                               |
| A crafted link making the app load something else                | Universal Links only for `/c/*` and `/i/*` (each host's AASA), no URL scheme; a link is never loaded, only its rebuilt route reaches the web app (`EnlaceDeLaWeb`). Google's return comes only from the session the app opened                                                                                                                                             |
| JavaScript changing the app beyond colours                       | `BarrasDelSistema.ponTema`, `claro` or `oscuro`: the status bar text and the WebView background                                                                                                                                                                                                                                                                            |
| JavaScript reaching the notifications                            | `AvisosDelMovil`, as on Android, through APNs (no Firebase on iOS): the token in hex with its APNs environment, the icon number, the settings, and a tapped notification's route (`/…`). Banners show without sound with the app open                                                                                                                                      |
| JavaScript abusing Apple's sign-in sheet                         | `EntrarConApple.entra` takes only a 64-character lowercase hex nonce, one sheet at a time; it returns only the code, the token and the name, and rejects with a fixed message. Nothing is logged: Capacitor's logging is off on iOS (`loggingBehavior: none`). Apple's sign-in (`appleid.apple.com/auth/…`) never loads in the WebView nor in a new window                 |

Every guard was **mutation-checked**: breaking each invariant on purpose makes its
test fail. Vulnerabilities are reported privately: see [SECURITY.md](SECURITY.md).

## ✅ Quality gates

The same gates as the web and API repositories. A pull request that fails one does
not merge:

- 🔏 **Signed commits**, verified by GitHub.
- 🔐 **Secret scanning**: TruffleHog, gitleaks with its self-test, and the signing key guard.
- 🔒 **npm audit**, 📜 **licence allow-list** and 🔎 **Dependency Review** for npm; Gradle
  dependencies reach Dependabot alerts through the dependency graph sent on every push
  to `develop` and `main`.
- 🛡️ **Semgrep**: OWASP Top 10, Java, JavaScript and MobSF mobile rules.
- 🔍 **Lint**: Prettier, ESLint and Android lint.
- 🧪 **Tests + coverage**: configuration tests and Robolectric, with a JaCoCo gate of
  90 % lines and branches.
- 🐘 **Build tooling**: every library of the Gradle tooling resolves to the version
  that fixes its advisories, or the build fails (`android/versiones-corregidas.gradle`).
- 🏗️ **Build**: debug and release, with the release manifest checked (not debuggable,
  no backup, no cleartext).

Supply-chain guards keep the pipeline itself honest: actions pinned by SHA, a
validated Gradle wrapper, no `pull_request_target`, no persisted credentials. The
rules of each branch are in [docs/BRANCH_PROTECTION.md](docs/BRANCH_PROTECTION.md).

## 🚀 Getting started

You need **Node 22**, **Java 21** and the **Android SDK** (API 36, with an emulator
image to try it).

```bash
npm ci                         # Capacitor and the tooling
npx cap sync android           # copy the configuration into the native project
(cd android && ./gradlew assembleDebug)
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
```

The checks, as the CI runs them, from the repository root:

```bash
python3 -m unittest discover -s .github/scripts -p "test_*.py"   # the CI scripts and guards
python3 .github/scripts/sin_material_de_firma.py                 # no signing keys, ever
npm run format:check && npm run lint && npm test
npx cap sync android
(cd android && ./gradlew lintDebug lintRelease testDebugUnitTest \
  jacocoTestCoverageVerification assembleDebug assembleRelease -PsinFirebase=true)
```

Push notifications on Android need Firebase's `android/app/google-services.json`, which
never enters the repository (it is ignored): without it debug builds work with no push,
and a release APK or bundle stops (the CI, which never has it, passes `-PsinFirebase=true`). See
[docs/push-notifications.md](docs/push-notifications.md).

The app always loads the published web app: to try a web change inside the app,
publish it first, or, on Android, point `server.url` at your machine for a moment (never
commit it). On iOS that does not work: App Transport Security refuses `http`, the WebView
only navigates within its app-bound domains, and Google's return needs the published
site; it would take an `https` server on a host listed in `WKAppBoundDomains`.

## 📁 Project structure

```
capacitor.config.json      the app: identifier, the web app it loads, its start path
www/                       the local pages (the error page, and the one Capacitor requires)
android/                   the Android project
  app/src/main/java/…      MainActivity, the blocking plugins, and the sign-ins:
                           Google's (GoogleEnPestanaPlugin opens it, VueltaDeGoogle takes
                           its return, SalidaAGoogle waits for it) and Apple's
                           (AppleEnPestanaPlugin, VueltaDeApple, SalidaAApple), with what
                           they share: PestanaDelNavegador (the Custom Tab), VueltaAlSitio
                           (the site and path of a return), NotaDeSalida (the wait); the
                           notifications: AvisosDelMovilPlugin, AvisoTocado,
                           CanalDeAvisos, ServicioDeAvisos (Firebase), TokenDeFirebase,
                           FuenteDelToken; the share sheet: CompartirDelMovilPlugin,
                           PeticionDeCompartir; the links that open the app:
                           EnlaceDeLaWeb; and the system bars: BarrasDelSistemaPlugin
  app/src/test/java/…      Robolectric tests
ios/App/                   the iOS project
  App/                     AppDelegate, SceneDelegate, MainViewController, the same
                           plugins in Swift (and EntrarConApple), SoloElSitio
  ReglasNativas/           what the app accepts, with its tests (swift test): the site and
                           origins, the bridge's allowlist, Google's trip and return,
                           Apple's sheet, the notifications, the share sheet, the links
                           that open the app, the theme and the folders kept out of backups
tests/                     configuration tests (node:test)
assets/                    icon and launch screen sources, and the brand stamps
scripts/                   build-asset-sources.mjs (icon and launch screen sources) and
                           firmar-aab.sh (the signed bundle for Play, plus a copy of R8's
                           mapping)
docs/                      sign-in with Google and Apple, push notifications, links that
                           open the app, branch protection rules, and the README images
.github/                   CI, Dependabot, issue templates and the CI scripts with their tests
ROADMAP.md · SECURITY.md · CHANGELOG.md · LICENSE
```

## 🎨 Icons and launch screen

The icon is the web app's own: the Deep Forest stamp on Acid Lime. Every size comes
from the stamps in `assets/brand/`; the tools are installed only when the brand
changes (sharp ships libvips under LGPL-3.0, outside the licence allow-list):

```bash
npm install --no-save @capacitor/assets@4.0.0 sharp@0.35.6
node scripts/build-asset-sources.mjs
npx capacitor-assets generate --android --iconBackgroundColor '#ddf478' \
  --iconBackgroundColorDark '#ddf478' --splashBackgroundColor '#f8f7f2' \
  --splashBackgroundColorDark '#222d24'
```

`capacitor-assets` also rewrites `AndroidManifest.xml` and the adaptive icon XML: keep
only the image changes, so the manifest's security settings and the full-bleed Acid
Lime background of the icon stay as they are (a configuration test checks the latter).

## 🔑 Signing in with Google

Google refuses to run its sign-in inside a WebView. So the app opens that one page in a
**Custom Tab** (a browser tab on top of the app) and the return comes back through a
verified **App Link**, `https://www.comebackgolf.com/auth/google/app-callback`, which the
app loads in its WebView. From there it is the web app's own flow: it checks the `state`,
uses the PKCE verifier that never left the WebView, and asks the API for the session.

The address is the app's own on purpose: Android hands a claimed address to the app for
everyone, so claiming the web's `/auth/google/callback` would break the sign-in of
whoever uses the browser on a phone with the app. The design, with what an emulator
showed, is in the web repository's `ADR-014` and the API's `ADR-058`.

What to know about it:

- **The app only takes a return it is waiting for**: one that arrives within ten minutes
  of opening Google's page, and once. A link to that address at any other moment just
  brings the app to the front.
- **Leaving Google's page and coming back through the app icon closes the tab**, and the
  sign-in starts again (the activity is `singleTask`). Coming back through the recent
  apps keeps it.
- **With no browser that shows Custom Tabs**, the page opens in the default browser,
  addressed to it by package, on every Android version; never in Android's chooser. If
  nothing opens (no default browser set, none at all, or one Android will not start),
  the trip is forgotten and the button works again. Apple's sign-in does the same ([Android Sign in with Apple](#-sign-in-with-apple-on-android)).
- Still to try on a device: an account with two-step verification, a default browser
  other than Chrome, and Android killing the app while the tab is open.

It relies on three things outside this repository: the web app and the API released with
that address, the address added to the OAuth client in the Google Cloud console, and
`https://www.comebackgolf.com/.well-known/assetlinks.json` with the fingerprints of the keys
that sign the app, which the site already publishes. A build signed with a key not listed there (a
local debug build, say) is not verified; a test device approves the link by hand:

```bash
adb shell pm set-app-links --package com.comebackgolf.app 1 www.comebackgolf.com
```

## 🍏 Sign in with Apple on Android

Android has no system sheet for Apple, so inside the app the web app signs in with Apple
through Apple's web page, as it does with Google: the page opens in a Custom Tab
(`AppleEnPestanaPlugin`, no methods), Apple answers the API, and the API sends the tab to
the app's own return, `https://www.comebackgolf.com/auth/apple/app-callback`, through a
verified App Link. The app loads it only with `ticket`, `state` and `error` in the API's
form and only while it is waiting for that sign-in. No change in the web app. The flow,
what to set up before releasing, the known limits and what to try on a phone are in
[docs/android-apple-sign-in.md](docs/android-apple-sign-in.md).

## 🔗 Links that open the app

From 1.3, a share (`/c/…`) or an invite link (`/i/…`) of `www.comebackgolf.com` opens the
app on that page, also when it was closed: a Universal Link on iOS, a verified App Link on
Android. The app never loads the link: native code checks it (`EnlaceDeLaWeb`) and hands
only its rebuilt route to the web app. Everything else of the site stays in the browser.
How it works, the publication order and how to check it on a device are in
[docs/app-links.md](docs/app-links.md); the decision is the web repository's
[ADR-021](https://github.com/agustinEDev/ComebackGolfWeb/blob/main/docs/architecture/decisions/ADR-021-open-in-the-app-and-sharing-the-link.md).

## 📦 Release bundle for Google Play

Play App Signing keeps the app key; each bundle we upload is signed with our **upload key**,
which never enters the repository (`*.jks` is ignored). `android/app/build.gradle` reads the
keystore path, the alias and both passwords from `CG_UPLOAD_KEYSTORE`,
`CG_UPLOAD_STORE_PASSWORD`, `CG_UPLOAD_KEY_ALIAS` and `CG_UPLOAD_KEY_PASSWORD`. With none of
them, as in the CI, the release builds unsigned; with only some, the build stops and names
the missing ones.

```bash
scripts/firmar-aab.sh   # asks the password without echo, builds and checks the bundle
```

The script keeps the password in memory, passes it only to the Gradle process that signs,
checks the bundle with `jarsigner` and compares its certificate with the upload key's.
Raise `versionCode` before every upload: Play refuses one it has already seen.

The release build runs **R8** (code and resource shrinking, with the app's own keep rules in
`proguard-rules.pro`); the CI checks after the build that every plugin of the app and the
bridge's `postMessage` kept their names (`.github/scripts/comprobar_r8.py`). The mapping that
turns a crash's obfuscated names back into ours travels **inside the bundle**
(`BUNDLE-METADATA/com.android.tools.build.obfuscation/proguard.map`), and Play uses it on its
own. `scripts/firmar-aab.sh` also copies it next to the bundle as
`ComebackGolf-android-<versionName>-<versionCode>-mapping.txt`: a backup to keep with the
`.aab` (on the Datos disk), never in the repository. Because it carries the mapping, the `.aab`
is **never published anywhere but Play**.

## 🍎 iOS

The iOS app is the same shell: Capacitor 8 with Swift Package Manager (no CocoaPods),
bundle `com.comebackgolf.app`, «Comeback» under the icon, iOS 17.4 or later (the first
with the https returns Google's sign-in needs; Capacitor alone asks for 15), iPhone
only, in portrait. Usage texts in English and Spanish (`InfoPlist.strings`). What it adds to the Android one is in the iOS table of [Security](#-security);
Google's sign-in, which there opens in an authentication session, is explained in
[docs/ios-google-sign-in.md](docs/ios-google-sign-in.md), and Sign in with Apple, which
uses the system sheet through the `EntrarConApple` plugin, in
[docs/ios-apple-sign-in.md](docs/ios-apple-sign-in.md).

You need **Xcode** (here on the external disk, `/Volumes/Datos/Xcode.app`, selected with
`xcode-select`; its DerivedData on that disk too). To check that it builds, with no
simulator and no signing:

```bash
npx cap sync ios
(cd ios/App && xcodebuild -project App.xcodeproj -scheme App -configuration Debug \
  -destination 'generic/platform=iOS' CODE_SIGNING_ALLOWED=NO build)
(cd ios/App/ReglasNativas && swift test)   # the Swift rules, on the Mac
```

**On an iPhone:** connect it, open `ios/App/App.xcodeproj` (`npx cap open ios`), pick the
phone and Run. Signing is automatic with the team `K3ZB78KK3A`: Xcode asks for the Apple
account once and creates the certificate and the profile itself; none of them enters
the repository (`*.p12`, `*.mobileprovision`, `*.p8` are ignored). The first run on the
phone needs Developer Mode on and the developer trusted in Settings › General › VPN and
Device Management.

**The site's apple-app-site-association** (`/.well-known/apple-app-site-association`,
served by the web app) lists the app twice: in `applinks`, for `/c/*` and `/i/*` (the links
that open the app), and in `webcredentials`, which Google's sign-in needs.

**A release to the App Store:** raise `MARKETING_VERSION` for a new version and
`CURRENT_PROJECT_VERSION` on every upload (App Store Connect refuses a build number it has
already seen), then Product › Archive in Xcode and Distribute App › App Store Connect. The
build goes to review from App Store Connect, with the privacy answers up to date; «Sign in
with Apple» stays next to Google (App Store rule 4.8).

The icon and the launch screen come from the same sources as Android:

```bash
npx capacitor-assets generate --ios --iconBackgroundColor '#ddf478' \
  --iconBackgroundColorDark '#ddf478' --splashBackgroundColor '#f8f7f2' \
  --splashBackgroundColorDark '#222d24'
```

## 🗺️ Roadmap

iOS is on the App Store (1.0 to 1.3), with Google and Apple sign-in, push notifications,
the native share sheet and links that open the app. Next: Android on Google Play (1.3 is
signed; the app is in closed testing). See [ROADMAP.md](ROADMAP.md).

## 🌿 Branches

GitFlow: `main` is what is published in the stores, `develop` is the integration
branch, and every change arrives through a pull request.

---

<div align="center">
<sub>© 2026 Agustín Estévez Domínguez · All rights reserved · <a href="LICENSE">Licence</a></sub>
</div>

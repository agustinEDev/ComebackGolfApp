# Changelog

All notable changes to the Comeback Golf apps are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the versions follow
[Semantic Versioning](https://semver.org/).

## [Unreleased]

### Changed

- **Third round of December dependency updates:** Capacitor 8.7.1 (iOS, Android, core and
  CLI; its bridge now answers only the main frame of the app's own origin, GHSA-7h4g-wwcm-g79w,
  which the app already enforced with `SoloElSitio` on iOS and the origin rule on Android),
  the Gradle wrapper 8.14.9 (official checksum, also in the configuration test), ESLint
  10.17.0, Prettier 3.10.3, and `gradle/actions` 6.5.0 and `codeql-action/upload-sarif`
  4.39.6 in the CI, pinned by SHA.

### Documentation

- **The docs catch up with 1.3:** the README, the roadmap and `docs/` say that iOS is on the
  App Store and Android still waits for Google Play, name the Android and iOS files that exist,
  describe the App Store release, and link the links that open the app (`docs/app-links.md`,
  web ADR-021).

## [1.3.0] - 2026-12-17

### Added

- **Shares and invite links open in the app** (web ADR-021): `https://www.comebackgolf.com/c/…`
  and `/i/…` are Universal Links on iOS (also on `app.comebackgolf.com`, the host of the web's
  «Abrir en la app») and a verified App Link on Android (www only). The app never loads them:
  their route, rebuilt from a checked host and token (`EnlaceDeLaWeb`, the same rule on both
  platforms: https, no user, no port, the host in any case, the web's exact token shapes, one
  trailing slash dropped), reaches the web app as a tapped notification's (`avisoTocado`),
  which it already follows; also when the link opens a closed app, and not again when
  Android recreates the activity. A link the rule refuses leaves the app where it is; one the web app has not taken yet survives an Android recreation, once. A link
  is never a tapped notification: its `route` extra is not read. Publication order in
  [docs/app-links.md](docs/app-links.md): web release and Worker, Apple's CDN, then review. iOS listens to Capacitor's scene notifications (also the Smart App Banner's
  «Abrir»). Android names the site back (`asset_statements`), so Chrome can tell the web the
  app is installed (`getInstalledRelatedApps`). Needs the web with ADR-021 in production (the
  apple-app-site-association with `applinks`) and, for `app.comebackgolf.com`, its Worker
  deployed ([docs/app-links.md](docs/app-links.md)).

- **The system share sheet with the image of a share** (web ADR-021): the plugin
  `CompartirDelMovil`, `comparte({imagen?, mensaje, url})` → `{resultado}`, the contract of the
  web's `compartirDelMovil.js`. Only the link of a share of the site, a message of up to 1000
  characters and a PNG of up to 3 MB (base64 checked, PNG signature); anything else, or a
  sheet already open, is `fallo` and the web offers the link. iOS: `UIActivityViewController`
  (a popover anchored at the bottom on an iPad), the image in a folder of the caches removed
  when the sheet closes, `compartido` or `cancelado`. Android: a chooser with `ACTION_SEND`,
  the image through the FileProvider (`cache/compartir/`) readable only by the app picked;
  Android cannot tell a cancelled share, so it answers `compartido` once the chooser opens;
  each share writes a file of its own and only the last three stay in the cache, none past a
  start (WhatsApp reads it when the message is sent). Both platforms check the same way (the
  message limit in code points, the host in any case, strict base64), share the link rebuilt
  from the site, write the image off the main thread and answer once: an extension cancelled
  inside the iOS sheet leaves it open, and a view with no window, a chooser that cannot open
  or a file that cannot be written is `fallo`, never a crash. An iOS sheet still open after 55 s is closed by the app (also an extension on top of it) and answers `cancelado`, before the web gives up at 60 s. `CompartirDelMovil` reaches the
  iOS bridge (`PuertaDelPuente`).

### Changed

- **R8 in the Android release build**: code and resource shrinking with the optimizing
  defaults and the app's own keep rules (our plugins by package, the annotations Capacitor
  reads, the bridge's JavaScript interface, readable stack traces), some repeated on purpose
  as defence in depth. The unsigned release APK goes from 5.34 MB to 2.27 MB, and its DEX from
  10.1 MB to 1.46 MB. The CI checks after the build that every plugin and the bridge's
  `postMessage` kept their names. The bundle carries its R8 mapping, which Play uses on its
  own; `scripts/firmar-aab.sh` also copies it next to the bundle as a backup (never committed),
  so the `.aab` is never published anywhere but Play. The unused `custom_url_scheme` string is
  gone.

- **Second round of December dependency updates:** `actions/setup-node` 7.2.0 (pinned by SHA),
  `globals` 17.15.0 and the Gradle wrapper 8.14.8 (its JAR and the official checksum of the
  distribution, also in the configuration test).
- **Dependabot no longer proposes Capacitor majors:** Capacitor 9 is a migration of its own
  (Node 24, AGP 9 with Gradle 9.8, `minSdk` 26, the SwiftUI entry point on iOS), tracked in #33.
- **Dependabot no longer proposes Gradle 9** (major updates of the wrapper are ignored, like
  those of the Android Gradle Plugin): Gradle 9.6+ needs AGP 9, which arrives with a Capacitor
  upgrade.
- **December dependency updates:** ESLint 10.16.0 with `@eslint/js` 10.0.1 (flat config
  unchanged, no new findings), `minimatch` 11.0.10, `com.google.gms:google-services` 4.6.0,
  `mockito-core` 5.25.0 and `github/codeql-action/upload-sarif` 4.39.5 (pinned by SHA). The
  Gradle wrapper stays on 8.14.4: Gradle 9.6+ removed an internal API that AGP 8.13 (the one
  Capacitor 8 uses) needs, so it waits for AGP 9.
- **`enableUnitTestCoverage = true`** in `android/app/build.gradle`: the space-assignment
  syntax is deprecated (removed in Gradle 10) and was the build's only deprecation warning.
- **`.nvmrc` asks for Node 22.13** (it said 22): ESLint 10 needs `^22.13.0` on the 22 line.

### Fixed

- **`scripts/firmar-aab.sh` refused the right upload password** when it had leading or trailing
  spaces: plain `read` stripped them. Both prompts now read with `IFS=`.

## [1.2.0] - 2026-12-09

iOS 1.2 (build 3) and Android 1.2 (`versionCode` 3): push notifications. Needs the API with
ADR-063 and ADR-064 and the web app with ADR-018 in production first. The first release
merged into `main` and tagged: it also carries everything under 1.1.0, which reached the
stores without a tag. iOS and Android ship as 1.2, matching the repository version.

### Added

- **Push notifications and the icon number.** A plugin, `AvisosDelMovil`, with what the web
  app expects (web ADR-018): `estado()` (`concedido`, `denegado` or `sin_preguntar`, never
  asks), `pide()` (asks once and, granted, returns the token: APNs in lowercase hex with its
  environment, `sandbox` or `production`, read from the profile the build carries; FCM on
  Android; rejects with `fallo` or after 20 s with `tiempo`), `ponNumero({numero})` (0 to 99;
  on Android 0 removes the app's notifications, as Android has no number of its own),
  `abreAjustes()` and the event `avisoTocado` with the `route` of a tapped notification
  (a path that starts with `/`, kept until the web app listens when the tap opened the app;
  replays from the recent apps ignored). With the app open a notification shows without
  sound. iOS: APNs only, the `aps-environment` entitlement, the app's own notification
  center delegate set at launch (Capacitor's router off), and the plugin is the fourth the
  bridge lets through by name. Android: Firebase Cloud Messaging only (pinned BoM, no
  token until asked), a service that is not exported, `POST_NOTIFICATIONS`, the channel
  «Avisos de Comeback Golf» (high importance: a heads-up banner with sound, as on iOS), a
  monochrome monogram on Deep Forest, and the silent badge message with `"0"` removing the
  app's notifications from the tray (nothing pending, also when seen elsewhere). With the
  app open a notification shows its banner on a second channel, «Avisos con la app
  abierta», with no sound and no vibration (on Android 7, with no channels, only its icon);
  the channel names follow the phone's language, Spanish by default and English in
  `values-en`; a channel switched off by the person counts as `denegado`.
  A tapped notification's route must start with one `/` and have no `\`. Without
  `google-services.json` (never committed) debug builds work with no push, and a release
  APK or bundle stops (only the CI builds its release past it, with `-PsinFirebase=true`)
  (`docs/push-notifications.md`). A tap's route is read without
  unparcelling other extras (a foreign one cannot crash the app) and is at most 512
  characters with no control characters; on the lock screen a notification the app shows
  reads only «Tienes un aviso nuevo». Before the store review, the data safety form, the
  App Store privacy label and the web privacy policy must name the push token and who
  delivers it (Google, Apple). Capacitor's own logging is off on Android too
  (`android.loggingBehavior: none`); a tap reaches the page on Capacitor's plugin thread;
  on iOS a Boolean is not an icon number.

## [1.1.0] - 2026-12-03

Android `versionCode` 2 (`versionName` 1.1): the first Play build with Sign in with Apple. Needs API 2.86.0 and web 2.100.0, already in production.

### Changed

- **Bigger logo on the iOS icon.** The iOS icon now has its own image with the monogram at about
  76 % of the height; it reused Android's adaptive-icon artwork, whose safe-zone margin left the logo
  small on the iPhone. Android's icon is unchanged.

### Added

- **Sign in with Apple on Android, like Google's.** Apple's page opens in a Custom Tab of a
  browser named by package (or the default browser if none shows Custom Tabs), kept out of
  the WebView: every navigation to Apple's sign-in that Android reports
  (`appleid.apple.com/auth/…`, however it is written; form posts are not reported) is taken by
  a plugin with no methods, `AppleEnPestana`, and never handed back to Capacitor. The return comes back through its own verified App Link,
  `/auth/apple/app-callback`, and is loaded only with `ticket`, `state` and `error` in the
  form the API writes them (bounded, each once, the query rebuilt), and only while the app
  is waiting for that `state` (ten minutes, once, a note apart from Google's); an error with
  no `state` (the API could not check it) is loaded while Apple is awaited, so the page shows
  it, without using up the wait (a forged one cannot block the real return). No change in
  the web app (`docs/android-apple-sign-in.md`). The Custom Tab, the check of the site and
  the note are now shared with Google's sign-in (`PestanaDelNavegador`, `VueltaAlSitio`,
  `NotaDeSalida`). One change for Google too: with no browser that shows Custom Tabs, its page
  now opens in the default browser, addressed to it by package (on every Android version;
  with no default browser, nothing opens), not wherever Capacitor's open Intent lands; the
  manifest declares the query that finds it (a page of any https site); and, for both, if nothing opens the trip is forgotten and the page is told it is
  back, so its button works again.
- **Sign in with Apple on iOS, in the system sheet.** A plugin, `EntrarConApple`, with one
  method the web app calls (`entra({ nonce })`, the SHA-256 in lowercase hex of its nonce):
  it asks Apple for the name and the email with that nonce and resolves with the
  authorization code, the identity token and the name when Apple gives it. It rejects with
  `cancelado` (sheet closed), `nonce_invalido` or `fallo` (with Apple's numeric error code, for Sentry); one sheet at a time (a new
  call replaces the open one, shown once the old one has closed, or after 0.5 s if the old one never answers). It
  logs nothing of the person, and Capacitor's logging is off on iOS
  (`ios.loggingBehavior: none`). It is the third plugin the bridge lets through by name. The WebView never
  loads Apple's sign-in (`appleid.apple.com/auth/…`), nor opens it in a new window. The app carries the Sign In with Apple entitlement
  (`docs/ios-apple-sign-in.md`).
- **The iOS app.** Capacitor 8 with Swift Package Manager, bundle `com.comebackgolf.app`,
  team `K3ZB78KK3A` with automatic signing, iOS 17.4 or later, iPhone only in portrait,
  «Comeback» under the icon
  and the brand icon and launch screen (light and dark). The Android hardening, in Swift:
  `CapacitorHttp`, `CapacitorCookies` and `WebView` replaced on the bridge by plugins that
  reject every call (and the first two off in the configuration); the bridge only listens
  to the main frame of the site, and only reaches `BarrasDelSistema`, `EntrarConApple`
  (Sign in with Apple, above) and the `Console` log by name (never a class name, from which Capacitor would build a core plugin over a
  blocking one, nor a Cordova call);
  Capacitor's cookie prompts (`window.prompt`, outside the bridge) answered with nothing; app-bound domains (the site and its API), which also let
  the service worker run; no backup of the app data; no App Transport Security exception;
  `BarrasDelSistema.ponTema` for the status bar; location and camera explained in English and Spanish.
  Google's sign-in opens in an authentication session that stops at the return the web page
  asked for and loads it in the WebView: no Universal Link, and no change in the web app or
  the API (`docs/ios-google-sign-in.md`). It needs the site's
  `apple-app-site-association` with the app as a web credentials app.
- The Swift rules of what the app accepts (`ios/App/ReglasNativas`), with their tests, and
  configuration tests for the iOS project.
- **Signed release bundles for Google Play.** `scripts/firmar-aab.sh` asks the upload key
  password without echo, builds `bundleRelease` signed with it and checks that the bundle
  carries the upload certificate. The build reads the signing values from the environment
  only: none means an unsigned build (the CI), some means a clear error.
- **The system bars follow the web app's theme.** A plugin, `BarrasDelSistema`, with one method
  (`ponTema`, `claro` or `oscuro`) paints the strips Capacitor leaves around a WebView older than
  140 and sets the colour of the status and navigation bar icons. Until the web app speaks, the
  window background is the brand one of the system theme, and so is the WebView's until the
  page paints. In dark mode two light strips showed. The theme is applied again after every
  configuration change (rotation, keyboard, font size) and on coming back to the app, because
  Capacitor's own SystemBars repaints the bars from the system theme then.
- Google sign-in inside the app: Google's page opens in a Custom Tab and its return
  comes back through a verified App Link, `/auth/google/app-callback`, the only address
  the app accepts from an Intent, and only while it is waiting for one (web ADR-014). No
  Capacitor plugin was added.
- The brand icon and launch screen (light and dark), the same as the installed web
  app, and a README presenting the app.
- The Android app: a Capacitor 8 shell that loads the published web app at `/start`,
  with «Comeback» under the icon, a local page when the first launch has no
  network, and the back button going back in the web app (and leaving it from the
  error page).
- Hardening from an independent security review: the native bridge limited to the
  main frame of the web app, the core HTTP, cookies and WebView plugins replaced by
  plugins that reject every call, their JavaScript interfaces removed, no backup or
  device transfer of app data, only the launcher activity exported, the FileProvider
  limited to the cache and the camera photos, and foreground location for the hole
  map.
- Configuration tests and Robolectric tests with a JaCoCo coverage gate, all of them
  mutation-checked; Prettier and ESLint.

- CI with the same gates as the web and API repositories: signed commits; secret
  scanning (TruffleHog, gitleaks with its self-test, and a guard against signing keys
  in the tree or the history); npm audit with its gate; the shared licence allow-list;
  Dependency Review; the Gradle dependency graph for Dependabot; outdated
  dependencies; Semgrep (OWASP Top 10, Java, JavaScript and MobSF rules); lint; tests
  with a coverage threshold; the debug and release builds with checks on the release
  manifest (debuggable, backup, cleartext); and the PR title check in its own workflow, which also fixes Dependabot
  titles before checking them.
- Supply-chain guards with their own tests: actions pinned by SHA with their version,
  the TruffleHog image aligned with its action, no `pull_request_target`, no persisted
  credentials, the Gradle wrapper validated before it runs, and no `npx` download.
- Dependabot for npm, Gradle, the licence tool and GitHub Actions, with a seven-day
  cooldown.
- Issue templates, the security policy and the branch protection documentation.

### Security
- The build tooling resolves fixed versions for the advisories Dependabot reported
  once the Gradle dependency graph reached GitHub (Netty, Bouncy Castle, Guava,
  Protobuf, jdom2, jose4j, commons-compress, commons-lang3 and org.json, through the
  Android Gradle Plugin, lint, its test platform and the unit tests): one rule in
  `android/versiones-corregidas.gradle` raises them in every configuration of every
  project except the app's own classpaths, and `comprobarVersionesCorregidas` fails
  in the CI if any of them resolves below its fixed version anywhere. None of them is
  in the APK. Gradle 8.14.3 → 8.14.4, with its checksum.

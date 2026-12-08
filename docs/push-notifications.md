# Push notifications and the icon number

**Date**: 5 December 2026 · **Status**: Proposed (built, not yet tried on a device; it stays Proposed until the
phone checks below pass)
**Related**: web `ADR-018`, API `ADR-063` and `docs/PUSH_NOTIFICATIONS.md`

## Context

The API sends push notifications to the store apps and keeps a number for the app icon.
The web app, inside the app, asks for the permission, hands the token to the API, keeps
the number current and opens the screen of a tapped notification. It needs the system
side of each: the plugin `AvisosDelMovil`, iOS 1.1 (build 2) and Android 1.2 (code 3).

## The contract (web ADR-018)

| Member                | iOS                                                                                                | Android                                                                                                                           |
| --------------------- | -------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------- |
| `estado()`            | `{permiso}` from the notification settings; never asks                                             | the same; before Android 13 the system grants it, so never `sin_preguntar`                                                        |
| `pide()`              | asks once; granted: APNs token in lowercase hex, `entorno`                                         | asks once (Android 13+); granted: FCM token, no `entorno`                                                                         |
| `ponNumero({numero})` | `setBadgeCount`, 0 to 99; 0 only resets the number (the notifications stay in Notification Center) | 0 removes every notification of the app (the launcher dot goes); 1 to 99 nothing; the silent message with badge `"0"` also clears |
| `abreAjustes()`       | the app's notification settings                                                                    | the app's notification settings (Android 7: the app's page)                                                                       |
| event `avisoTocado`   | `{ruta}` from `route` at the payload root                                                          | `{ruta}` from `data.route` (the `route` extra of the Intent)                                                                      |

`pide()` resolves `{permiso, token?, plataforma, entorno?}` and rejects with the code
`fallo` (APNs or FCM failed) or `tiempo` (no token in 20 s). A route is only taken when it
is a string that starts with one `/` (not `//`) and has no `\`; the web app checks it
again. A tap that opens the app
is kept until the web app listens (`retainUntilConsumed`), delivered on Capacitor's plugin
thread (after any `addListener` queued there). Nothing is logged, and Capacitor's own
logging is off on both platforms (`loggingBehavior: none`): its bridge would print every
call and the token on its way to the page.

### Decisions

- **Permission states.** `sin_preguntar` only while the system has never answered. On
  Android 13+, once it said no (also «ask later», which Android would let ask once more)
  it is `denegado`: the web app points to Settings and `pide()` never asks again.
  Provisional on iOS counts as granted. Granted but switched off in Settings is `denegado`: the whole app, or on Android 8+
  its channel «Avisos de Comeback Golf»; with the app open, the notification is only shown
  if «Avisos con la app abierta» is on.
- **iOS environment.** Xcode signs `aps-environment = development`; exporting for
  TestFlight or the App Store re-signs it `production` (Apple's own behaviour with
  automatic signing; a `production` value in the file would not match the development
  profile Xcode archives with). At run time the app reads the profile it carries: none
  (App Store, TestFlight) is `production`, an ad hoc one says `production`, a development
  one `sandbox`; the simulator is `sandbox` (`EntornoDeAPNs`).
- **iOS delegate.** The app's own `CentroDeAvisos` is the notification center's delegate,
  set in `didFinishLaunching` (Apple's requirement for the tap that opens a closed app);
  Capacitor's router is off (`ios.handleApplicationNotifications: false`). No Firebase.
- **Android.** Firebase Cloud Messaging only, from a pinned BoM, with automatic token
  creation off (no token until `pide`). With the app in the background Firebase shows
  the notification itself on the channel «Avisos de Comeback Golf» (`avisos`, high
  importance: a heads-up banner with sound, as on iOS), with the white monogram on Deep
  Forest. With the app open the app shows it on a second channel, «Avisos con la app
  abierta» (`avisos_app_abierta`, high importance with no sound and no vibration): the
  same banner, quiet, as iOS does (a notification marked silent would lose the banner).
  On Android 7 there are no channels, and a notification only peeks with sound or
  vibration: with the app open it only shows its icon in the status bar there.
  Android keeps the importance and sound a channel was created with: changing either
  after a release needs a new channel id. The channel names follow the phone's language,
  Spain first: Spanish by default (Catalan, Galician or Basque fall back to it), English
  in `values-en`. Android has no icon number but the notifications waiting, so the
  silent badge message with `data.badge` `"0"` removes the app's notifications from the
  tray (as `ponNumero(0)`); any other number does nothing.
- **Android without `google-services.json`** (the CI, a fresh clone): debug builds and the
  tests work and the plugin answers `denegado`, no token. A release APK or bundle stops
  (`assembleRelease`, `bundleRelease`), so one without push never reaches Play; only the
  CI builds its unsigned release past that, with `-PsinFirebase=true`.
- **Android taps and other apps.** The launcher activity is exported, so any app can
  open it with a `route` extra. That only opens a path of the site that the web app
  accepts (never a sign-in or single-use page). Replays from the recent apps and a
  recreated activity are ignored.
- **What a notification shows on a locked phone.** The bodies the API writes never
  carry codes, links or email addresses (API `PUSH_NOTIFICATIONS.md`): only what happened.
  Android: a notification the app shows itself (app open) is private, and the lock screen
  shows only «Tienes un aviso nuevo» («You have a new notification» in English); one shown
  by Firebase (app in the background) follows the phone's own setting (FCM's default
  visibility is private, so «hide sensitive content» hides its body). iOS: with previews
  hidden, iOS shows only «Notification»; a placeholder of our own
  (`hiddenPreviewsBodyPlaceholder`) needs a category the app registers and the API sends
  (`aps.category`): a follow-up for the API, not done.
- **Reading a tap safely (Android).** The route is read with `getStringExtra` inside a
  `try`: another app can send an extra of a class this app cannot unparcel, which would
  crash it. A route is at most 512 characters, with no control characters, on both
  platforms.
- **`onNewToken`.** Kept, empty, with a comment saying why: the web app asks for the token
  on every open, so nothing is stored or sent from there.
- **Merged manifest.** Firebase adds `FirebaseInstanceIdReceiver`, exported but guarded by
  `com.google.android.c2dm.permission.SEND` (only Google Play services hold it), and the
  permissions `WAKE_LOCK`, `ACCESS_NETWORK_STATE` and `c2dm.permission.RECEIVE`.

## Before releasing

1. **Apple:** the App ID `com.comebackgolf.app` with Push Notifications (automatic signing
   adds it the first time Xcode signs with the entitlement), and an APNs key (`.p8`,
   Keys in the developer account) for the API's `APNS_*` settings. The `.p8` never enters
   this repository.
2. **Firebase:** a project with the Android app `com.comebackgolf.app`; download its
   `google-services.json` into `android/app/` (ignored by git) before building the bundle
   for Play (`scripts/firmar-aab.sh` stops without it), and give the API a service
   account for FCM HTTP v1.
3. **Release order** (web ADR-018): the API, then the web app, then these app versions.
4. **Privacy declarations**, before the store review: Play Console's data safety (device
   or other identifiers: the FCM token and the Firebase installation ID, shared with
   Google to deliver notifications), App Store Connect's privacy label (device ID: the
   push token), and the web privacy policy naming Google (Firebase Cloud Messaging) and
   Apple (Apple Push Notification service) as the ones who deliver them.

## To try on a phone

- iOS: the prompt from the card in Activity; a notification with the app closed, in the
  background and open (banner, no sound); tapping each opens its screen, also from a
  closed app; the icon number and clearing it; Settings from Perfil; the `entorno` the
  API stores for a development build (`sandbox`) and a TestFlight one (`production`).
- Android 13+ and 12: the same, plus the dot on the launcher going away with the number at
  0 (and with the silent message `"0"`), the banner with the app open without sound, and
  the build of the bundle with `google-services.json`.

What the Mac tests and what only a phone shows: the rules of the iOS plugin, including
the tap kept until the plugin listens (`ToquesPendientes`) and the calls waiting for APNs
(`EsperaDelToken`: one registration, each call answered once, its own 20 s), run with
`swift test`; the system calls around them (the prompt, APNs, the badge, Settings) only on
an iPhone.

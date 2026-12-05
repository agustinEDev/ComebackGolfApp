# Push notifications and the icon number

**Date**: 5 December 2026 · **Status**: Proposed (built, not yet tried on a device)
**Related**: web `ADR-018`, API `ADR-063` and `docs/PUSH_NOTIFICATIONS.md`

## Context

The API sends push notifications to the store apps and keeps a number for the app icon.
The web app, inside the app, asks for the permission, hands the token to the API, keeps
the number current and opens the screen of a tapped notification. It needs the system
side of each: the plugin `AvisosDelMovil`, iOS 1.1 (build 2) and Android 1.2 (code 3).

## The contract (web ADR-018)

| Member                | iOS                                                        | Android                                                                                                                           |
| --------------------- | ---------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------- |
| `estado()`            | `{permiso}` from the notification settings; never asks     | the same; before Android 13 the system grants it, so never `sin_preguntar`                                                        |
| `pide()`              | asks once; granted: APNs token in lowercase hex, `entorno` | asks once (Android 13+); granted: FCM token, no `entorno`                                                                         |
| `ponNumero({numero})` | `setBadgeCount`, 0 to 99                                   | 0 removes every notification of the app (the launcher dot goes); 1 to 99 nothing; the silent message with badge `"0"` also clears |
| `abreAjustes()`       | the app's notification settings                            | the app's notification settings (Android 7: the app's page)                                                                       |
| event `avisoTocado`   | `{ruta}` from `route` at the payload root                  | `{ruta}` from `data.route` (the `route` extra of the Intent)                                                                      |

`pide()` resolves `{permiso, token?, plataforma, entorno?}` and rejects with the code
`fallo` (APNs or FCM failed) or `tiempo` (no token in 20 s). A route is only taken when it
is a string that starts with `/`; the web app checks it again. A tap that opens the app
is kept until the web app listens (`retainUntilConsumed`). Nothing is logged.

### Decisions

- **Permission states.** `sin_preguntar` only while the system has never answered. On
  Android 13+, once it said no (also «ask later», which Android would let ask once more)
  it is `denegado`: the web app points to Settings and `pide()` never asks again.
  Provisional on iOS counts as granted. Granted but switched off in Settings is `denegado`.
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
  Forest. Android keeps the importance a channel was created with: changing it after a
  release needs a new channel id. With the app open the app shows it on the same
  channel, silent. Android has no icon number but the notifications waiting, so the
  silent badge message with `data.badge` `"0"` removes the app's notifications from the
  tray (as `ponNumero(0)`); any other number does nothing.
- **Android without `google-services.json`** (the CI, a fresh clone): the build works and
  the plugin answers `denegado`, no token.
- **Android taps and other apps.** The launcher activity is exported, so any app can
  open it with a `route` extra. That only opens a path of the site that the web app
  accepts (never a sign-in or single-use page). Replays from the recent apps and a
  recreated activity are ignored.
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
   for Play, and give the API a service account for FCM HTTP v1. Without the file the
   bundle builds with no push: check the build log does not say
   «google-services.json not found».
3. **Release order** (web ADR-018): the API, then the web app, then these app versions.

## To try on a phone

- iOS: the prompt from the card in Activity; a notification with the app closed, in the
  background and open (banner, no sound); tapping each opens its screen, also from a
  closed app; the icon number and clearing it; Settings from Perfil; the `entorno` the
  API stores for a development build (`sandbox`) and a TestFlight one (`production`).
- Android 13+ and 12: the same, plus the dot on the launcher going away with the number at
  0, and the build of the bundle with `google-services.json`.

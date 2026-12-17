# Shares and invite links in the app

From 1.3 the app opens two pages of the site itself: a share (`/c/<ref>`, API ADR-068) and an
invite link (`/i/<token>`, API ADR-066). Tapping one in WhatsApp, Mail or Notes opens the app
on that page, also when the app was closed. Everything else of the site stays in the browser
(web ADR-020).

## How a link reaches the page

The app never loads the link. Native code checks it and hands its **route** to the web app as
the route of a tapped notification: the event `avisoTocado` of the `AvisosDelMovil` plugin,
kept until the web app listens (cold start). The web app already follows it, after its own
check (`rutaDeUnAviso`), with a client-side navigation.

The check is the same on both platforms (`EnlaceDeLaWeb`, in `ReglasNativas` on iOS and in
the app package on Android):

- `https` only, no user, no port, the host written exactly as the site's;
- the path is `/c/` or `/i/` and a token: 1 to 128 base64url letters or dots, not starting
  with a dot (no `.` nor `..`), no `%`-escapes, no more segments;
- the query and the fragment are dropped; the route is rebuilt from what was checked.

Any app or page can open one of these links: at worst, a public page of Comeback Golf opens.

## iOS

- `App.entitlements`: `applinks:www.comebackgolf.com` and `applinks:app.comebackgolf.com`,
  next to `webcredentials:www.comebackgolf.com` (Google's return). The paths are in each
  host's apple-app-site-association (`/c/*` and `/i/*` only), so the web's own sign-in
  returns stay in Safari.
- `app.comebackgolf.com` exists because iOS does not open the app from a link to the same
  domain as the page: «Abrir en la app» on the web points there. Without the app, that host
  (a Cloudflare Worker, web `cloudflare/open-in-app-worker`) sends iOS to the App Store.
- `AvisosDelMovilPlugin` listens to Capacitor's scene notifications,
  `capacitorSceneOpenUniversalLink` and `capacitorSceneOpenURL` (the Smart App Banner's
  «Abrir» arrives as an `https` URL). The Capacitor 8 names carry the same links again and
  are not heard. A link that opened a closed app is posted once the plugins are loaded.
- `WKAppBoundDomains` does not change: the link reaches the system, not the WebView.
- No URL scheme of its own.

## Android

- One more verified App Link on `MainActivity`: `https://www.comebackgolf.com` with the
  prefixes `/c/` and `/i/`, checked against the same `assetlinks.json` as the sign-in
  returns.
- **Not** `app.comebackgolf.com`: it serves no `assetlinks.json`, and on Android 11 and older
  one unverified host leaves every App Link of the app unverified, the sign-in returns
  included. The web's Android button uses an `intent:` of www instead.
- `onNewIntent` takes a tapped notification first, then a link, then the sign-in returns.
  A link replayed from the recent apps, or the starting Intent of a recreated activity, is
  not followed again.
- `asset_statements` names the site back, so Chrome can answer the web's
  `getInstalledRelatedApps` (its manifest lists the app in `related_applications`).

## Checks

- Swift: `cd ios/App/ReglasNativas && swift test` (`EnlaceDeLaWebTests`).
- Robolectric: `EnlaceDeLaWebTest` (cold start, app open, foreign links, recents, recreation).
- Configuration tests: the entitlements, the filter, the order in `onNewIntent`, the
  observed notifications and the `asset_statements`.

## On a device

- iOS reads the apple-app-site-association through Apple's CDN when the app is installed or
  updated: check
  `https://app-site-association.cdn-apple.com/a/v1/www.comebackgolf.com` (and
  `app.comebackgolf.com`) before testing; reinstall the build if it was installed before.
- Android: `adb shell pm get-app-links com.comebackgolf.app` shows `www.comebackgolf.com`
  verified; a build signed with a key not listed in `assetlinks.json` (a local debug build)
  is not verified, and the link can be approved by hand in the app's settings («Abrir enlaces
  compatibles»).

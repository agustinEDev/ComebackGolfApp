# Shares and invite links in the app

From 1.3 the app opens two pages of the site itself: a share (`/c/<ref>`, API ADR-068) and an
invite link (`/i/<token>`, API ADR-066). Tapping one in WhatsApp, Mail or Notes opens the app
on that page, also when the app was closed. Everything else of the site stays in the browser
(web ADR-021).

## How a link reaches the page

The app never loads the link. Native code checks it and hands its **route** to the web app as
the route of a tapped notification: the event `avisoTocado` of the `AvisosDelMovil` plugin,
kept until the web app listens (cold start). The web app already follows it, after its own
check (`rutaDeUnAviso`), with a client-side navigation.

The check is the same on both platforms (`EnlaceDeLaWeb`, in `ReglasNativas` on iOS and in
the app package on Android), on top of each platform's check of the site (`Sitio.esSuya` on
iOS, `VueltaAlSitio.sitioHttps` on Android):

- `https` only, no user and **no port, not even `:443`** (a site with a port, a development
  server, takes no links);
- the site's host, or on iOS also `app.comebackgolf.com`, **in any case** (hosts have none);
- the path is `/c/<ref>` or `/i/<token>` with the **exact shape of its page, as on the web
  and the Worker**: a share's reference is 32 base64url characters (`CompartidoToken.js`), an
  invite link's token is 22, a dot and 22 (`InviteLinkToken.js`). A configuration test
  compares them with the web when its repository sits next to this one;
- **one trailing slash**, the query and the fragment are dropped; the route is rebuilt from
  what was checked.

A claimed link the rule refuses **leaves the app where it is** (DECISIÓN, 17 Dec 2026): sending
it to the browser could loop with the Universal Link or App Link.

Any app or page can open one of these links: at worst, a public page of Comeback Golf opens.

## Publication order (a requirement)

1. Release of the web with the `applinks` of its apple-app-site-association (web ADR-021),
   and the Worker of `app.comebackgolf.com` deployed (web `cloudflare/open-in-app-worker`).
2. Apple's CDN serves both:
   `https://app-site-association.cdn-apple.com/a/v1/www.comebackgolf.com` and
   `https://app-site-association.cdn-apple.com/a/v1/app.comebackgolf.com`, each with
   `/c/*` and `/i/*`.
3. Only then, app 1.3 goes to review. The web's «Abrir en la app» stays off on each
   platform until 1.3 is approved there (`ABRIR_EN_LA_APP`).

All three are done for iOS: 1.3 is on the App Store (18 December 2026) and «Abrir en la
app» is on for iOS. On Android it stays off until the app is on Google Play.

## iOS

- `App.entitlements`: `applinks:www.comebackgolf.com` and `applinks:app.comebackgolf.com`,
  next to `webcredentials:www.comebackgolf.com` (Google's return). The paths are in each
  host's apple-app-site-association (`/c/*` and `/i/*` only), so the web's own sign-in
  returns stay in Safari.
- `app.comebackgolf.com` exists because iOS does not open the app from a link to the same
  domain as the page: «Abrir en la app» on the web points there. Without the app, that host
  (a Cloudflare Worker, web `cloudflare/open-in-app-worker`) sends iOS to the App Store.
- `SceneDelegate` tells Capacitor's scene proxy about the scene before the window shows:
  the proxy keeps the link that opened a closed app until the first `viewDidAppear`, once
  the plugins are loaded.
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
- `onNewIntent` takes a tapped notification first, then a link, then the sign-in returns. A
  link is never a tap: a VIEW with an address never has its `route` extra read (the link
  wins, also over Chrome's extras).
  A link replayed from the recent apps, or the starting Intent of a recreated activity, is
  not followed again. A link the web app has not taken yet is kept in the saved state and
  handed over once more after a recreation; once the web app listens (Capacitor has then
  handed over all it kept), it is dropped.
- The authority must be the site's host alone: `getPort()` reads -1 for an empty or
  overflowing port, so it is not trusted.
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

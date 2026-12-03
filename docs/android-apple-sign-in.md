# Sign in with Apple on Android

**Date**: 3 December 2026 · **Status**: Proposed (built, not yet tried on a device)
**Related**: web `ADR-014` (sign-in inside the app), `ADR-016` (Sign in with Apple), API `ADR-060`

## Context

Android has no system sheet for Apple. The web app, inside the Android app, signs in
with Apple through Apple's web page, as in a browser: it does
`location.href = https://appleid.apple.com/auth/authorize?…` with
`redirect_uri = https://api.<site>/api/v1/auth/apple/app-callback`,
`response_mode=form_post` and a `state` marked `.app` (`login|link:<32 hex>.app`). That
page must not run in the WebView, and its return must come back to the app, as Google's
does.

## Decision

The same path as Google's, with no change in the web app:

1. **The page opens in a Custom Tab.** `AppleEnPestanaPlugin` (no methods; JavaScript
   can call nothing on it) takes the navigation in `shouldOverrideLoad`, notes the trip
   with its `state` (`SalidaAApple`, ten minutes, its own note apart from Google's) and
   opens it in a Custom Tab of a browser named by package (`PestanaDelNavegador`,
   shared with Google). With no browser that shows Custom Tabs, it opens the system
   browser itself.
2. **Never in the WebView.** Every address of Apple's sign-in (`/auth` and anything
   under it on `appleid.apple.com`, however the host or the path is written) is taken
   by the plugin and never handed back to Capacitor. Only the authorization written as
   the web writes it (`https`, exact authority, `/auth/authorize`) opens; any other form
   is refused and nothing opens. Apple's account pages are left to Capacitor (browser).
3. **Apple answers the API** (`form_post`); the API seals the code in a ticket and
   answers `303` to `https://www.comebackgolf.com/auth/apple/app-callback?ticket=…&state=…`
   (or `?error=user_cancelled_authorize|generic&state=…`).
4. **The return comes back by a verified App Link**: its own intent filter, exact path
   `/auth/apple/app-callback`, `autoVerify`, verified against the same
   `assetlinks.json` (it covers every path of the site). The web's
   `/auth/apple/callback` is not claimed.
5. **`VueltaDeApple` checks the Intent** (`MainActivity.onNewIntent`): the site, the path
   and the scheme as Google's (`VueltaAlSitio`), and then a query of **only** `ticket`
   (`[A-Za-z0-9._-]`, up to 2100), `state` (`(login|link):<32 hex>.app`) and `error`
   (`[a-z_]`, up to 64), each once, exactly one of `ticket` and `error`. The address is
   rebuilt from those values and loaded in the WebView only if its `state` is the one
   of the trip in flight (`SalidaAApple.gasta`), once. A replay from the recent apps is
   ignored.
6. **The page** `/auth/apple/app-callback` (web `AppleCallback.jsx`) checks the `state`
   against `localStorage` and posts the ticket with its raw nonce to the API.

If Chrome does not hand the 303 to the app (the tab shows the return page itself),
the web page sees a `.app` state it does not own and shows «Back to the app», an
`intent:` link to `com.comebackgolf.app` with `ticket`, `error` and `state`: the same
App Link, through the same checks.

## What the owner tests on a physical Android phone

Install a debug build on the phone (`cd android && ./gradlew installDebug`, no emulator)
with a web and an API that have Apple enabled, then:

- **Sign in with Apple** for the first time: the tab opens over the app, Apple asks for
  name and email, the tab closes by itself and the app is signed in with the name;
- again (no name: Apple sends it only once), and **link** Apple from the profile;
- **cancel** on Apple's page: back in the app with «you cancelled», and the button
  works again; close the tab with the X: the button works again;
- **«Hide my email»**;
- whether the App Link opens the app **directly** after Apple's «Continue», or the
  tab shows «Back to the app» first (both must end signed in);
- **kill the app** while on Apple's page (Developer options › «Don't keep
  activities»): the return must still sign in;
- with **Firefox or Samsung Internet** as default browser, and with Chrome disabled;
- `adb shell pm get-app-links com.comebackgolf.app`: `www.comebackgolf.com` verified;
- Google's sign-in still works as before.

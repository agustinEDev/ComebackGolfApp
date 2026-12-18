# Sign in with Apple on Android

**Date**: 3 December 2026 · **Status**: Accepted (in use since Android 1.1, `versionCode` 2, in closed testing on Google Play)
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
   shared with Google). With no browser that shows Custom Tabs, it opens the **default
   browser**, as Google's now does too: the one Android answers for a page of any
   https site (the manifest declares that query), addressed to it by package, on every
   Android version. Never Android's chooser (with no default browser set, Android
   answers with it, package `android`), which could offer another app that claims
   Apple's address. If nothing opens (no default browser set, none at all, or one
   Android will not start),
   the note of the trip is forgotten and the page is told it is back (the `focus` event,
   as on iOS), so its button works again; it is never handed to Capacitor.
2. **Kept out of the WebView.** Every navigation to Apple's sign-in that Android
   reports (`/auth` and anything under it on `appleid.apple.com`, however the host or
   the path is written) is taken by the plugin and never handed back to Capacitor.
   Only the authorization written as the web writes it (`https`, exact authority,
   `/auth/authorize`) opens; any other form is refused and nothing opens. Apple's
   account pages are left to Capacitor (browser). Form posts are not reported (see the
   limits below).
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
   (`[a-z_]`, up to 64), each once, exactly one of `ticket` and `error`, and always a
   `state` but in one case (below). The address is rebuilt from those values and
   loaded in the WebView only if its `state` is the one of the trip in flight
   (`SalidaAApple.dejaPasar`, which spends it), once. A replay from the recent apps is
   ignored.
   - **`error=generic` with no `state`**, the only return the API writes without one
     (it could not read or check the state Apple posted), is loaded while any Apple trip is awaited, **without
     spending it** (`SalidaAApple.dejaPasar`): the page shows its generic error instead
     of the app staying silent. Any app can send that Intent, so it must not use up the
     wait: a forged one only shows an error page, and the real return (with its ticket
     and `state`) still gets in afterwards. Without an awaited trip it is ignored like
     any other, and so is any other return with no `state`.
6. **The page** `/auth/apple/app-callback` (web `AppleCallback.jsx`) checks the `state`
   against `localStorage` and posts the ticket with its raw nonce to the API.

If Chrome does not hand the 303 to the app (the tab shows the return page itself),
the web page sees a `.app` state it does not own and shows «Back to the app», an
`intent:` link to `com.comebackgolf.app` with `ticket`, `error` and `state`: the same
App Link, through the same checks.

## Before releasing this build

- **The API and the web with Apple must be released first**: this build sends the
  user to Apple with the web's button, and Apple answers the API.
- The API derives the app's return (`/api/v1/auth/apple/app-callback`) from
  `APPLE_REDIRECT_URI`. Apple only accepts a return registered on the **Services ID**:
  check in the Apple Developer portal (Identifiers › the Services ID › Sign In with
  Apple › Configure › Return URLs) that `…/api/v1/auth/apple/app-callback` is there for
  both API hosts. It was registered on 2 December 2026.

## Known limits

- **Form posts are not seen.** Android reports no POST navigation to
  `shouldOverrideLoad`, so the app cannot take a form posted to Apple from the WebView.
  The web app never posts there, and the site's Content-Security-Policy
  (`form-action 'self'`) keeps its pages from doing it.
- **No frame information.** `shouldOverrideLoad` gets only the address, not whether
  the navigation is of the main frame or of an iframe: a frame navigating to Apple's
  (or Google's) authorization would also open the tab and note a trip. What prevents
  it is the site: its Content-Security-Policy in production has no `frame-src`, so
  frames fall back to `child-src 'self' blob:` (checked on 3 December 2026 with
  `curl -sI https://www.comebackgolf.com/ | grep -i content-security-policy`): no
  frame of another origin can load, and the web app embeds no third-party frame (no
  `<iframe>` in its sources). If the site ever embeds one, this limit comes back.
- **No default browser and no Custom Tabs**: nothing opens (the button works again).
  The person has to set a default browser, or install one that shows Custom Tabs.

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
- **activity recreated** while on Apple's page (Developer options › «Don't keep
  activities»): the return must still sign in;
- **process death** while on Apple's page: with the tab open, run
  `adb shell am kill com.comebackgolf.app` (it only kills a process in the
  background), check that it is gone (`adb shell pidof com.comebackgolf.app` prints
  nothing), then finish on Apple's page: the app starts again with the return and must
  sign in;
- with **no default browser** and no browser that shows Custom Tabs (Chrome disabled,
  Settings › Apps › Default apps › Browser app › none, if the phone allows it): the
  button does nothing and works again;
- with **Firefox or Samsung Internet** as default browser, and with Chrome disabled;
- `adb shell pm get-app-links com.comebackgolf.app`: `www.comebackgolf.com` verified;
- Google's sign-in still works as before.

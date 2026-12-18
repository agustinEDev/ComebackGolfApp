# Google sign-in on iOS

**Date**: 2 December 2026 · **Status**: Proposed (built, not yet tried on a device)
**Related**: web `ADR-014` (Google sign-in inside the store apps), API `ADR-058`

## Context

Google refuses OAuth inside a WebView, as on Android. Capacitor sends any other site
to Safari, where the return lands without the `state` nonce or the PKCE verifier,
which stayed in the WebView. Android solves it with a Custom Tab and a verified App
Link on the app's own address, `/auth/google/app-callback`.

## Decision

**Google opens in an authentication session (`ASWebAuthenticationSession`) that
stops at an https return address, and the app loads that return in its WebView.**

- `GoogleEnPestanaPlugin` (the Android name, and like it with no method JavaScript
  can call) recognises Google's sign-in (`https://accounts.google.com/o/oauth2/…`)
  when the WebView is about to load it, and opens it in a session instead.
- The session stops at the `redirect_uri` the web page itself put in Google's
  address, if it is one of the site's two return addresses: the web's
  `/auth/google/callback` or the app's `/auth/google/app-callback`. Anything else
  is left to Capacitor (Safari), as any other site.
- The address the session hands back is checked (https, the site's host, that exact
  path, a query only of what Google writes, the same `state` as the trip, within ten
  minutes, at most 4096 characters) and rebuilt before the WebView loads it. From
  there it is the web app's own flow.
- On iOS the web page still asks Google for its own return address (it only uses
  the app's one on Android), and keeps the nonce and the verifier in
  `sessionStorage`. Both work here: the session is a sheet over the app, the
  WebView stays alive under it, and the exchange is the web's ordinary one. **No
  change is needed in the web app or the API.**
- If the user cancels, the page that sent them to Google is still there with its
  button disabled until it sees the page again (`useVueltaSinEntrar`); the app
  dispatches a `focus` event on it, which the web already listens to.

### Why not Universal Links, as ADR-014 planned

A Universal Link on an address of the site hands it to the app **system-wide**:
claiming the web's `/auth/google/callback` would break the sign-in of whoever uses
Safari on an iPhone with the app, the same trap Android showed. Claiming only the
app's address would need the web to use it on iOS too, plus the «Volver a la app»
fallback for when iOS keeps the return in Safari.

An authentication session only sees **its own** navigations, so it can stop at the
web's address without taking anyone else's returns. It needs no link
verification at navigation time, no fallback page and no pending-return
bookkeeping: the return can only come from the session the app opened. It needs
an `https` callback, which iOS supports since **17.4**: that is the app's deployment
target (owner decision, 2 December 2026), so there is no Safari fallback for older
systems.

## Requirements outside this repository

1. `https://www.comebackgolf.com/.well-known/apple-app-site-association`, served as
   JSON (`Content-Type: application/json`, no redirect) with the app as a web
   credentials app. The web app serves it (checked on 18 December 2026):

   ```json
   {
     "webcredentials": {
       "apps": ["K3ZB78KK3A.com.comebackgolf.app"]
     }
   }
   ```

   Its `applinks` section (app 1.3) claims only `/c/*` and `/i/*`, so the web's own
   `/auth/google/callback` stays in Safari ([app-links.md](app-links.md)).

2. The Associated Domains capability on the App ID, which automatic signing adds
   from `App.entitlements` the first time Xcode signs with the team.

## Known limits

- **The app needs iOS 17.4 or later**, above Capacitor 8's minimum (iOS 15): older
  iPhones cannot install it.
- **Privacy:** the session is not ephemeral (`prefersEphemeralWebBrowserSession =
false`), so it shares Safari's cookies: a user already signed in to Google in Safari
  only picks the account, as with a Custom Tab on Android, and Google sees the same
  browser session. Because of that sharing, iOS asks every time «"Comeback" quiere usar
  "comebackgolf.com" para iniciar sesión» (in English, «wants to use comebackgolf.com to
  sign in»): that alert comes from the system and cannot be removed without making the
  session ephemeral.
- Only a main-frame navigation started by the main frame of the site opens the session,
  and only for Google's two authorization paths (`/o/oauth2/v2/auth`, `/o/oauth2/auth`)
  as written. Once it is Google's sign-in, the WebView never loads it: if the session
  cannot start, the page is told (a `focus` event) instead of sending Google to Safari.
- The web credentials domain also lets iOS offer the passwords saved for
  www.comebackgolf.com in the app's sign-in form (Password AutoFill).
- Not tried on a device yet: no simulator runtime is installed and the app is not
  signed. To try before the first TestFlight build: sign-in, cancel and retry,
  linking Google from the profile, and two-step verification.

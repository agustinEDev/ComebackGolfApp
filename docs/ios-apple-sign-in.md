# Sign in with Apple on iOS

**Date**: 3 December 2026 · **Status**: Proposed (built, not yet tried on a device)
**Related**: web `ADR-016` (Sign in with Apple), API `ADR-060`

## Context

The web app, the PWA and the Android app sign in with Apple through Apple's web page
(`appleid.apple.com`, `form_post` to the API). Inside the iOS app that page would leave
the WebView: Capacitor sends any other site to Safari, and the return would land there.
iOS has its own sheet for it, which App Review also expects in an iPhone app.

## Decision

**The iOS app signs in with Apple through the system sheet, by a plugin the web app
calls: `EntrarConApple`.** The web app only shows the Apple button inside the iOS app
when the plugin is there (`comoEntrarConApple()` in the web's `appleSignIn.js`).

### The contract

```js
const respuesta = await Capacitor.Plugins.EntrarConApple.entra({
  nonce: sha256Hex(rawNonce), // 64 lowercase hexadecimal characters
});
// { authorizationCode, identityToken, givenName?, familyName? }
```

- The sheet asks for the **name and the email** (`requestedScopes = [.fullName, .email]`)
  and puts the given hash in the request **as it is** (`request.nonce`): Apple signs it
  into the `id_token`, and the API checks it against the raw nonce, which never leaves
  the web app.
- It resolves with the authorization code and the identity token as text, and
  `givenName` / `familyName` only when Apple gives them (the first time, and only what
  the person did not delete), trimmed.
- It rejects with a fixed message and one of these codes (`error.code`):

  | Code             | When                                                                                          |
  | ---------------- | --------------------------------------------------------------------------------------------- |
  | `cancelado`      | The person closed the sheet (`ASAuthorizationError.canceled`, 1001)                           |
  | `nonce_invalido` | The nonce is not 64 lowercase hexadecimal characters: no sheet is shown                       |
  | `fallo`          | Anything else: Apple failed, no window, no code or token, or a sheet replaced by a newer call |

  The web app treats `cancelado` as no error (`esCancelacionDeApple`) and the rest as a
  generic failure. A rejection caused by an Apple error also carries its numeric code
  in `error.data` (`{ codigo: 1000 }`, `ASAuthorizationError`), so the web can send it
  to Sentry; nothing of the person goes with it.

- **Why the identity token too**: the web app sends it with the code to
  `POST /api/v1/auth/apple/native`. The API checks the nonce on the `id_token` it gets
  by exchanging the code; if that token carries no nonce (Apple documents the nonce for
  the token the sheet returns, not for the exchanged one), the API checks it on this one
  instead, after verifying its signature, issuer, audience (the bundle id) and expiry.
- **One sheet at a time** (`ReglasNativas/UnaHojaALaVez.swift`): a new call while a
  sheet is open **replaces** it. The old sheet is cancelled and its call fails with
  `fallo`; its late answer is dropped. Refusing the new call instead could leave the
  page stuck: the web keeps its button disabled while a call is pending, so a second
  call only comes from a page that no longer waits for the first (remounted or
  reloaded). The new sheet is not shown in the same turn as the cancel: it waits until
  the old one answers it, or half a second if it never does. Each call is answered once;
  an answer from a sheet that is not the open one is dropped. Every answer is handled on
  the main thread.
- **A sheet is never closed behind the person's back**, not even when the app goes to
  the background and comes back: they may be fetching a code in another app. A sheet
  that never answers is replaced by the next call.
- **Nothing is logged**: no code, token, name or Apple error reaches the console. The
  plugin logs nothing, and Capacitor's own logging is off on iOS
  (`"ios": { "loggingBehavior": "none" }` in `capacitor.config.json`): in Debug it would
  print every result sent to the page («TO JS») and the bridge script would log the
  calls. The web's own `console` messages no longer reach Xcode's console either; Safari's
  Web Inspector still shows them. Android is untouched (no Android plugin returns
  anything of the person).
- The sheet hangs from the WebView's window (or the scene's key window). With no window,
  the call fails with `fallo` and no sheet is shown.
- `EntrarConApple` is in the bridge allowlist (`PuertaDelPuente.permitidos`), next to
  `AvisosDelMovil`, `BarrasDelSistema`, `CompartirDelMovil` and `Console`; its class name
  (`EntrarConApplePlugin`) is not.

The rules (nonce, error mapping, response) live in `ReglasNativas/EntradaConApple.swift`
and run with `swift test` on the Mac.

### Apple's sign-in never loads in the WebView

The same plugin cancels any navigation of the WebView to Apple's sign-in, `/auth` and
anything under it on `appleid.apple.com`, in any frame, so Capacitor never sends it to
Safari. When it was the page itself going there (the main frame, or a new window; not
an iframe), the page is told it is back (a `focus` event, as Google's plugin does; the
script is `AvisoALaPagina.deQueVolvio` in the Swift rules). A `window.open` to it is
refused too, and the page told the same way (`SinVentanasDeApple`, the UI delegate in
front of `SinPreguntasDeCapacitor` and Capacitor's; any other new window goes on as
before). Any other page of `appleid.apple.com` (the
account pages, such as `/account/manage`) keeps Capacitor's default: Safari. The web app never goes there inside the
iOS app; this is defence in depth. Google's sign-in is not
affected: it runs in an `ASWebAuthenticationSession`, outside the WebView
([ios-google-sign-in.md](ios-google-sign-in.md)).

### The entitlement

`App.entitlements` carries `com.apple.developer.applesignin = [Default]`. Automatic
signing adds the Sign In with Apple capability to the App ID `com.comebackgolf.app` the
first time Xcode signs with the team and provisioning updates allowed.

## What the owner does

1. **Apple Developer portal** (if Xcode does not do it): Certificates, Identifiers &
   Profiles › Identifiers › `com.comebackgolf.app` › tick **Sign In with Apple**
   (enable as a primary App ID) › Save. A profile made before that is no longer valid;
   automatic signing makes a new one.
2. **Xcode**, once: open `ios/App/App.xcodeproj`, target App › Signing & Capabilities.
   «Sign In with Apple» already shows (it comes from `App.entitlements`). If Xcode
   reports the profile does not include it, press «Try Again» or build once with
   `-allowProvisioningUpdates`.
3. **Account deletion and unlinking** must revoke the grant with the client it was
   made for: a link made in the iOS app was made with the bundle id
   (`com.comebackgolf.app`), not the Services ID, so `POST https://appleid.apple.com/auth/revoke`
   must use that `client_id` (and its client secret). The API already stores `client_id`
   per link; this is the reminder to use it.
4. **The API** must accept the native flow: `POST /api/v1/auth/apple/native`, with
   `client_id` and `aud` = the bundle id `com.comebackgolf.app` (`APPLE_BUNDLE_ID`).
   When it checks the nonce on the identity token the plugin returns (because the
   exchanged one has none), it must also require: a valid signature and issuer, the same
   `aud` (the bundle id), the same `sub` as the exchanged token, and a recent `iat`.
   And **the web** released with `appleSignIn.js` (it already calls this plugin).

## Trying it on the iPhone

```bash
cd ios/App
xcodebuild -project App.xcodeproj -scheme App -configuration Debug \
  -destination 'generic/platform=iOS' -derivedDataPath /Volumes/Datos/Xcode-DerivedData \
  -allowProvisioningUpdates build
xcrun devicectl list devices
xcrun devicectl device install app --device <id> \
  /Volumes/Datos/Xcode-DerivedData/Build/Products/Debug-iphoneos/App.app
```

What to try:

- sign in for the first time (the name reaches the profile), and again (no name: Apple
  only sends it once);
- close the sheet (no error message);
- «Hide my email» (the relay address), and an account already registered with that
  email (auto-link);
- an iPhone with **no Apple Account** signed in: close the system's prompt to sign in
  (it may come back as error 1000, `unknown`, which stays `fallo`: the web shows its
  generic error);
- **double tap** the button: one sheet, and the button usable afterward;
- **replace a sheet**: with a sheet open, reload the page (or reopen the app screen) and
  tap Apple again: the new sheet must appear, both when the old one answers the cancel and
  when it doesn't (after about half a second). **Release blocker**: replacement can only be
  tested on a device; if it leaves no sheet, two sheets or a dead button, the app is not
  released;
- send the app to the **background** with the sheet open (fetch a code in another app)
  and come back: the sheet must still be there and work;
- on the first test, check in the API whether the **exchanged `id_token` carries the
  nonce**; if not, the API checks it on the identity token the plugin returns. To
  see the first-time sheet again: Settings › your name › Sign-In & Security › Sign in with
  Apple › Comeback Golf › Stop using Apple ID.

## Known limits

- Not tried on a device yet: no simulator runtime is installed.
- An iPhone with no Apple Account signed in shows the system's own prompt to sign in;
  closing it may arrive as error 1000 (`unknown`), which stays `fallo` on purpose
  (conservative: 1000 is also a real failure), so the web shows its generic error.
- After changing `capacitor.config.json`, run `npx cap sync ios`: the iOS project reads
  its own copy (`ios/App/App/capacitor.config.json`, not in the repository).

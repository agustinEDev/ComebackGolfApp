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

  | Code             | When                                                                     |
  | ---------------- | ------------------------------------------------------------------------ |
  | `cancelado`      | The person closed the sheet (`ASAuthorizationError.canceled`, 1001)      |
  | `ocupado`        | Another sheet is still open: one call at a time                          |
  | `nonce_invalido` | The nonce is not 64 lowercase hexadecimal characters: no sheet is shown  |
  | `fallo`          | Anything else: Apple failed, no window, no code or token in the response |

  The web app treats `cancelado` as no error (`esCancelacionDeApple`) and the rest as a
  generic failure.

- **Nothing is logged**: no code, token, name or Apple error reaches the console.
- The sheet hangs from the WebView's window.
- `EntrarConApple` is in the bridge allowlist (`PuertaDelPuente.permitidos`), next to
  `BarrasDelSistema` and `Console`; its class name (`EntrarConApplePlugin`) is not.

The rules (nonce, error mapping, response) live in `ReglasNativas/EntradaConApple.swift`
and run with `swift test` on the Mac.

### appleid.apple.com never loads in the WebView

The same plugin cancels any navigation of the WebView to `appleid.apple.com` (or a
subdomain of it), in any frame, so Capacitor never sends it to Safari. The web app never
goes there inside the iOS app; this is defence in depth. Google's sign-in is not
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
3. **The API** must accept the native flow: `POST /api/v1/auth/apple/native`, with
   `client_id` and `aud` = the bundle id `com.comebackgolf.app` (`APPLE_BUNDLE_ID`).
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

What to try: sign in for the first time (the name reaches the profile), sign in again
(no name: Apple only sends it once), close the sheet (no error message), «Hide my email»
(the relay address), and an account already registered with that email (auto-link). To
see the first-time sheet again: Settings › your name › Sign-In & Security › Sign in with
Apple › Comeback Golf › Stop using Apple ID.

## Known limits

- Not tried on a device yet: no simulator runtime is installed.
- An iPhone with no Apple Account signed in shows the system's own prompt to sign in;
  closing it may arrive as a failure other than `cancelado`, so the web shows its generic
  error.

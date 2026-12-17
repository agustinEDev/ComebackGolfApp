# Roadmap

1. **Android on Google Play.** Capacitor shell loading the published web app, closed
   test with 12 testers for 14 days, then production.
2. **Google sign-in in the app.** Google blocks OAuth inside a WebView: sign-in opens in
   a Custom Tab and returns to the app through an App Link on an address of its own
   (built here, in the web app and in the API). Still to do: release the web app and the
   API, add the address in the Google Cloud console, and publish `assetlinks.json` with
   the fingerprint of the signing key.
3. **iOS on the App Store.** Sign in with Apple, and native features beyond the web app
   (push notifications and the badge on the icon, built in iOS 1.1 and Android 1.2;
   sharing).
4. **App Links and Universal Links.** Shares (`/c/`) and invite links (`/i/`) open in the
   app (1.3, [docs/app-links.md](docs/app-links.md)). Still to do: the links in the emails.

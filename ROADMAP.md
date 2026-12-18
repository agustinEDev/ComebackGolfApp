# Roadmap

## Done

1. **iOS on the App Store** (1.0, 3 December 2026): the Capacitor shell loading the
   published web app. Google's sign-in runs in an authentication session
   ([docs/ios-google-sign-in.md](docs/ios-google-sign-in.md)), and Sign in with Apple
   through the system sheet ([docs/ios-apple-sign-in.md](docs/ios-apple-sign-in.md)).
2. **Google sign-in in the Android app.** Google blocks OAuth inside a WebView: sign-in
   opens in a Custom Tab and returns to the app through an App Link on an address of its
   own; the site publishes the `assetlinks.json` that verifies it.
3. **Sign in with Apple on Android** (1.1): Apple's page in a Custom Tab, back by App Link
   ([docs/android-apple-sign-in.md](docs/android-apple-sign-in.md)).
4. **Push notifications and the icon number** (1.2): APNs on iOS, Firebase Cloud Messaging
   on Android ([docs/push-notifications.md](docs/push-notifications.md)).
5. **Shares and invite links open the app, and the native share sheet** (1.3, on the App
   Store since 18 December 2026): `/c/` and `/i/` as Universal Links and App Links
   ([docs/app-links.md](docs/app-links.md)), the `CompartirDelMovil` plugin, and R8 in the
   Android release build.

## Next

1. **Android on Google Play.** The app is in closed testing; 1.3 is signed and goes up once
   the app is approved for production.
2. **«Abrir en la app» on Android.** The web's button stays off on Android until the app
   is on Google Play (web `ABRIR_EN_LA_APP`; on iOS it is on).
3. **Open Android issues:** keep a tapped notification when Android recreates
   the activity (#37), and narrow the FileProvider paths to what the app shares (#39).
4. **The links in the emails** open the app too.

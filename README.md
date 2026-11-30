# Comeback Golf — native apps

The Android (Google Play) and iOS (App Store) apps of [Comeback Golf](https://www.comebackgolf.com).

The apps are a [Capacitor](https://capacitorjs.com) shell that loads the
published web app (`https://www.comebackgolf.com`). The web app lives in
[ComebackGolfWeb](https://github.com/agustinEDev/ComebackGolfWeb) and the API in
[ComebackGolfApi](https://github.com/agustinEDev/ComebackGolfApi): every web
release reaches the apps without a store update. This repository only holds what
is native: the Capacitor configuration, the Android and iOS projects, icons,
splash screens and native plugins.

## Branches

GitFlow: `main` is what is published in the stores, `develop` is the integration
branch, and every change arrives through a pull request.

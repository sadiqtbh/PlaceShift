<p align="center"><img src="assets/icon-512.png" width="120" alt="PlaceShift logo"></p>

# PlaceShift

**Your virtual location. Your control.**

PlaceShift is a free Android app that changes the location your device reports. Pick a spot on the map, or move along a route, and apps see it as your real location. No sign-in, no ads, no subscriptions, no data collection.

![Feature graphic](assets/feature-graphic.png)

## Features
- **Teleport**: jump to any place instantly.
- **Jump**: hop between places with one tap.
- **Two-spot route** and **Multi-spot route** with loops.
- **Joystick**: on-screen or floating overlay.
- Adjustable speed (walking to driving) and realistic mode.
- Place search, favorites and recent places.
- GPX import and export, cooldown timer, one-tap restore of real GPS.

## Screenshots
<p>
<img src="assets/screenshot-1-change-location.png" width="180">
<img src="assets/screenshot-2-joystick.png" width="180">
<img src="assets/screenshot-3-routes.png" width="180">
<img src="assets/screenshot-4-about.png" width="180">
<img src="assets/screenshot-5-favorites.png" width="180">
<img src="assets/screenshot-6-gpx.png" width="180">
</p>

## Setup
1. Enable Developer options on your phone.
2. Choose PlaceShift as the mock location app.
3. Open PlaceShift, pick a place and tap **Move here**.

## Build
Requires JDK 17 and the Android SDK (compileSdk 36, minSdk 24).

```
gradle assembleDebug
```

For a signed release, copy `keystore.properties.example` to `keystore.properties`, fill in your own keystore details, then run `gradle assembleRelease`.

## Download
Get the latest APK from the [Releases](../../releases) page.

## Privacy
PlaceShift collects no personal data. See [PRIVACY.md](PRIVACY.md).

## License
MIT. See [LICENSE](LICENSE).

Made By Yeasin Arafat Sadiq ([SadiqTbh](https://sadiqtbh.dev/))

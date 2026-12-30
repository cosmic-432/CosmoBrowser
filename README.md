<p align="center">
  <img src="assets/cosmobrowser-logo.png" width="96" height="96" alt="CosmoBrowser Logo">
</p>

<h1 align="center">CosmoBrowser</h1>

<p align="center">
  Custom Android browser featuring a redesigned bottom bar, 4-column box grid menu, desktop-style extensions/userscripts engine, and Samsung-style video player.
</p>

## Features

- **Custom Bottom Bar:** `[Back] [Forward] [Compact Search Bar] [Tabs] [+ New Tab]` with a **separate 3-dots menu button** detached in the bottom-right corner.
- **Hold to Copy URL:** Long-press the search bar to copy the current URL with haptic feedback and a `"URL Copied"` confirmation flash.
- **Grid 3-Dots Menu:** All browser actions arranged cleanly in a 4-column grid of rounded boxes (rows × columns) rather than a vertical list.
- **Extensions & Userscripts:** Install unpacked Chrome MV2/MV3 `.zip` extensions (with `manifest.json`) and `.user.js` userscripts, plus built-in starter presets, with `GM_*` and lightweight `chrome.storage.local` / `chrome.runtime` shims. *(Note: full `.crx` MV3 background service workers and `declarativeNetRequest` require a Chromium engine built with `enable_extensions=true`.)*
- **Built-in Video Player:** Samsung Internet-style Video Assistant bottom sheet + upgraded fullscreen player with left/right brightness & volume swipe gestures, horizontal seek, double-tap skip, expandable speed chips (`0.5×`–`3.0×`), 4-way aspect mode cycle (`Fit` / `Fill` / `16:9` / `Zoom`), lock, rotate, PiP, and direct video download.
- **CosmoBrowser Identity:** Rebranded as `CosmoBrowser` (`com.cosmo.browser`) with new orbital compass logo and monochrome adaptive icon.

## Building the APK

The GitHub Actions workflow `.github/workflows/cosmobrowser-android.yml` builds `CosmoBrowser-arm64-v8a-debug.apk` automatically on `ubuntu-24.04` runners and uploads it as a downloadable artifact.

## License

Based on open-source Ardia (`LICENSE`, `LICENSE.Apache-2.0`, `NOTICE`). Licensed under **GPLv3**.

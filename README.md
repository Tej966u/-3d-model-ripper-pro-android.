# 3D Model Ripper Pro — Android

Android app source for marketplace browsing, official downloads, and local model-file inspection.

## Current app features
- Opens Sketchfab, Fab and CGTrader in an embedded browser.
- Routes download links activated through a site's normal HTTPS download controls to Android DownloadManager, preserving the WebView's user-agent and session cookie.
- Imports local OBJ, glTF, GLB and ZIP files using Android's file picker.
- Inspects OBJ mesh counts, glTF scene/material/texture/animation counts, GLB 2.0 headers, and model/texture files inside ZIP archives.
- Extracts ZIP archives safely to a folder selected by the user.
- Exports the embedded JSON + BIN chunks of a GLB 2.0 file as a glTF + BIN ZIP.

## Build an APK
Open **Actions → Android APK build → Run workflow**. When the run succeeds, download the artifact named **model-ripper-pro-debug-apk** from the completed workflow run.

The workflow also runs on a push to the main branch. This repository's GitHub app integration can write source files, but its commits do not currently start Actions runs automatically; manual workflow dispatch is available.

## Supported file formats
- OBJ: metadata counts only.
- glTF: scene metadata inspection; associated external buffers and images must remain in place.
- GLB 2.0: header validation and JSON/BIN extraction to a ZIP.
- ZIP: archive inspection and safe extraction.
- FBX: recognized, but parsing/conversion is not implemented.

## Marketplace access and rights
Use each marketplace's normal download action and download only models you are authorized to obtain. This app does not bypass account requirements, payment, seller restrictions, watermarks, or access controls, and does not extract hidden viewer buffers. Some websites may not support embedded WebView login/download and may require their official browser/app.

## Current limitations
This is not yet feature-equivalent to the earlier Windows/Python desktop program. The source was inspected; its viewer-memory capture and page-source link-scraping techniques were intentionally not ported. The Android version does not provide a 3D viewport, FBX conversion, model reconstruction from viewer rendering, or full scene/rig/animation conversion. The desktop source also had incomplete texture/skeleton/morph handling; see docs/DESKTOP_PORT_REVIEW.md.

See docs/SITE_SUPPORT.md for technical details.

## Build environment
- Java 17
- Gradle 8.9
- Android Gradle Plugin 8.7.3
- Android SDK 35

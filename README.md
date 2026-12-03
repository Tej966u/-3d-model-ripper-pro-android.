# 3D Model Ripper Pro — Android starter

This repository contains a minimal Android WebView starter and a GitHub Actions workflow that builds a debug APK.

## Build an APK
A push to `main` triggers the workflow automatically. You can also open **Actions → Android APK build → Run workflow**.

When the run succeeds, download the artifact named `model-ripper-pro-debug-apk` from the workflow run.

## Current scope
This is a buildable Android starter shell for opening HTTPS model pages. It is **not yet a port of the desktop ripper**. It currently does not extract meshes, textures, animations, or convert model formats.

Support for Sketchfab, Fab, and CGTrader requires separate implementation and testing against each site's permitted interfaces and terms. This app does not bypass logins, paywalls, access controls, or site restrictions.

## Build environment
- Java 17
- Gradle 8.9
- Android Gradle Plugin 8.7.3
- Android SDK 35

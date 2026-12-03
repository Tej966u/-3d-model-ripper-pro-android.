# Desktop source review and Android port map

Source inspected: 3D-Model-Ripper-Pro--main.zip, containing main.py, sketchfab_fab.py, cgtrader.py and a nested v2.0 archive. The Python files pass Python syntax compilation.

## Desktop application behavior
- main.py implements the PyQt5 3D Ripper DX-style interface, a background DownloadWorker, platform detection, output-format selection (.glb/.gltf/.fbx/.obj), checkboxes for skeleton/morph/texture preservation, and a batch tab.
- sketchfab_fab.py uses Playwright and page init scripts to wrap fetch/XHR and capture viewer-delivered binary buffers and texture responses. It selects the largest captured GLB when one exists, otherwise tries to save a captured glTF JSON or a raw binary buffer.
- cgtrader.py uses Playwright to locate and click a visible Download control. If none is found, it scans inline page scripts for direct download URLs.
- Format conversion is attempted through trimesh.

## Important implementation gaps found in the source
- Captured texture data is logged but is not written into the resulting model package by _process_and_save.
- The keep_morphs argument does not affect the saved GLB; keep_skeleton is passed to the conversion path but the GLB is written as-is.
- _save_gltf_json writes the JSON document but does not reconstruct referenced external binary buffers/images.
- The batch action in main.py displays a “development in progress” message.
- trimesh conversion is not a complete skeletal/morph-preserving conversion pipeline; the code's checkboxes overstate what it preserves.

## Android port decisions
The Android app keeps the user-facing workflow of entering a marketplace URL, browsing the marketplace, starting a download, selecting output/local files, and processing the resulting assets. It uses WebView and Android DownloadManager for HTTPS downloads initiated by the marketplace's visible UI. It does not inject scripts into viewer pages, intercept hidden renderer memory, scrape private page state, or search page source for download URLs not exposed by the site UI. This avoids trying to defeat marketplace download, login, or seller access restrictions.

## Android features currently in source
- Browse Sketchfab, Fab and CGTrader.
- Start a direct HTTPS URL download, or capture an ordinary browser download initiated by the site.
- Pass the WebView user-agent and session cookie to DownloadManager for the clicked download URL.
- Inspect OBJ and glTF metadata; validate a GLB 2.0 header.
- Export a GLB's embedded JSON/BIN chunks as a glTF + BIN ZIP.
- Inspect ZIP contents and safely extract ZIP files to a user-selected folder.

## Remaining work
- Run the Android Gradle build on GitHub Actions and fix any build errors found there.
- Test a real, authorized free downloadable model from each supported site on an Android device; site login, embedded-browser support, and download behavior vary.
- Add full mesh-format conversion and a 3D previewer only after their data-preservation behavior can be validated. FBX, skeletons, morph targets, materials and textures are not currently promised as preserved across conversions.

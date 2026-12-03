# Supported workflows and limitations

## Marketplace browsing and downloads
The Android app opens Sketchfab, Fab and CGTrader pages in an embedded browser. Sign in normally where the marketplace allows embedded browsing. When the user activates a site's own HTTPS download control and the page emits a browser download event, the app passes that URL and the WebView session cookie/user-agent to Android DownloadManager. Android saves the file in the public Downloads folder and shows its normal download notification.

The app does not inspect hidden viewer memory, call undocumented asset endpoints, remove watermarks, defeat download restrictions, or bypass login, payment, or access controls. Some sites may block embedded browsers; in that case the site's normal browser/app download flow may be required.

## Local files
- OBJ: counts vertices, normals, texture coordinates and faces.
- glTF JSON: reports meshes, nodes, materials, textures and animations. External .bin and image files must remain alongside the glTF document.
- GLB 2.0: validates the container header and can export the embedded JSON and BIN chunks as a ZIP containing .gltf + .bin.
- ZIP: lists model/texture file entries and can safely extract the archive to a folder chosen with Android's Storage Access Framework. Absolute paths, parent traversal paths, and unsafe path segments are skipped; extraction is capped at 20,000 entries and 1 GiB total uncompressed data.
- FBX: recognized as a model file, but parsing/conversion is not implemented in this build.

## Not yet implemented
This build is not feature-equivalent to the earlier Windows/Python desktop program. It does not reconstruct models from rendered viewer buffers, convert FBX, preserve arbitrary scene hierarchies/skins/animations across formats, or provide a 3D viewport/editor. A desktop source ZIP was not present in the available project files during this port, so the app is currently an independent Android implementation rather than a line-by-line port.

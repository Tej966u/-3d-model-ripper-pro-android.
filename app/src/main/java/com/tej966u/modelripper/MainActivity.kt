package com.tej966u.modelripper

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.OpenableColumns
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.URLUtil
import android.webkit.JavascriptInterface
import android.content.ContentValues
import android.provider.MediaStore
import android.util.Base64
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.documentfile.provider.DocumentFile
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.zip.ZipInputStream

class MainActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var address: EditText
    private lateinit var status: TextView
    private lateinit var details: TextView
    private var lastDownloadId: Long = -1L
    private var currentModelUri: Uri? = null
    private var currentModelName: String = "model"
    private lateinit var exportButton: Button
    private lateinit var extractButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(6))
        }

        root.addView(TextView(this).apply {
            text = "3D Model Ripper Pro"
            textSize = 23f
            setPadding(0, 0, 0, dp(6))
        })

        root.addView(TextView(this).apply {
            text = "Open a marketplace, use its normal download option, or inspect a model file on your device."
            textSize = 13f
        })

        val shortcuts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        addShortcut(shortcuts, "Sketchfab", "https://www.sketchfab.com")
        addShortcut(shortcuts, "Fab", "https://www.fab.com")
        addShortcut(shortcuts, "CGTrader", "https://www.cgtrader.com")
        root.addView(shortcuts)

        val addressRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        address = EditText(this).apply {
            hint = "Paste an HTTPS page or direct file URL"
            setSingleLine(true)
        }
        addressRow.addView(address, LinearLayout.LayoutParams(0, dp(52), 1f))
        addressRow.addView(Button(this).apply {
            text = "Open"
            setOnClickListener { openAddress() }
        })
        root.addView(addressRow)

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Button(this).apply {
            text = "Import file"
            setOnClickListener { chooseModelFile() }
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        exportButton = Button(this).apply {
            text = "GLB → glTF ZIP"
            isEnabled = false
            setOnClickListener { beginGlbExport() }
        }
        actions.addView(exportButton, LinearLayout.LayoutParams(0, dp(48), 1f))
        extractButton = Button(this).apply {
            text = "Extract ZIP"
            isEnabled = false
            setOnClickListener { beginZipExtraction() }
        }
        actions.addView(extractButton, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(actions)

        val downloadActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        downloadActions.addView(Button(this).apply {
            text = "Download URL"
            setOnClickListener {
                startOfficialDownload(
                    address.text.toString().trim(),
                    web.settings.userAgentString,
                    null,
                    null
                )
            }
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        downloadActions.addView(Button(this).apply {
            text = "Downloads"
            setOnClickListener {
                try {
                    startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
                } catch (_: Exception) {
                    setStatus("Open the Downloads app to see completed files.")
                }
            }
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(downloadActions)

        val batchUrls = EditText(this).apply {
            hint = "Batch queue: paste one HTTPS model download URL per line"
            setSingleLine(false)
            minLines = 2
            maxLines = 4
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        root.addView(batchUrls, LinearLayout.LayoutParams(-1, dp(88)))
        root.addView(Button(this).apply {
            text = "Queue all URLs — no app-side count limit"
            setOnClickListener { queueBatchDownloads(batchUrls.text.toString()) }
        }, LinearLayout.LayoutParams(-1, dp(46)))

        status = TextView(this).apply {
            text = "Ready. Downloads are saved to your Android Downloads folder."
            textSize = 12f
            setPadding(0, dp(4), 0, dp(4))
        }
        root.addView(status)

        details = TextView(this).apply {
            textSize = 12f
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        val detailsScroll = ScrollView(this).apply {
            addView(details)
            layoutParams = LinearLayout.LayoutParams(-1, dp(104))
        }
        root.addView(detailsScroll)

        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.javaScriptCanOpenWindowsAutomatically = false
            CookieManager.getInstance().setAcceptCookie(true)
            if (android.os.Build.VERSION.SDK_INT >= 21) {
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            }
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val scheme = request?.url?.scheme?.lowercase(Locale.ROOT)
                    return scheme != "https" && scheme != "http"
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    if (!url.isNullOrBlank()) {
                        address.setText(url)
                        setStatus("Page loaded. Sketchfab V5 capture hook is active when supported viewer scripts are detected.")
                    }
                }

                @Suppress("DEPRECATION")
                override fun onReceivedError(
                    view: WebView?, errorCode: Int, description: String?, failingUrl: String?
                ) {
                    setStatus("Page load issue: ${description ?: "unknown error"}")
                }
            }
            setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                startOfficialDownload(url, userAgent, contentDisposition, mimeType)
            })
        }

        web.addJavascriptInterface(AndroidRipperBridge(), "AndroidRipper")
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            val captureScript = assets.open("sketchfab-ripper-v5.js").bufferedReader().use { it.readText() }
            WebViewCompat.addDocumentStartJavaScript(
                web,
                captureScript,
                setOf("https://sketchfab.com", "https://www.sketchfab.com")
            )
            setStatus("Sketchfab early viewer hook enabled. Open a model and wait for capture.")
        } else {
            setStatus("This Android System WebView lacks document-start script support; update Android System WebView.")
        }

        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        if (savedInstanceState != null) {
            web.restoreState(savedInstanceState)
        } else {
            web.loadUrl("https://www.sketchfab.com")
        }
    }

    private fun addShortcut(row: LinearLayout, label: String, url: String) {
        row.addView(Button(this).apply {
            text = label
            setOnClickListener {
                address.setText(url)
                web.loadUrl(url)
            }
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
    }


    // Adds an app-owned control to the page UI. It only activates a visible,
    // user-facing download control supplied by the current website.
    private fun installPersistentDownloadButton() {
        val script = """
            (function() {
              if (window.__ripperButtonObserver) return;
              function install() {
                if (!document.body || document.getElementById('__ripper_download_button')) return;
                var b = document.createElement('button');
                b.id = '__ripper_download_button';
                b.type = 'button';
                b.textContent = '⬇ FIND DOWNLOAD';
                b.setAttribute('aria-label', 'Find the website model download control');
                b.style.cssText = 'position:fixed;z-index:2147483647;right:16px;bottom:20px;padding:14px 18px;border:0;border-radius:12px;background:#d32f2f;color:white;font:bold 14px sans-serif;box-shadow:0 3px 12px #0008;cursor:pointer;';
                b.addEventListener('click', function() {
                  var selectors = [
                    'a','button','[role="button"]','[aria-label]','[title]',
                    '[data-testid]','[data-cy]'
                  ];
                  var candidates = Array.from(document.querySelectorAll(selectors.join(',')));
                  var matches = candidates.filter(function(el) {
                    if (el === b || el.contains(b)) return false;
                    var r = el.getBoundingClientRect();
                    var st = getComputedStyle(el);
                    if (r.width <= 0 || r.height <= 0 || st.display === 'none' ||
                        st.visibility === 'hidden' || st.opacity === '0' ||
                        el.disabled || el.getAttribute('aria-disabled') === 'true') return false;
                    var t = [
                      el.innerText, el.textContent, el.getAttribute('aria-label'),
                      el.getAttribute('title'), el.getAttribute('data-testid'),
                      el.getAttribute('data-cy')
                    ].filter(Boolean).join(' ').replace(/\s+/g, ' ').trim().toLowerCase();
                    return /\b(download|downloadable|download\s+3d\s+model|get\s+model)\b/.test(t);
                  });
                  matches.sort(function(a, c) {
                    function score(el) {
                      var t = [
                        el.innerText, el.textContent, el.getAttribute('aria-label'),
                        el.getAttribute('title'), el.getAttribute('data-testid')
                      ].filter(Boolean).join(' ').toLowerCase();
                      var n = 0;
                      if (/\bdownload\s+3d\s+model\b/.test(t)) n += 10;
                      if (/\bdownload\b/.test(t)) n += 5;
                      if (el.tagName === 'BUTTON' || el.getAttribute('role') === 'button') n += 2;
                      return n;
                    }
                    return score(c) - score(a);
                  });
                  if (matches.length) {
                    matches[0].click();
                    b.textContent = 'DOWNLOAD CONTROL CLICKED';
                    setTimeout(function(){ b.textContent = '⬇ FIND DOWNLOAD'; }, 2500);
                  } else {
                    b.textContent = 'NO VISIBLE DOWNLOAD';
                    setTimeout(function(){ b.textContent = '⬇ FIND DOWNLOAD'; }, 3000);
                    console.warn('[3D Ripper] No visible download control found. Check that this is a model page and that the site exposes a download option to your account.');
                  }
                });
                document.body.appendChild(b);
              }
              install();
              window.__ripperButtonObserver = new MutationObserver(install);
              window.__ripperButtonObserver.observe(document.documentElement, {childList:true,subtree:true});
              window.__ripperButtonTimer = setInterval(install, 3000);
            })();
        """.trimIndent()
        web.evaluateJavascript(script, null)
    }

    private inner class AndroidRipperBridge {
        @JavascriptInterface
        fun saveFiles(modelName: String, filesJson: String) {
            Thread {
                try {
                    val files = org.json.JSONArray(filesJson)
                    val safeName = modelName.replace(Regex("[^A-Za-z0-9._ -]"), "_").take(100).ifBlank { "Sketchfab_Model" }
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, "${safeName}_GLTF.zip")
                        put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    }
                    val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: error("Android could not create the ZIP in Downloads")
                    try {
                        contentResolver.openOutputStream(uri)?.use { raw ->
                            java.util.zip.ZipOutputStream(raw).use { zip ->
                                for (i in 0 until files.length()) {
                                    val item = files.getJSONObject(i)
                                    val entryName = item.getString("name").replace("..", "_").substringAfterLast('/')
                                    val bytes = Base64.decode(item.getString("data"), Base64.DEFAULT)
                                    zip.putNextEntry(java.util.zip.ZipEntry(entryName))
                                    zip.write(bytes)
                                    zip.closeEntry()
                                }
                            }
                        } ?: error("Could not open output ZIP")
                    } catch (e: Exception) {
                        contentResolver.delete(uri, null, null)
                        throw e
                    }
                    runOnUiThread { setStatus("Export saved: Downloads/${safeName}_GLTF.zip (${files.length()} files)") }
                } catch (e: Exception) {
                    runOnUiThread { setStatus("Mesh export failed: ${e.message ?: "unknown error"}") }
                }
            }.start()
        }
    }

    private fun openAddress() {
        val raw = address.text.toString().trim()
        val uri = runCatching { Uri.parse(raw) }.getOrNull()
        if (uri == null || uri.scheme != "https" || uri.host.isNullOrBlank()) {
            address.error = "Enter a complete HTTPS URL"
            return
        }
        web.loadUrl(uri.toString())
        setStatus("Opened page. Sign in normally and use the site's own download control.")
    }

    private fun queueBatchDownloads(rawText: String) {
        val urls = rawText.lineSequence().map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
        if (urls.isEmpty()) {
            setStatus("Paste one HTTPS download URL per line first.")
            return
        }
        var queued = 0
        var rejected = 0
        urls.forEach { url ->
            if (startOfficialDownload(url, web.settings.userAgentString, null, null)) queued++
            else rejected++
        }
        setStatus("Batch submitted: $queued queued by Android DownloadManager; $rejected rejected. No fixed app-side batch count. Android/network/storage limits still apply.")
    }

    private fun startOfficialDownload(
        rawUrl: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?
    ): Boolean {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull()
        if (uri == null || uri.scheme != "https" || uri.host.isNullOrBlank()) {
            setStatus("Blocked a non-HTTPS or invalid download link.")
            return false
        }

        try {
            val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val guessed = URLUtil.guessFileName(rawUrl, contentDisposition, mimeType)
            val safeName = guessed.substringAfterLast('/').substringAfterLast('\\')
                .replace(Regex("[^A-Za-z0-9._ -]"), "_")
                .ifBlank { "model-download" }

            val request = DownloadManager.Request(uri)
                .setTitle(safeName)
                .setDescription("Downloaded using the site's provided download link")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safeName)

            if (!mimeType.isNullOrBlank()) request.setMimeType(mimeType)
            if (!userAgent.isNullOrBlank()) request.addRequestHeader("User-Agent", userAgent)
            val cookie = CookieManager.getInstance().getCookie(rawUrl)
            if (!cookie.isNullOrBlank()) request.addRequestHeader("Cookie", cookie)

            lastDownloadId = manager.enqueue(request)
            setStatus("Download queued: $safeName. Android will show progress and a completion notification.")
            return true
        } catch (e: Exception) {
            setStatus("Could not start download: ${e.message ?: "unknown error"}")
            return false
        }
    }



    private fun beginZipExtraction() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        startActivityForResult(intent, REQUEST_EXTRACT_ZIP_FOLDER)
    }

    private fun extractZipToFolder(source: Uri, folderUri: Uri): Int {
        val root = DocumentFile.fromTreeUri(this, folderUri) ?: error("Selected folder is unavailable")
        if (!root.canWrite()) error("Selected folder is not writable")
        var written = 0
        var totalBytes = 0L
        val maxEntries = 20000
        val maxBytes = 1024L * 1024L * 1024L

        contentResolver.openInputStream(source)?.use { raw ->
            ZipInputStream(raw).use { zip ->
                var processedEntries = 0
                while (true) {
                    val entry = zip.nextEntry ?: break
                    processedEntries++
                    if (processedEntries > maxEntries) error("Archive contains too many entries")
                    val normalized = entry.name.replace('\\', '/')
                    val segments = normalized.split('/').filter { it.isNotBlank() }
                    if (normalized.startsWith("/") || segments.any { it == "." || it == ".." } ||
                        segments.any { it.contains(':') }) {
                        zip.closeEntry()
                        continue
                    }
                    if (segments.isEmpty()) {
                        zip.closeEntry()
                        continue
                    }

                    var parent = root
                    val parentSegments = if (entry.isDirectory) segments else segments.dropLast(1)
                    for (segment in parentSegments) {
                        val existing = parent.findFile(segment)
                        parent = if (existing != null && existing.isDirectory) {
                            existing
                        } else if (existing == null) {
                            parent.createDirectory(segment) ?: error("Could not create folder $segment")
                        } else {
                            error("Archive path conflicts with an existing file")
                        }
                    }

                    if (entry.isDirectory) {
                        written += 0
                    } else {
                        val fileName = segments.last().replace(Regex("[^A-Za-z0-9._ -]"), "_").take(120)
                        val base = fileName.substringBeforeLast('.', fileName)
                        val ext = fileName.substringAfterLast('.', "")
                        var candidate = fileName
                        var suffix = 2
                        while (parent.findFile(candidate) != null) {
                            candidate = if (ext.isBlank()) "$base ($suffix)" else "$base ($suffix).$ext"
                            suffix++
                        }
                        val mime = android.webkit.MimeTypeMap.getSingleton()
                            .getMimeTypeFromExtension(ext.lowercase(Locale.ROOT))
                            ?: "application/octet-stream"
                        val output = parent.createFile(mime, candidate) ?: error("Could not create $candidate")
                        contentResolver.openOutputStream(output.uri)?.use { out ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val n = zip.read(buffer)
                                if (n < 0) break
                                totalBytes += n
                                if (totalBytes > maxBytes) error("Archive expands beyond the 1 GB safety limit")
                                out.write(buffer, 0, n)
                            }
                        } ?: error("Could not write $candidate")
                        written++
                    }
                    zip.closeEntry()
                }
            }
        } ?: error("Could not read ZIP archive")
        return written
    }

    private fun beginGlbExport() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/zip"
            putExtra(Intent.EXTRA_TITLE, "${currentModelName}_gltf.zip")
        }
        startActivityForResult(intent, REQUEST_CREATE_GLB_ZIP)
    }

    private fun readUInt32LE(input: java.io.InputStream): Long {
        val a = input.read()
        val b = input.read()
        val c = input.read()
        val d = input.read()
        if (a < 0 || b < 0 || c < 0 || d < 0) error("Unexpected end of GLB file")
        return (a.toLong()) or (b.toLong() shl 8) or (c.toLong() shl 16) or (d.toLong() shl 24)
    }

    private fun copyExactly(input: java.io.InputStream, output: java.io.OutputStream, length: Long) {
        var remaining = length
        val buffer = ByteArray(64 * 1024)
        while (remaining > 0) {
            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            if (read < 0) error("GLB binary chunk is truncated")
            output.write(buffer, 0, read)
            remaining -= read
        }
    }

    private fun exportGlbAsGltfZip(source: Uri, destination: Uri, baseName: String) {
        contentResolver.openInputStream(source)?.buffered()?.use { input ->
            val magic = readUInt32LE(input)
            val version = readUInt32LE(input)
            val totalLength = readUInt32LE(input)
            if (magic != 0x46546C67L) error("Invalid GLB magic")
            if (version != 2L) error("Only GLB version 2 is supported")
            if (totalLength < 20L) error("Invalid GLB file length")

            val jsonLength = readUInt32LE(input)
            val jsonType = readUInt32LE(input)
            if (jsonType != 0x4E4F534AL || jsonLength > 32L * 1024L * 1024L) {
                error("Invalid or oversized GLB JSON chunk")
            }
            val jsonBytes = ByteArray(jsonLength.toInt())
            var offset = 0
            while (offset < jsonBytes.size) {
                val read = input.read(jsonBytes, offset, jsonBytes.size - offset)
                if (read < 0) error("GLB JSON chunk is truncated")
                offset += read
            }
            val jsonText = jsonBytes.toString(Charsets.UTF_8).trimEnd(' ', '\u0000')
            val gltf = JSONObject(jsonText)
            val buffers = gltf.optJSONArray("buffers")
            if (buffers == null || buffers.length() == 0) error("GLB JSON has no buffer declaration")

            val binLength = if (totalLength > 12L + 8L + jsonLength) readUInt32LE(input) else 0L
            val binType = if (binLength > 0L) readUInt32LE(input) else 0L
            if (binLength > 0L && binType != 0x004E4942L) error("Unexpected GLB chunk after JSON")
            if (binLength > 0L) {
                buffers.getJSONObject(0).put("uri", "$baseName.bin")
            } else {
                error("This GLB has no embedded BIN chunk to export")
            }

            val jsonOut = gltf.toString(2).toByteArray(Charsets.UTF_8)
            contentResolver.openOutputStream(destination)?.use { rawOutput ->
                java.util.zip.ZipOutputStream(rawOutput).use { zip ->
                    zip.putNextEntry(java.util.zip.ZipEntry("$baseName.gltf"))
                    zip.write(jsonOut)
                    zip.closeEntry()
                    zip.putNextEntry(java.util.zip.ZipEntry("$baseName.bin"))
                    copyExactly(input, zip, binLength)
                    zip.closeEntry()
                }
            } ?: error("Could not create output file")
        } ?: error("Could not read source GLB")
    }

    private fun chooseModelFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, REQUEST_OPEN_MODEL)
    }

    @Deprecated("Uses the platform document picker for compatibility with older Android versions")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        if (requestCode == REQUEST_EXTRACT_ZIP_FOLDER) {
            val treeUri = data?.data ?: return
            val source = currentModelUri ?: return
            try {
                contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            } catch (_: Exception) {
                // Continue with the temporary grant returned by the picker.
            }
            try {
                val count = extractZipToFolder(source, treeUri)
                setStatus("Extracted $count files into the folder you selected.")
            } catch (e: Exception) {
                setStatus("ZIP extraction failed: ${e.message ?: "invalid archive"}")
            }
            return
        }
        if (requestCode == REQUEST_CREATE_GLB_ZIP) {
            val destination = data?.data ?: return
            val source = currentModelUri ?: return
            try {
                exportGlbAsGltfZip(source, destination, currentModelName)
                setStatus("Export complete. glTF and binary mesh data were saved in the ZIP.")
            } catch (e: Exception) {
                setStatus("GLB export failed: ${e.message ?: "invalid GLB"}")
            }
            return
        }
        if (requestCode != REQUEST_OPEN_MODEL) return
        val uri = data?.data ?: return
        try {
            data.flags.let { flags ->
                contentResolver.takePersistableUriPermission(
                    uri, flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                )
            }
        } catch (_: Exception) {
            // Some document providers do not offer persistable grants.
        }
        currentModelUri = uri
        currentModelName = (queryDisplayName(uri) ?: "model").substringBeforeLast('.')
        val selectedExt = (queryDisplayName(uri) ?: "").substringAfterLast('.', "").lowercase(Locale.ROOT)
        exportButton.isEnabled = currentModelName.isNotBlank() && selectedExt == "glb"
        extractButton.isEnabled = selectedExt == "zip"
        inspectModelFile(uri)
    }

    private fun inspectModelFile(uri: Uri) {
        val name = queryDisplayName(uri) ?: (uri.lastPathSegment ?: "selected file")
        val size = querySize(uri)
        val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        setStatus("Inspecting $name")
        details.text = try {
            when (extension) {
                "obj" -> inspectObj(uri, name, size)
                "gltf" -> inspectGltf(uri, name, size)
                "glb" -> inspectGlb(uri, name, size)
                "zip" -> inspectZip(uri, name, size)
                "fbx" -> "$name\nType: FBX model\nSize: ${formatBytes(size)}\nFBX binary/text parsing is not included in this build. The original file remains on your device."
                else -> "$name\nFile type: .${extension.ifBlank { "unknown" }}\nSize: ${formatBytes(size)}\nSupported inspection: OBJ, glTF, GLB and ZIP."
            }
        } catch (e: Exception) {
            "Could not inspect file: ${e.message ?: "invalid or unsupported file"}"
        }
    }

    private fun inspectObj(uri: Uri, name: String, size: Long): String {
        var vertices = 0
        var normals = 0
        var texcoords = 0
        var faces = 0
        contentResolver.openInputStream(uri)?.bufferedReader()?.useLines { lines ->
            lines.forEach { line ->
                when {
                    line.startsWith("v ") -> vertices++
                    line.startsWith("vn ") -> normals++
                    line.startsWith("vt ") -> texcoords++
                    line.startsWith("f ") -> faces++
                }
            }
        } ?: error("Provider did not open this file")
        setStatus("OBJ inspection complete.")
        return "$name\nFormat: Wavefront OBJ\nSize: ${formatBytes(size)}\nVertices: $vertices\nNormals: $normals\nTexture coordinates: $texcoords\nFaces: $faces"
    }

    private fun inspectGltf(uri: Uri, name: String, size: Long): String {
        val jsonText = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: error("Provider did not open this file")
        val json = JSONObject(jsonText)
        val asset = json.optJSONObject("asset")
        val meshes = json.optJSONArray("meshes")?.length() ?: 0
        val nodes = json.optJSONArray("nodes")?.length() ?: 0
        val materials = json.optJSONArray("materials")?.length() ?: 0
        val textures = json.optJSONArray("textures")?.length() ?: 0
        val animations = json.optJSONArray("animations")?.length() ?: 0
        setStatus("glTF inspection complete. External buffers and textures stay linked to their original files.")
        return "$name\nFormat: glTF JSON\nVersion: ${asset?.optString("version", "unknown")}\nSize: ${formatBytes(size)}\nMeshes: $meshes\nNodes: $nodes\nMaterials: $materials\nTextures: $textures\nAnimations: $animations\nNote: glTF dependencies (.bin/images) must remain alongside this file."
    }

    private fun inspectGlb(uri: Uri, name: String, size: Long): String {
        val bytes = contentResolver.openInputStream(uri)?.use { input ->
            val headerBytes = ByteArray(20)
            var count = 0
            while (count < headerBytes.size) {
                val read = input.read(headerBytes, count, headerBytes.size - count)
                if (read < 0) break
                count += read
            }
            headerBytes.copyOf(count)
        } ?: error("Provider did not open this file")
        if (bytes.size < 12) error("File is too short to be a GLB")
        val header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = header.int
        val version = header.int
        val declaredLength = header.int
        if (magic != 0x46546C67) error("GLB magic header is invalid")
        if (version != 2) error("Unsupported GLB version: $version")
        setStatus("GLB header is valid.")
        return "$name\nFormat: Binary glTF (GLB)\nVersion: $version\nSize: ${formatBytes(size)}\nDeclared file length: ${formatBytes(declaredLength.toLong())}\nHeader: valid. Full mesh conversion/preview is not included yet."
    }

    private fun inspectZip(uri: Uri, name: String, size: Long): String {
        val found = mutableListOf<String>()
        var count = 0
        contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (!entry.isDirectory) {
                        count++
                        val ext = entry.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        if (ext in setOf("obj", "gltf", "glb", "fbx", "mtl", "png", "jpg", "jpeg", "webp")) {
                            if (found.size < 30) found.add(entry.name)
                        }
                    }
                    if (count >= 20000) break
                    zip.closeEntry()
                }
            }
        } ?: error("Provider did not open this file")
        setStatus("ZIP archive scan complete. The archive has not been extracted or modified.")
        return "$name\nFormat: ZIP archive\nSize: ${formatBytes(size)}\nFiles scanned: $count\nModel/texture files found:\n${if (found.isEmpty()) "No common model assets found." else found.joinToString("\n")}"
    }

    private fun queryDisplayName(uri: Uri): String? {
        var cursor: Cursor? = null
        return try {
            cursor = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            if (cursor != null && cursor.moveToFirst()) cursor.getString(0) else null
        } finally {
            cursor?.close()
        }
    }

    private fun querySize(uri: Uri): Long {
        var cursor: Cursor? = null
        return try {
            cursor = contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else -1L
        } catch (_: Exception) {
            -1L
        } finally {
            cursor?.close()
        }
    }

    private fun formatBytes(value: Long): String {
        if (value < 0) return "unknown"
        if (value < 1024) return "$value B"
        if (value < 1024 * 1024) return String.format(Locale.ROOT, "%.1f KB", value / 1024.0)
        return String.format(Locale.ROOT, "%.2f MB", value / (1024.0 * 1024.0))
    }

    private fun setStatus(message: String) {
        if (::status.isInitialized) status.text = message
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::web.isInitialized) web.saveState(outState)
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::web.isInitialized) {
            (web.parent as? ViewGroup)?.removeView(web)
            web.destroy()
        }
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_OPEN_MODEL = 4217
        private const val REQUEST_CREATE_GLB_ZIP = 4218
        private const val REQUEST_EXTRACT_ZIP_FOLDER = 4219
    }
}

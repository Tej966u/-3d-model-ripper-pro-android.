package com.tej966u.modelripper

import android.app.Activity
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var web: WebView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 16, 16, 8)
        }

        root.addView(TextView(this).apply {
            text = "3D Model Ripper Pro — Android starter"
            textSize = 20f
        })

        val address = EditText(this).apply {
            hint = "Paste an HTTPS model page URL"
            setSingleLine(true)
        }
        root.addView(address, LinearLayout.LayoutParams(-1, -2))

        root.addView(Button(this).apply {
            text = "Open page"
            setOnClickListener {
                val url = address.text.toString().trim()
                if (url.startsWith("https://")) {
                    web.loadUrl(url)
                } else {
                    address.error = "Enter a valid HTTPS URL"
                }
            }
        })

        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
        }

        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) {
            web.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        if (::web.isInitialized) {
            (web.parent as? ViewGroup)?.removeView(web)
            web.destroy()
        }
        super.onDestroy()
    }
}

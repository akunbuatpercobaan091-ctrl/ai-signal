package com.example.scanner

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout

class MainActivity : Activity() {
    private lateinit var web: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        val svc = Intent(this, OverlayService::class.java)

        // Browser biasa: kamu login sendiri di sini. Aplikasi tidak menyimpan password.
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = WebViewClient()
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        }
        val url = EditText(this).apply {
            setText("https://stockity.id"); setSingleLine()
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        fun go() {
            var u = url.text.toString().trim()
            if (!u.startsWith("http")) u = "https://$u"
            web.loadUrl(u)
        }
        val bar = LinearLayout(this).apply {
            addView(url)
            addView(Button(context).apply { text = "Buka"; setOnClickListener { go() } })
        }
        val ctl = LinearLayout(this).apply {
            addView(Button(context).apply {
                text = "Mulai scanner"
                setOnClickListener {
                    if (!Settings.canDrawOverlays(this@MainActivity))
                        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")))
                    else startForegroundService(svc)
                }
            })
            addView(Button(context).apply { text = "Berhenti"; setOnClickListener { stopService(svc) } })
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(bar); addView(ctl); addView(web)
        })
        go()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }
}

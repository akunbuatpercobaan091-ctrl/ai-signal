package com.example.scanner

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.text.Html
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.ConcurrentSkipListMap
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.sqrt

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var root: LinearLayout
    private val ui = Handler(Looper.getMainLooper())
    private val pool = Executors.newFixedThreadPool(4)
    private var tf = "1m"
    private var scanId = 0

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("scan", "Scanner", NotificationManager.IMPORTANCE_LOW))
        startForeground(1, Notification.Builder(this, "scan").setContentTitle("Scanner aktif")
            .setSmallIcon(android.R.drawable.ic_menu_search).build())
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val lp = WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
            .apply { gravity = Gravity.TOP or Gravity.START; x = px(8); y = px(200) }

        val bubble = TextView(this).apply {
            text = "SCAN"; textSize = 11f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL; setColor(Color.parseColor("#226B3F"))
            }
            layoutParams = LinearLayout.LayoutParams(px(56), px(56))
        }
        val out = TextView(this).apply {
            textSize = 12f; typeface = Typeface.MONOSPACE; setTextColor(Color.WHITE)
            setPadding(px(8), px(8), px(8), px(8))
        }
        val row = LinearLayout(this).apply {
            addView(Button(context).apply {
                text = "TF: 1m"
                setOnClickListener { tf = if (tf == "1m") "5m" else "1m"; text = "TF: $tf"; scan(out) }
            })
            addView(Button(context).apply { text = "Scan"; setOnClickListener { scan(out) } })
            addView(Button(context).apply { text = "X"; setOnClickListener { stopSelf() } })
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE
            setBackgroundColor(Color.parseColor("#F0101418"))
            layoutParams = LinearLayout.LayoutParams(px(320), -2)
            addView(row)
            addView(ScrollView(context).apply {
                addView(out); layoutParams = LinearLayout.LayoutParams(-1, px(240))
            })
        }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; addView(bubble); addView(panel)
        }

        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var moved = false
        bubble.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - tx).toInt(); val dy = (e.rawY - ty).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    lp.x = sx + dx; lp.y = sy + dy; wm.updateViewLayout(root, lp)
                }
                MotionEvent.ACTION_UP -> if (!moved) {
                    val open = panel.visibility == View.GONE
                    panel.visibility = if (open) View.VISIBLE else View.GONE
                    if (open) scan(out)
                }
            }
            true
        }
        wm.addView(root, lp)
    }

    private fun scan(out: TextView) {
        val id = ++scanId
        val be = 100 / (1 + Engine.PAYOUT)
        val head = "Impas payout ${(Engine.PAYOUT * 100).toInt()}%: ${"%.1f".format(be)}% | TF $tf<br>"
        val lines = ConcurrentSkipListMap<String, String>()
        fun show() = ui.post {
            if (id == scanId) out.text = Html.fromHtml(head + lines.values.joinToString("<br>"), Html.FROM_HTML_MODE_LEGACY)
        }
        out.text = "Memindai..."
        for (s in Engine.crypto + Engine.forex) pool.execute {
            lines[s] = try {
                val r = Engine.run(s, tf)
                val sig = when (r.signal) {
                    1 -> "<font color='#4CAF50'>UP</font>"
                    -1 -> "<font color='#F44336'>DOWN</font>"
                    else -> "wait"
                }
                val ok = r.trades >= 100 && r.winRate - be > 100 / sqrt(r.trades.toDouble())
                val wr = "%.1f".format(r.winRate)
                "${s.take(6)} $sig WR $wr% n=${r.trades} ${if (ok) "OK" else "no-edge"}"
            } catch (e: Exception) { "$s error" }
            show()
        }
    }

    override fun onDestroy() {
        pool.shutdownNow()
        wm.removeView(root)
        super.onDestroy()
    }
}

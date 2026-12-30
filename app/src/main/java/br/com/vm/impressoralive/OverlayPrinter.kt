package br.com.vm.impressoralive

import android.app.Service
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.net.URL
import kotlin.concurrent.thread

object PrinterState {
    @Volatile var title: String = "VM IMPRESSORA LIVE"
    @Volatile var line1: String = "Aguardando interação"
    @Volatile var line2: String = "Siga • curta • comente um alimento"
    @Volatile var emoji: String? = null
    @Volatile var photoUrl: String? = null
    @Volatile var updatedAt: Long = 0L

    fun update(name: String, type: String, detail: String?, emoji: String?, photoUrl: String?) {
        title = type
        line1 = name
        line2 = detail ?: "Obrigado pela participação!"
        this.emoji = emoji
        this.photoUrl = photoUrl
        updatedAt = System.currentTimeMillis()
    }
}

class OverlayService : Service() {
    private var windowManager: WindowManager? = null
    private var root: LinearLayout? = null
    private var titleView: TextView? = null
    private var line1View: TextView? = null
    private var line2View: TextView? = null
    private var emojiView: TextView? = null
    private var photoView: ImageView? = null
    private val handler = Handler(Looper.getMainLooper())
    private var lastSeen = 0L
    private var lastPhotoUrl: String? = null

    private val ticker = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 700)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.parseColor("#F2FFFDF5"))
                setStroke(dp(2), Color.parseColor("#00BFEA"))
            }
        }
        emojiView = TextView(this).apply {
            textSize = 30f
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        photoView = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(56), dp(56))
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
        }
        titleView = TextView(this).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#EC3188"))
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        line1View = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#172A72"))
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        line2View = TextView(this).apply {
            textSize = 10f
            setTextColor(Color.parseColor("#20283D"))
            gravity = Gravity.CENTER
        }
        val close = TextView(this).apply {
            text = "✕ fechar"
            textSize = 10f
            setTextColor(Color.GRAY)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
            setOnClickListener { stopSelf() }
        }
        layout.addView(emojiView)
        layout.addView(photoView)
        layout.addView(titleView)
        layout.addView(line1View)
        layout.addView(line2View)
        layout.addView(close)
        root = layout

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            dp(190),
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(8)
            y = dp(90)
        }

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        layout.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY
                    startX = params.x; startY = params.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX - (event.rawX - downX).toInt()
                    params.y = startY + (event.rawY - downY).toInt()
                    windowManager?.updateViewLayout(layout, params)
                    true
                }
                else -> false
            }
        }

        windowManager?.addView(layout, params)
        handler.post(ticker)
    }

    private fun refresh() {
        if (PrinterState.updatedAt == lastSeen) return
        lastSeen = PrinterState.updatedAt
        titleView?.text = PrinterState.title
        line1View?.text = PrinterState.line1
        line2View?.text = PrinterState.line2
        val emoji = PrinterState.emoji
        emojiView?.visibility = if (emoji.isNullOrBlank()) View.GONE else View.VISIBLE
        emojiView?.text = emoji ?: ""
        val url = PrinterState.photoUrl
        if (!url.isNullOrBlank() && url != lastPhotoUrl) {
            lastPhotoUrl = url
            thread {
                val bitmap = runCatching {
                    URL(url).openStream().use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
                handler.post {
                    if (bitmap != null) {
                        photoView?.setImageBitmap(bitmap)
                        photoView?.visibility = View.VISIBLE
                    } else {
                        photoView?.visibility = View.GONE
                    }
                }
            }
        } else if (url.isNullOrBlank()) {
            photoView?.visibility = View.GONE
            lastPhotoUrl = null
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        root?.let { runCatching { windowManager?.removeView(it) } }
        root = null
        super.onDestroy()
    }
}

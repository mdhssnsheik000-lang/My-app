package com.abyss.ffesp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import rikka.shizuku.Shizuku

class FloatingMenuService : Service() {

    companion object {
        private const val CHANNEL_ID = "floating_menu"
        private const val NOTIF_ID = 2001
        private val NEON = 0xFF39FF14.toInt()
        private val BG_MENU = 0xDD101010.toInt()
        private val BG_ICON = 0xCC0A0A0A.toInt()
        private val LABEL = 0xFFCCCCCC.toInt()
    }

    private lateinit var wm: WindowManager
    private lateinit var prefs: SharedPreferences

    private var iconView: TextView? = null
    private var iconParams: WindowManager.LayoutParams? = null

    private var panelView: LinearLayout? = null
    private var panelOpen = false

    private val permListener = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
        if (grantResult == PackageManager.PERMISSION_GRANTED) {
            (panelView?.findViewWithTag<Button>("shizuku_btn"))?.text = "SHIZUKU: GRANTED"
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)

        try {
            Shizuku.addRequestPermissionResultListener(permListener)
        } catch (_: Throwable) {
        }

        createChannel()
        startForegroundCompat()
        addIcon()
    }

    override fun onDestroy() {
        try {
            Shizuku.removeRequestPermissionResultListener(permListener)
        } catch (_: Throwable) {
        }
        removePanel()
        try {
            iconView?.let { wm.removeView(it) }
        } catch (_: Throwable) {
        }
        iconView = null
        super.onDestroy()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun addIcon() {
        val size = dp(56)
        val tv = TextView(this).apply {
            text = "FF"
            setTextColor(NEON)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(BG_ICON)
                setStroke(dp(2), NEON)
            }
        }

        val p = WindowManager.LayoutParams(
            size, size, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(140)
        }

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false

        tv.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    startX = p.x
                    startY = p.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (kotlin.math.abs(dx) > dp(6) || kotlin.math.abs(dy) > dp(6)) {
                        moved = true
                    }
                    if (moved) {
                        p.x = startX + dx.toInt()
                        p.y = startY + dy.toInt()
                        try { wm.updateViewLayout(tv, p) } catch (_: Throwable) {}
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) togglePanel()
                    true
                }
                else -> false
            }
        }

        iconView = tv
        iconParams = p
        wm.addView(tv, p)
    }

    private fun togglePanel() {
        if (panelOpen) removePanel() else addPanel()
    }

    private fun removePanel() {
        panelOpen = false
        try {
            panelView?.let { wm.removeView(it) }
        } catch (_: Throwable) {
        }
        panelView = null
    }

    private fun addPanel() {
        if (panelOpen) return
        val root = buildPanel()
        val dm = resources.displayMetrics
        val maxX = (dm.widthPixels - dp(290)).coerceAtLeast(0)

        val p = WindowManager.LayoutParams(
            dp(270),
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = ((iconParams?.x ?: dp(16)) + dp(64)).coerceAtMost(maxX)
            y = iconParams?.y ?: dp(140)
        }

        panelView = root
        wm.addView(root, p)
        panelOpen = true
    }

    private fun buildPanel(): LinearLayout {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(BG_MENU)
                setStroke(dp(2), NEON)
            }
        }

        root.addView(TextView(this).apply {
            text = "FF ASSIST PANEL"
            setTextColor(NEON)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(8))
        })

        root.addView(toggleRow("ESP", Prefs.ESP))
        root.addView(toggleRow("HEADSHOT", Prefs.AIM))

        val shizukuBtn = Button(this).apply {
            tag = "shizuku_btn"
            text = if (isShizukuGranted()) "SHIZUKU: GRANTED" else "SHIZUKU: GRANT PERMISSION"
            textSize = 12f
            setTextColor(NEON)
            setBackgroundColor(0xFF1A1A1A.toInt())
            setOnClickListener {
                if (!Shizuku.pingBinder()) {
                    text = "SHIZUKU APP NOT RUNNING"
                    return@setOnClickListener
                }
                if (isShizukuGranted()) {
                    text = "SHIZUKU: GRANTED"
                } else {
                    try {
                        Shizuku.requestPermission(101)
                    } catch (_: Throwable) {
                        text = "REQUEST FAILED"
                    }
                }
            }
        }
        root.addView(shizukuBtn)

        val accBtn = Button(this).apply {
            text = "ACCESSIBILITY SETTINGS (FALLBACK)"
            textSize = 11f
            setTextColor(LABEL)
            setBackgroundColor(0xFF1A1A1A.toInt())
            setOnClickListener {
                val i = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(i)
            }
        }
        root.addView(accBtn)

        root.addView(sliderRow("FOV", Prefs.FOV, 100, 600, 300, "px"))
        root.addView(sliderRow("AIM SCALE", Prefs.SCALE, 50, 200, 100, "%"))
        root.addView(sliderRow("COOLDOWN", Prefs.COOL, 50, 300, 90, "ms"))

        return root
    }

    private fun isShizukuGranted(): Boolean {
        return try {
            Shizuku.pingBinder() && (Shizuku.isPreV11() ||
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED)
        } catch (_: Throwable) {
            false
        }
    }

    private fun toggleRow(label: String, key: String): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(4))
        }

        val tv = TextView(this).apply {
            text = label
            setTextColor(NEON)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val sw = Switch(this).apply {
            isChecked = prefs.getBoolean(key, false)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean(key, checked).apply()
            }
        }

        row.addView(tv)
        row.addView(sw)
        return row
    }

    private fun sliderRow(
        label: String,
        key: String,
        min: Int,
        max: Int,
        def: Int,
        suffix: String
    ): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val tv = TextView(this).apply {
            text = "$label: ${prefs.getInt(key, def)}$suffix"
            setTextColor(LABEL)
            textSize = 12f
        }

        val bar = SeekBar(this).apply {
            this.max = max - min
            progress = prefs.getInt(key, def) - min
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = p + min
                    tv.text = "$label: $v$suffix"
                    prefs.edit().putInt(key, v).apply()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        box.addView(tv)
        box.addView(bar)
        return box
    }

    private fun startForegroundCompat() {
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Floating Menu", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun buildNotification(): Notification =
        Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("FF Assist")
            .setContentText("Floating panel active")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .build()
}

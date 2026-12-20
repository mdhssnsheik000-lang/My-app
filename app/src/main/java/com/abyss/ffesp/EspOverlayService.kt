package com.abyss.ffesp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager

class EspOverlayService : Service() {

    companion object {
        private const val CHANNEL_ID = "esp_overlay"
        private const val NOTIF_ID = 1002

        @Volatile
        private var instance: EspOverlayService? = null

        fun updateDetections(list: List<Detection>, screenW: Int, screenH: Int) {
            val svc = instance ?: return
            svc.view?.post {
                val v = svc.view ?: return@post
                val prefs = svc.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)

                if (!prefs.getBoolean(Prefs.ESP, false)) {
                    v.setDetections(emptyList(), screenW, screenH)
                    return@post
                }

                v.setDetections(list, screenW, screenH)
                v.closestDetection()?.let { target ->
                    AimDriver.aim(svc, v, target)
                }
            }
        }
    }

    private lateinit var wm: WindowManager
    private var view: OverlayView? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this

        createChannel()
        startForegroundCompat()

        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val v = OverlayView(this)
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        view = v
        wm.addView(v, p)
    }

    override fun onDestroy() {
        instance = null
        try {
            view?.let { wm.removeView(it) }
        } catch (_: Throwable) {
        }
        view = null
        super.onDestroy()
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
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
            NotificationChannel(CHANNEL_ID, "ESP Overlay", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun buildNotification(): Notification =
        Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("FF Assist")
            .setContentText("ESP overlay active")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()
}

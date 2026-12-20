package com.abyss.ffesp

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Path
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import rikka.shizuku.Shizuku

class AimAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: AimAccessibilityService? = null
            private set

        @Volatile
        private var lastSwipeAt = 0L

        fun swipe(cx: Float, cy: Float, tx: Float, ty: Float, dur: Int): Boolean {
            val svc = instance ?: return false
            val now = SystemClock.uptimeMillis()
            if (now - lastSwipeAt < 60) return false
            lastSwipeAt = now

            return try {
                val path = Path().apply {
                    moveTo(cx, cy)
                    lineTo(tx, ty)
                }
                val gesture = GestureDescription.Builder()
                    .addStroke(
                        GestureDescription.StrokeDescription(
                            path,
                            0L,
                            dur.toLong().coerceIn(30, 500)
                        )
                    )
                    .build()
                svc.dispatchGesture(gesture, null, null)
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}
}

object AimDriver {

    @Volatile
    private var lastAimAt = 0L

    fun aim(ctx: Context, v: OverlayView, d: Detection) {
        val prefs = ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(Prefs.AIM, false)) return

        if (v.width == 0 || v.height == 0) return

        val r = v.screenRect(d)
        if (r.width() <= 0f || r.height() <= 0f) return

        val hx = r.centerX()
        val hy = r.top + r.height() * 0.22f

        val cx = v.width / 2f
        val cy = v.height / 2f
        val dx = hx - cx
        val dy = hy - cy

        val fov = prefs.getInt(Prefs.FOV, 300).toFloat()
        if (dx * dx + dy * dy > fov * fov) return

        val now = System.currentTimeMillis()
        val cooldown = prefs.getInt(Prefs.COOL, 90).toLong()
        if (now - lastAimAt < cooldown) return
        lastAimAt = now

        val scale = prefs.getInt(Prefs.SCALE, 100) / 100f
        val tx = (cx + dx * scale).coerceIn(1f, v.width - 1f)
        val ty = (cy + dy * scale).coerceIn(1f, v.height - 1f)

        var sent = false

        if (Shizuku.pingBinder()) {
            try {
                val granted = Shizuku.isPreV11() ||
                    Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED

                if (granted) {
                    val cmd = "input swipe ${cx.toInt()} ${cy.toInt()} " +
                        "${tx.toInt()} ${ty.toInt()} 40"
                    Shizuku.newProcess(arrayOf("sh", "-c", cmd), null, null)
                    sent = true
                }
            } catch (_: Throwable) {
                sent = false
            }
        }

        if (!sent) {
            AimAccessibilityService.swipe(cx, cy, tx, ty, 40)
        }
    }
}

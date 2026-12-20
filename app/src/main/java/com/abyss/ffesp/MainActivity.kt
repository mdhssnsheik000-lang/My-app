package com.abyss.ffesp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import rikka.shizuku.Shizuku

class MainActivity : AppCompatActivity() {

    private lateinit var pm: MediaProjectionManager
    private lateinit var status: TextView

    private val shizukuListener = Shizuku.OnRequestPermissionResultListener { _, result ->
        if (result == PackageManager.PERMISSION_GRANTED) {
            status.text = "shizuku: GRANTED"
            toast("shizuku granted")
        } else {
            status.text = "shizuku: DENIED"
        }
    }

    private val overlayPermLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (Settings.canDrawOverlays(this)) {
            startMenu()
            capLauncher.launch(pm.createScreenCaptureIntent())
        } else {
            toast("overlay permission required")
        }
    }

    private val capLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == RESULT_OK && res.data != null) {
            val svc = Intent(this, CaptureService::class.java).apply {
                action = CaptureService.ACTION_START
                putExtra(CaptureService.EXTRA_RESULT_CODE, res.resultCode)
                putExtra(CaptureService.EXTRA_RESULT_DATA, res.data)
            }
            ContextCompat.startForegroundService(this, svc)
            ContextCompat.startForegroundService(
                this,
                Intent(this, EspOverlayService::class.java)
            )
            startMenu()
            status.text = "engine: RUNNING"
            toast("engine started")
        } else {
            toast("screen capture denied")
        }
    }

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pm = getSystemService(MediaProjectionManager::class.java)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }

        val title = TextView(this).apply {
            text = "FF ASSIST"
            textSize = 24f
            setTextColor(0xFF39FF14.toInt())
            gravity = Gravity.CENTER
        }

        status = TextView(this).apply {
            text = "idle"
            textSize = 14f
            setTextColor(0xFFCCCCCC.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 24)
        }

        val btnStart = Button(this).apply {
            text = "START (OVERLAY + CAPTURE)"
            setOnClickListener { requestStart() }
        }

        val btnShizuku = Button(this).apply {
            text = "GRANT SHIZUKU PERMISSION"
            setOnClickListener { requestShizuku() }
        }

        val btnAcc = Button(this).apply {
            text = "ACCESSIBILITY SETTINGS (FALLBACK)"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        val btnStop = Button(this).apply {
            text = "STOP ALL"
            setOnClickListener { stopAll() }
        }

        root.addView(title)
        root.addView(status)
        root.addView(btnStart)
        root.addView(btnShizuku)
        root.addView(btnAcc)
        root.addView(btnStop)

        setContentView(root)

        try {
            Shizuku.addRequestPermissionResultListener(shizukuListener)
        } catch (_: Throwable) {
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (Settings.canDrawOverlays(this)) {
            startMenu()
        }
    }

    override fun onDestroy() {
        try {
            Shizuku.removeRequestPermissionResultListener(shizukuListener)
        } catch (_: Throwable) {
        }
        super.onDestroy()
    }

    private fun requestStart() {
        if (!Settings.canDrawOverlays(this)) {
            overlayPermLauncher.launch(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        } else {
            capLauncher.launch(pm.createScreenCaptureIntent())
        }
    }

    private fun requestShizuku() {
        try {
            if (!Shizuku.pingBinder()) {
                status.text = "shizuku app not running"
                toast("start Shizuku app first")
                return
            }
            if (Shizuku.isPreV11() ||
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            ) {
                status.text = "shizuku: GRANTED"
            } else {
                Shizuku.requestPermission(100)
            }
        } catch (t: Throwable) {
            status.text = "shizuku error"
        }
    }

    private fun stopAll() {
        stopService(Intent(this, CaptureService::class.java))
        stopService(Intent(this, EspOverlayService::class.java))
        stopService(Intent(this, FloatingMenuService::class.java))
        status.text = "stopped"
        toast("stopped")
    }

    private fun startMenu() {
        if (!Settings.canDrawOverlays(this)) return
        ContextCompat.startForegroundService(
            this,
            Intent(this, FloatingMenuService::class.java)
        )
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}

package com.xauusd.alarm

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        startAlarmService()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            setBackgroundColor(Color.parseColor("#111827"))
        }

        val titleText = TextView(this).apply {
            text = "XAUUSD M5 ALARM"
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        statusText = TextView(this).apply {
            text = "Target: signals/USER123\nStatus: Siap dijalankan"
            textSize = 15f
            setTextColor(Color.parseColor("#D1D5DB"))
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 40)
        }

        val btnStart = Button(this).apply {
            text = "Mulai Pantau Sinyal"
            setBackgroundColor(Color.parseColor("#16A34A"))
            setTextColor(Color.WHITE)
            setPadding(32, 24, 32, 24)
            setOnClickListener {
                ensurePermissionAndStart()
            }
        }

        val btnStopAlarm = Button(this).apply {
            text = "Matikan Alarm"
            setBackgroundColor(Color.parseColor("#DC2626"))
            setTextColor(Color.WHITE)
            setPadding(32, 24, 32, 24)
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 24
            }
            layoutParams = params
            setOnClickListener {
                val stopIntent = Intent(this@MainActivity, AlarmService::class.java).apply {
                    action = AlarmService.ACTION_STOP_ALARM
                }
                startService(stopIntent)
                statusText.text = "Target: signals/USER123\nStatus: Alarm dimatikan (service tetap aktif)"
            }
        }

        val startParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        btnStart.layoutParams = startParams

        layout.addView(titleText)
        layout.addView(statusText)
        layout.addView(btnStart)
        layout.addView(btnStopAlarm)

        setContentView(layout)
        ensurePermissionAndStart()
    }

    private fun ensurePermissionAndStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

            if (!granted) {
                requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        startAlarmService()
    }

    private fun startAlarmService() {
        val intent = Intent(this, AlarmService::class.java)
        ContextCompat.startForegroundService(this, intent)
        statusText.text = "Target: signals/USER123\nStatus: Foreground Service aktif (tetap jalan saat layar lock)"
    }
}

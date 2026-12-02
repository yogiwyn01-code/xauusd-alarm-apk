package com.xauusd.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class AlarmService : Service() {

    companion object {
        const val CHANNEL_ID = "xauusd_alarm_channel"
        const val NOTIF_ID = 101
        const val ACTION_STOP_ALARM = "com.xauusd.alarm.STOP_ALARM"
        const val DB_SIGNAL_URL =
            "https://alaram-macd-ema25-default-rtdb.asia-southeast1.firebasedatabase.app/signals/USER123.json"
        const val PREFS_NAME = "xauusd_alarm_prefs"
        const val KEY_LAST_TIME = "last_signal_time"
    }

    private val serviceScope = CoroutineScope(Dispatchers.IO + Job())
    private var mediaPlayer: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var isAlarmPlaying = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        acquireWakeLock()
        startForeground(NOTIF_ID, buildNotification("Memantau sinyal XAUUSD M5..."))
        startPollingLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_ALARM) {
            stopAlarmSound()
            updateNotification("Alarm dimatikan. Memantau sinyal XAUUSD M5...")
        }
        return START_STICKY
    }

    private fun startPollingLoop() {
        serviceScope.launch {
            while (isActive) {
                try {
                    checkSignalOnce()
                } catch (_: Exception) {
                }
                delay(3000L)
            }
        }
    }

    private fun checkSignalOnce() {
        val conn = (URL(DB_SIGNAL_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5000
            readTimeout = 5000
        }

        try {
            if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                if (body.isBlank() || body == "null") return

                val json = JSONObject(body)
                val timeVal = json.optLong("time", -1L)
                val modeVal = json.optString("mode", "").trim().replace("\"", "")
                val symbolVal = json.optString("symbol", "XAUUSD")
                val tfVal = json.optString("tf", "M5")
                val signalVal = json.optString("signal", "")
                val priceVal = json.optString("price", "")
                val emaVal = json.optString("ema25", "")

                val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val lastTime = prefs.getLong(KEY_LAST_TIME, -1L)

                if (timeVal > 0L && timeVal != lastTime && modeVal.equals("ALARM", ignoreCase = true)) {
                    prefs.edit().putLong(KEY_LAST_TIME, timeVal).apply()
                    val infoText = "$symbolVal $tfVal $signalVal | Harga: $priceVal | EMA25: $emaVal"
                    updateNotification("SINYAL MASUK: $infoText")
                    playAlarmSound()
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun playAlarmSound() {
        if (isAlarmPlaying) return
        try {
            val alertUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(applicationContext, alertUri)
                isLooping = true
                prepare()
                start()
            }
            isAlarmPlaying = true
        } catch (_: Exception) {
            isAlarmPlaying = false
        }
    }

    private fun stopAlarmSound() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
            isAlarmPlaying = false
        }
    }

    private fun acquireWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "XauusdAlarm:WakeLock").apply {
                acquire(10 * 60 * 60 * 1000L)
            }
        } catch (_: Exception) {
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "XAUUSD Signal Alarm",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifikasi dan alarm sinyal XAUUSD"
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pendingOpen = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, AlarmService::class.java).apply {
            action = ACTION_STOP_ALARM
        }
        val pendingStop = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("XAUUSD Alarm Aktif")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentIntent(pendingOpen)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Matikan Alarm", pendingStop)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(contentText: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIF_ID, buildNotification(contentText))
    }

    override fun onDestroy() {
        stopAlarmSound()
        try {
            wakeLock?.let { if (it.isHeld) it.release() }
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

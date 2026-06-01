package com.example.recapexercise

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat

/**
 * ForegroundService — a "foreground" Service (android.app.Service).
 *
 * A foreground service performs operations that are noticeable to the user and
 * MUST display a persistent notification while running. It has higher priority
 * than background services and is less likely to be killed by the system.
 *
 * Lifecycle overview:
 *   onCreate()        → called once when the Service is created.
 *   onStartCommand()  → MUST call startForeground() here, as early as possible
 *                        (within 5 seconds on API 26+, or ANR may result).
 *   onDestroy()       → called when stopSelf() / stopService() is invoked;
 *                        system removes the foreground notification automatically.
 *   onBind()          → returns null (not a bound service).
 */
class ForegroundService : Service() {

    companion object {
        private const val TAG = "ForegroundService"
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "foreground_service_channel"
        private const val CHANNEL_NAME = "Foreground Service Channel"
    }

    @Volatile
    private var isRunning = false

    /**
     * onCreate() — called once when the Service object is first created.
     * Thread context: MAIN thread.
     */
    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "onCreate() — ForegroundService created on MAIN thread")
        createNotificationChannel()
    }

    /**
     * onStartCommand() — called every time startService() is invoked.
     * Thread context: MAIN thread.
     *
     * IMPORTANT: startForeground() is called here immediately to promote this
     * service to foreground status before doing any work. Failing to call it
     * quickly results in a ForegroundServiceDidNotStartInTimeException (API 31+).
     */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "onStartCommand() — calling startForeground() immediately")
        isRunning = true

        // Build initial notification — must exist before calling startForeground()
        val notification = buildNotification(count = 0)

        // startForeground(): promotes this service to foreground status,
        // associates the notification, and makes it visible in the status bar.
        startForeground(NOTIFICATION_ID, notification)

        // Offload the counting loop to a background thread.
        // Service methods run on MAIN thread — blocking here would freeze the UI.
        Thread {
            // Background thread context
            val notificationManager =
                getSystemService(NOTIFICATION_SERVICE) as NotificationManager

            for (count in 1..10) {
                if (!isRunning) break

                Log.d(TAG, "ForegroundService count: $count (background thread)")

                // Update the notification content text with the current count.
                // notify() replaces the existing notification (same NOTIFICATION_ID).
                val updatedNotification = buildNotification(count)
                notificationManager.notify(NOTIFICATION_ID, updatedNotification)

                try {
                    Thread.sleep(1000L)
                } catch (e: InterruptedException) {
                    Log.d(TAG, "Thread interrupted: ${e.message}")
                    break
                }
            }

            // Counting finished — stop the foreground service
            if (isRunning) {
                Log.d(TAG, "Counting complete — stopping foreground service")
                stopSelf()
            }
        }.start()

        return START_NOT_STICKY
    }

    /**
     * onBind() — not used; ForegroundService is a started service only.
     * Thread context: MAIN thread.
     */
    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * onDestroy() — called when the service is stopping.
     * Thread context: MAIN thread.
     *
     * The system automatically removes the foreground notification when
     * stopForeground(true) or stopSelf() is called from a foreground service.
     */
    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        Log.d(TAG, "onDestroy() — ForegroundService stopped")
    }

    /**
     * Creates the required NotificationChannel for API 26+ (Android 8.0 Oreo).
     * On older APIs, NotificationChannel does not exist — the Build.VERSION check
     * ensures backward compatibility.
     */
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW  // Low: no sound, appears in shade
            ).apply {
                description = "Shows counting progress for ForegroundService demo"
            }
            val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
            Log.d(TAG, "NotificationChannel created (API 26+ required)")
        }
    }

    /** Builds a notification with the current count displayed as content text. */
    private fun buildNotification(count: Int) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Foreground Service Running")
            .setContentText(if (count == 0) "Starting…" else "Count: $count / 10")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)   // Don't re-alert on every update()
            .setOngoing(true)         // Cannot be dismissed by the user while service runs
            .build()
}

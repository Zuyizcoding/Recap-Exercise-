package com.example.recapexercise

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import androidx.localbroadcastmanager.content.LocalBroadcastManager

/**
 * BackgroundService — a "started" Service (android.app.Service).
 *
 * Lifecycle overview:
 *   onCreate()        → called once when the Service object is first created.
 *   onStartCommand()  → called every time startService() is invoked.
 *   onDestroy()       → called when stopService() / stopSelf() is invoked.
 *   onBind()          → not used here; returns null (not a bound service).
 *
 * Threading:
 *   Services run on the MAIN thread by default. All heavy work must be
 *   offloaded to a background thread — here we use a plain Thread{}.
 */
class BackgroundService : Service() {

    companion object {
        private const val TAG = "BackgroundService"

        /** Broadcast action that the Activity listens for. */
        const val ACTION_COUNT_UPDATE = "ACTION_COUNT_UPDATE"

        /** Intent extra key carrying the current count value (Int). */
        const val EXTRA_COUNT = "count"
    }

    /**
     * Flag used to gracefully stop the counting loop when the service
     * is destroyed (stopService() called from Activity).
     */
    @Volatile
    private var isRunning = false

    /**
     * onCreate() — Service lifecycle: called once when the Service is first created.
     * Thread context: MAIN thread.
     */
    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "onCreate() — Service created on MAIN thread")
    }

    /**
     * onStartCommand() — Service lifecycle: called every time startService() is invoked.
     * Thread context: MAIN thread.
     *
     * @param intent  The Intent supplied to startService().
     * @param flags   Additional data about this start request.
     * @param startId A unique integer representing this specific request to start.
     * @return START_NOT_STICKY: if the system kills the service, do NOT restart it.
     */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "onStartCommand() — starting background counting thread")
        isRunning = true

        // Offload the counting loop to a background thread.
        // Services run on the MAIN thread; blocking work MUST be moved off it.
        Thread {
            // Background thread context
            for (count in 1..10) {
                if (!isRunning) break  // Honour stop request immediately

                Log.d(TAG, "Count: $count (background thread)")

                // Broadcast current count to any registered receivers (e.g. MainActivity)
                val broadcastIntent = Intent(ACTION_COUNT_UPDATE).apply {
                    putExtra(EXTRA_COUNT, count)
                }
                // LocalBroadcastManager is process-local and more efficient than
                // system-wide broadcasts for intra-app communication.
                LocalBroadcastManager.getInstance(this).sendBroadcast(broadcastIntent)

                try {
                    Thread.sleep(1000L)  // 1 second interval between counts
                } catch (e: InterruptedException) {
                    Log.d(TAG, "Background thread interrupted: ${e.message}")
                    break
                }
            }

            // Counting finished naturally — stop the service
            if (isRunning) {
                Log.d(TAG, "Counting complete — calling stopSelf()")
                stopSelf()
            }
        }.start()

        // START_NOT_STICKY: do not recreate the service if killed while no pending intents
        return START_NOT_STICKY
    }

    /**
     * onBind() — Service lifecycle: called when a component tries to bind.
     * Thread context: MAIN thread.
     *
     * BackgroundService is a "started" (not bound) service, so we return null.
     */
    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * onDestroy() — Service lifecycle: called when the service is stopping.
     * Thread context: MAIN thread.
     *
     * Set isRunning = false so the background thread exits its loop cleanly.
     */
    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        Log.d(TAG, "onDestroy() — Service stopped, background thread will exit")
    }
}

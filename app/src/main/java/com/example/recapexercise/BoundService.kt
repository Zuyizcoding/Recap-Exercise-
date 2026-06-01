package com.example.recapexercise

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.util.Log

/**
 * BoundService — a "bound" Service (android.app.Service).
 *
 * A bound service allows components (e.g. Activities) to bind to it, call methods
 * on it directly through a Binder interface, and receive results synchronously.
 * It lives as long as at least one component is bound to it.
 *
 * Lifecycle overview:
 *   onCreate()   → called once when the Service object is created.
 *   onBind()     → called when the first client binds; returns our IBinder.
 *   onUnbind()   → called when ALL clients have unbound.
 *   onRebind()   → called if a client binds again after onUnbind(); only fires
 *                   if onUnbind() returned true.
 *   onDestroy()  → called when the service is no longer needed.
 *
 * Threading: All lifecycle callbacks run on the MAIN thread.
 */
class BoundService : Service() {

    companion object {
        private const val TAG = "BoundService"
    }

    /** Internal counter — incremented each time a client queries getCount(). */
    private var count: Int = 0

    /**
     * CountBinder — inner class that extends Binder.
     *
     * Because BoundService runs in the SAME process as the Activity, we can
     * return a Binder subclass that exposes service methods directly.
     * (For cross-process communication, AIDL or Messenger would be used instead.)
     */
    inner class CountBinder : Binder() {
        /**
         * getService() — returns the BoundService instance so the client
         * can call any public method on it directly.
         */
        fun getService(): BoundService = this@BoundService
    }

    /** Cached Binder instance; reused across multiple bind() calls. */
    private val binder = CountBinder()

    /**
     * onCreate() — Service lifecycle: called once when created.
     * Thread context: MAIN thread.
     */
    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "onCreate() — BoundService created on MAIN thread")
    }

    /**
     * onBind() — Service lifecycle: called when a client calls bindService().
     * Thread context: MAIN thread.
     *
     * MUST return a non-null IBinder for the client to receive in
     * ServiceConnection.onServiceConnected(). We return our CountBinder instance.
     *
     * @param intent The Intent used to bind (passed from bindService()).
     * @return The IBinder interface clients use to interact with the service.
     */
    override fun onBind(intent: Intent?): IBinder {
        Log.d(TAG, "onBind() — client bound, returning CountBinder")
        return binder
    }

    /**
     * onUnbind() — Service lifecycle: called when ALL clients have called
     * unbindService() or have been destroyed.
     * Thread context: MAIN thread.
     *
     * @return true to allow onRebind() if a new client binds later;
     *         false (default) means onBind() will be called for the next client.
     */
    override fun onUnbind(intent: Intent?): Boolean {
        Log.d(TAG, "onUnbind() — all clients unbound")
        return false
    }

    /**
     * onDestroy() — Service lifecycle: called when the service is no longer needed.
     * Thread context: MAIN thread.
     *
     * A bound service with no started calls is destroyed automatically when all
     * clients unbind (and onUnbind() returned false).
     */
    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "onDestroy() — BoundService destroyed")
    }

    // ─── Public API exposed through CountBinder ───────────────────────────────

    /**
     * getCount() — returns an incrementing counter value.
     *
     * Called by the Activity via the Binder after a successful bind.
     * Runs on whatever thread the caller invokes it from (typically MAIN).
     */
    fun getCount(): Int {
        count++
        Log.d(TAG, "getCount() called → returning $count")
        return count
    }
}

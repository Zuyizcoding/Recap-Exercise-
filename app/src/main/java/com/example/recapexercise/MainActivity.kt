package com.example.recapexercise

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.os.AsyncTask
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.example.recapexercise.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * MainActivity — the single entry-point Activity for this demo app.
 *
 * Demonstrates:
 *   1. BackgroundService  — started service with LocalBroadcast progress updates
 *   2. ForegroundService  — foreground service with persistent notification
 *   3. BoundService       — bound service with direct method call via Binder
 *   4. AsyncTask          — deprecated background task (educational demo)
 *   5. Coroutines         — lifecycleScope with Dispatchers.IO + Main
 */
class MainActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "MainActivity"
    }

    // ─── View Binding ─────────────────────────────────────────────────────────
    private lateinit var binding: ActivityMainBinding

    // ─── BackgroundService state ──────────────────────────────────────────────
    /** Whether the BackgroundService is currently running (toggle state). */
    private var bgServiceRunning = false

    /**
     * BroadcastReceiver that listens for ACTION_COUNT_UPDATE intents sent by
     * BackgroundService via LocalBroadcastManager.
     * Registered in onResume(), unregistered in onPause() to match Activity lifecycle.
     */
    private val countReceiver = object : BroadcastReceiver() {
        /**
         * onReceive() — called on the MAIN thread each time a broadcast arrives.
         * Safe to update UI directly here.
         */
        override fun onReceive(context: Context, intent: Intent) {
            val count = intent.getIntExtra(BackgroundService.EXTRA_COUNT, -1)
            Log.d(TAG, "Broadcast received: count = $count")
            // Update TextView with the latest count from BackgroundService
            binding.tvOutput.append("\n[BackgroundService] Count: $count")
        }
    }

    // ─── BoundService state ───────────────────────────────────────────────────
    /** Whether the Activity is currently bound to BoundService. */
    private var isBound = false

    /** Reference to BoundService, available only while bound. */
    private var boundService: BoundService? = null

    /**
     * ServiceConnection callbacks called by the Android system when the bind/unbind
     * lifecycle changes. Both callbacks run on the MAIN thread.
     */
    private val serviceConnection = object : ServiceConnection {

        /**
         * onServiceConnected() — called by the system when the connection to the
         * service has been established (bindService() succeeded).
         * Thread context: MAIN thread.
         *
         * @param name    The component name of the connected service.
         * @param binder  The IBinder returned by BoundService.onBind().
         */
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            Log.d(TAG, "onServiceConnected() — BoundService connected")
            // Cast the IBinder to our concrete CountBinder type (same-process only)
            val countBinder = binder as BoundService.CountBinder
            boundService = countBinder.getService()
            isBound = true

            // Immediately query the service and display the result
            val count = boundService?.getCount() ?: 0
            binding.tvOutput.append("\n[BoundService] Bound! getCount() = $count")
            binding.btnBind.text = "Unbind from Service"
        }

        /**
         * onServiceDisconnected() — called only if the SERVICE PROCESS CRASHES or
         * is killed by the system. NOT called on normal unbindService(). Clean up here.
         * Thread context: MAIN thread.
         */
        override fun onServiceDisconnected(name: ComponentName) {
            Log.d(TAG, "onServiceDisconnected() — connection lost unexpectedly")
            boundService = null
            isBound = false
            binding.btnBind.text = "Bind to Service"
            binding.tvOutput.append("\n[BoundService] Disconnected unexpectedly")
        }
    }

    // ─── Activity Lifecycle ───────────────────────────────────────────────────

    /**
     * onCreate() — Activity lifecycle: called once when the Activity is first created.
     * Thread context: MAIN thread.
     *
     * Sets up UI, launches AsyncTask and Coroutine concurrently.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupButtonListeners()

        // ── 4. AsyncTask ──────────────────────────────────────────────────────
        // AsyncTask is deprecated since Android API 30 (R) because it can cause
        // memory leaks and its error-prone lifecycle is tied to the Activity.
        // Shown here for educational demonstration; use Coroutines in production.
        //
        // Executes automatically on onCreate() — no button press required.
        // doInBackground() runs on a background thread from AsyncTask's thread pool.
        // onPreExecute() and onPostExecute() run on the MAIN thread.
        @Suppress("DEPRECATION")
        MyAsyncTask().execute()

        // ── 5. Coroutine (lifecycleScope) ─────────────────────────────────────
        // lifecycleScope is scoped to this Activity's lifecycle: automatically
        // cancelled when the Activity is destroyed, preventing memory leaks.
        //
        // Launches immediately after AsyncTask.execute() — both run CONCURRENTLY.
        // This demonstrates that Coroutines and AsyncTask operate independently.
        lifecycleScope.launch(Dispatchers.IO) {
            // Dispatchers.IO: runs on a background thread pool optimised for I/O
            Log.d(TAG, "Coroutine started on IO dispatcher (background thread)")
            delay(1000L)  // Non-blocking 1-second delay (vs Thread.sleep in AsyncTask)

            // withContext(Main): suspends the coroutine and resumes on MAIN thread
            withContext(Dispatchers.Main) {
                // MAIN thread context — safe to update UI here
                Log.d(TAG, "Coroutine resumed on Main dispatcher — updating UI")
                binding.tvOutput.append("\n[Coroutine] Coroutine result: done")
            }
        }
    }

    /**
     * onResume() — Activity lifecycle: called when the Activity becomes visible.
     * Thread context: MAIN thread.
     *
     * Register the BroadcastReceiver so we receive BackgroundService updates
     * only while the Activity is in the foreground (resumed state).
     */
    override fun onResume() {
        super.onResume()
        val filter = IntentFilter(BackgroundService.ACTION_COUNT_UPDATE)
        LocalBroadcastManager.getInstance(this).registerReceiver(countReceiver, filter)
        Log.d(TAG, "onResume() — BroadcastReceiver registered")
    }

    /**
     * onPause() — Activity lifecycle: called when the Activity loses foreground focus.
     * Thread context: MAIN thread.
     *
     * Unregister the BroadcastReceiver to avoid receiving updates while in the
     * background and to prevent memory leaks / dead receiver callbacks.
     */
    override fun onPause() {
        super.onPause()
        LocalBroadcastManager.getInstance(this).unregisterReceiver(countReceiver)
        Log.d(TAG, "onPause() — BroadcastReceiver unregistered")
    }

    /**
     * onDestroy() — Activity lifecycle: called when the Activity is finishing.
     * Thread context: MAIN thread.
     *
     * Unbind from BoundService if still bound to avoid ServiceConnection leaks.
     */
    override fun onDestroy() {
        super.onDestroy()
        if (isBound) {
            unbindService(serviceConnection)
            isBound = false
            Log.d(TAG, "onDestroy() — unbound from BoundService")
        }
    }

    // ─── Button Setup ─────────────────────────────────────────────────────────

    private fun setupButtonListeners() {

        // ── Button 1: Toggle BackgroundService ────────────────────────────────
        binding.btnBackground.setOnClickListener {
            if (bgServiceRunning) {
                // Stop the running BackgroundService
                stopService(Intent(this, BackgroundService::class.java))
                bgServiceRunning = false
                binding.btnBackground.text = "Start Background Task"
                binding.tvOutput.append("\n[BackgroundService] Stopped")
                Log.d(TAG, "BackgroundService stopped")
            } else {
                // Start BackgroundService — onStartCommand() will be called
                startService(Intent(this, BackgroundService::class.java))
                bgServiceRunning = true
                binding.btnBackground.text = "Stop Background Task"
                binding.tvOutput.append("\n[BackgroundService] Started…")
                Log.d(TAG, "BackgroundService started")
            }
        }

        // ── Button 2: Start ForegroundService ─────────────────────────────────
        // Each tap starts (or re-starts) the ForegroundService. The service
        // manages its own lifecycle via stopSelf() after counting to 10.
        binding.btnForeground.setOnClickListener {
            startService(Intent(this, ForegroundService::class.java))
            binding.tvOutput.append("\n[ForegroundService] Started — check notification!")
            Log.d(TAG, "ForegroundService started")
        }

        // ── Button 3: Toggle BoundService bind/unbind ─────────────────────────
        binding.btnBind.setOnClickListener {
            if (isBound) {
                // unbindService() triggers ServiceConnection.onServiceDisconnected()
                // if the service crashes, but NOT if we voluntarily unbind.
                unbindService(serviceConnection)
                isBound = false
                boundService = null
                binding.btnBind.text = "Bind to Service"
                binding.tvOutput.append("\n[BoundService] Unbound")
                Log.d(TAG, "Unbound from BoundService")
            } else {
                // bindService() asynchronously establishes the connection;
                // BIND_AUTO_CREATE creates the service if it's not running.
                val intent = Intent(this, BoundService::class.java)
                bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
                binding.tvOutput.append("\n[BoundService] Binding…")
                Log.d(TAG, "Binding to BoundService…")
            }
        }
    }

    // ─── AsyncTask Inner Class ────────────────────────────────────────────────

    /**
     * MyAsyncTask — demonstrates the (deprecated) AsyncTask API.
     *
     * AsyncTask is deprecated since API 30 (Android 11) because:
     *   - It can cause memory leaks when referencing outer Activity context.
     *   - Its lifecycle is not tied to the Activity lifecycle correctly.
     *   - Kotlin Coroutines are the recommended replacement.
     *
     * Shown here for educational purposes as required by this exercise.
     *
     * Thread model:
     *   onPreExecute()   → MAIN thread (before background work)
     *   doInBackground() → BACKGROUND thread (from AsyncTask's thread pool)
     *   onPostExecute()  → MAIN thread (after background work completes)
     */
    @Suppress("DEPRECATION")  // AsyncTask deprecated in API 30; kept for educational demo
    private inner class MyAsyncTask : AsyncTask<Void, Void, String>() {

        /**
         * onPreExecute() — runs on the MAIN thread BEFORE doInBackground().
         * Use to set up UI state (show loading indicator, disable buttons, etc.)
         */
        override fun onPreExecute() {
            Log.d(TAG, "AsyncTask.onPreExecute() — MAIN thread — showing ProgressBar")
            // Show the ProgressBar while background work is in progress
            binding.progressBar.visibility = View.VISIBLE
            binding.tvOutput.append("\n[AsyncTask] Starting background calculation…")
        }

        /**
         * doInBackground() — runs on a BACKGROUND thread from AsyncTask's pool.
         * Must NOT touch UI here. Returns the result to onPostExecute().
         *
         * @param params Vararg Void params (unused; AsyncTask<Void, Void, String>)
         * @return String result passed to onPostExecute()
         */
        override fun doInBackground(vararg params: Void?): String {
            Log.d(TAG, "AsyncTask.doInBackground() — BACKGROUND thread — simulating work")
            // Simulate a 1-second background computation (e.g. network call, DB read)
            Thread.sleep(1000L)
            return "AsyncTask result: calculation complete"
        }

        /**
         * onPostExecute() — runs on the MAIN thread AFTER doInBackground() returns.
         * Safe to update UI here with the result.
         *
         * @param result The String returned by doInBackground()
         */
        override fun onPostExecute(result: String) {
            Log.d(TAG, "AsyncTask.onPostExecute() — MAIN thread — result: $result")
            // Hide ProgressBar and display result in TextView
            binding.progressBar.visibility = View.GONE
            binding.tvOutput.append("\n[AsyncTask] $result")
        }
    }
}

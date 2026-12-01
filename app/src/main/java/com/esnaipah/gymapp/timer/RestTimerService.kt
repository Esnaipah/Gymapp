package com.esnaipah.gymapp.timer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.esnaipah.gymapp.MainActivity
import com.esnaipah.gymapp.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Servei en primer pla del descans. Mostra un compte enrere a la notificació i, en acabar,
 * vibra i publica un avís. Manté un "wakelock" parcial només durant el descans perquè
 * l'avís arribi a temps encara que la pantalla estigui apagada.
 */
class RestTimerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> { finish(); return START_NOT_STICKY }
            ACTION_EXTEND -> RestTimer.extend(this, 30)
            ACTION_SKIP -> { RestTimer.set(null); finish(); return START_NOT_STICKY }
        }
        val s = RestTimer.state.value
        if (s == null) { finish(); return START_NOT_STICKY }
        ensureChannels(this)
        ServiceCompat.startForeground(
            this, NOTIF_RUNNING, runningNotification(s),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )
        acquireWakeLock(s.remainingMs() + 15_000)
        job?.cancel()
        job = scope.launch {
            while (true) {
                val cur = RestTimer.state.value ?: break
                val left = cur.remainingMs()
                if (left <= 0) {
                    RestTimer.set(null)
                    alarm()
                    break
                }
                delay(minOf(left, 1000L))
            }
            finish()
        }
        return START_NOT_STICKY
    }

    private fun runningNotification(s: RestState): Notification {
        val wallEnd = System.currentTimeMillis() + s.remainingMs()
        return NotificationCompat.Builder(this, CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(getString(R.string.rest_notification_title))
            .setContentText(s.label)
            .setWhen(wallEnd)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setShowWhen(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp())
            .addAction(0, getString(R.string.rest_add_30), action(ACTION_EXTEND, 1))
            .addAction(0, getString(R.string.rest_skip), action(ACTION_SKIP, 2))
            .build()
    }

    private fun alarm() {
        vibrate()
        val n = NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(getString(R.string.rest_done_title))
            .setContentText(getString(R.string.rest_done_text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setTimeoutAfter(60_000)
            .setContentIntent(openApp())
            .build()
        runCatching { getSystemService(NotificationManager::class.java).notify(NOTIF_DONE, n) }
    }

    private fun vibrate() {
        val pattern = longArrayOf(0, 450, 200, 450, 200, 700)
        val vib: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        runCatching { vib?.vibrate(VibrationEffect.createWaveform(pattern, -1)) }
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(a: String, code: Int): PendingIntent = PendingIntent.getService(
        this, code, Intent(this, RestTimerService::class.java).setAction(a),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun acquireWakeLock(ms: Long) {
        releaseWakeLock()
        val pm = getSystemService(PowerManager::class.java) ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gymapp:rest").apply {
            setReferenceCounted(false)
            acquire(ms.coerceIn(5_000, 30 * 60_000))
        }
    }

    private fun releaseWakeLock() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
    }

    private fun finish() {
        job?.cancel()
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.esnaipah.gymapp.rest.START"
        const val ACTION_STOP = "com.esnaipah.gymapp.rest.STOP"
        const val ACTION_EXTEND = "com.esnaipah.gymapp.rest.EXTEND"
        const val ACTION_SKIP = "com.esnaipah.gymapp.rest.SKIP"
        private const val CHANNEL_RUNNING = "rest_running"
        private const val CHANNEL_DONE = "rest_done"
        private const val NOTIF_RUNNING = 10
        private const val NOTIF_DONE = 11

        fun ensureChannels(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_RUNNING, ctx.getString(R.string.channel_rest_running), NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_DONE, ctx.getString(R.string.channel_rest_done), NotificationManager.IMPORTANCE_HIGH).apply {
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 450, 200, 450, 200, 700)
                }
            )
        }

        /** Per a SystemClock en proves. */
        internal fun now() = SystemClock.elapsedRealtime()
    }
}

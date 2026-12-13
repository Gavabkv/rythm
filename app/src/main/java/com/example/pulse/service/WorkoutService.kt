package com.example.pulse.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.pulse.MainActivity
import com.example.pulse.PulseApplication
import com.example.pulse.R
import com.example.pulse.WorkoutEngine
import com.example.pulse.workout.PaceFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class WorkoutService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private val settings get() = (application as com.example.pulse.PulseApplication).pulseEngine.settings
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var updateJob: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val engine = (application as PulseApplication).workoutEngine
        when (intent?.action) {
            ACTION_TOGGLE_PAUSE -> {
                if (engine.runner.value?.finished == false) {
                    engine.togglePause()
                    updateNotification(engine)
                    return START_STICKY
                }
                shutdown()
                return START_NOT_STICKY
            }
            ACTION_FINISH -> {
                if (engine.runner.value?.finished == false) engine.finish()
                shutdown()
                return START_NOT_STICKY
            }
        }

        val type = foregroundType()
        if (type == 0 && Build.VERSION.SDK_INT >= 29) {
            stopSelf()
            return START_NOT_STICKY
        }
        createChannel()
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(engine), type)

        // После перезапуска процесса (START_STICKY) тренировки может уже не быть.
        val runner = engine.runner.value
        if (runner == null || runner.finished) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (wakeLock == null) {
            val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pulse:workout")
        }
        // Лок живёт, пока идёт тренировка: берём с таймаутом и продлеваем в цикле обновлений,
        // чтобы зависший сервис не держал WakeLock вечно.
        refreshWakeLock()
        startUpdates(engine)
        return START_STICKY
    }

    override fun onDestroy() {
        updateJob?.cancel()
        updateJob = null
        scope.cancel()
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun refreshWakeLock() {
        val lock = wakeLock ?: return
        if (!lock.isHeld) {
            try {
                lock.acquire(WAKE_LOCK_TIMEOUT_MS)
            } catch (_: Exception) {
                // Двойной acquire при гонке остановки — не фатально.
            }
        }
    }

    // Отписка от уведомления до stopSelf: иначе последний notify может «пережить» сервис.
    private fun shutdown() {
        updateJob?.cancel()
        updateJob = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(NOTIFICATION_ID)
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startUpdates(engine: WorkoutEngine) {
        if (updateJob != null) return
        updateJob = scope.launch {
            while (isActive) {
                if (engine.runner.value?.finished != false) {
                    shutdown()
                    break
                }
                updateNotification(engine)
                refreshWakeLock()
                delay(1000)
            }
        }
    }

    private fun updateNotification(engine: WorkoutEngine) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { manager.notify(NOTIFICATION_ID, buildNotification(engine)) }
    }

    private fun buildNotification(engine: WorkoutEngine): Notification {
        val runner = engine.runner.value
        val stats = engine.stats.value.total
        val paused = runner?.paused == true
        val elapsedSec = (stats.elapsedMs / 1000).toInt()
        val distanceKm = PaceFormat.decimal(stats.distanceMeters / 1000.0, 2)
        val interval = runner?.workout?.intervals?.getOrNull(runner.index)
        val intervalLabel = if (runner != null && interval != null) {
            settings.localizedString(
                    com.example.pulse.R.string.svc_interval_format,
                    runner.index + 1, runner.workout.intervals.size
                )
        } else {
            null
        }
        val text = buildList {
            if (paused) add(settings.localizedString(com.example.pulse.R.string.ui_pauza))
            add(PaceFormat.format(elapsedSec))
            add(settings.localizedString(com.example.pulse.R.string.km_value_format, distanceKm))
            intervalLabel?.let(::add)
        }.joinToString(" · ")

        val toggle = PendingIntent.getService(
            this, REQUEST_TOGGLE,
            Intent(this, WorkoutService::class.java).setAction(ACTION_TOGGLE_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val finish = PendingIntent.getService(
            this, REQUEST_FINISH,
            Intent(this, WorkoutService::class.java).setAction(ACTION_FINISH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(runner?.workout?.name ?: settings.localizedString(com.example.pulse.R.string.svc_workout_running))
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(
                PendingIntent.getActivity(
                    this, 0, Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE
                )
            )
            .addAction(
                if (paused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                if (paused) settings.localizedString(com.example.pulse.R.string.btn_resume) else settings.localizedString(com.example.pulse.R.string.ui_pauza),
                toggle
            )
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, settings.localizedString(com.example.pulse.R.string.ui_zavershit), finish)
            .build()
    }

    private fun foregroundType(): Int {
        if (Build.VERSION.SDK_INT < 29) return 0
        var type = 0
        if (granted(Manifest.permission.ACCESS_FINE_LOCATION)) {
            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        }
        if (Build.VERSION.SDK_INT < 31 || granted(Manifest.permission.BLUETOOTH_CONNECT)) {
            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        }
        return type
    }

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun createChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, settings.localizedString(com.example.pulse.R.string.ui_trenirovka), NotificationManager.IMPORTANCE_LOW)
        )
    }

    companion object {
        private const val CHANNEL_ID = "workout"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_TOGGLE_PAUSE = "com.example.pulse.action.TOGGLE_PAUSE"
        private const val ACTION_FINISH = "com.example.pulse.action.FINISH"
        private const val REQUEST_TOGGLE = 10
        private const val REQUEST_FINISH = 11
        private const val WAKE_LOCK_TIMEOUT_MS = 12L * 60 * 60 * 1000

        fun start(context: Context) {
            val hasLocation = ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val hasBt = Build.VERSION.SDK_INT < 31 || ContextCompat.checkSelfPermission(
                context, Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasLocation && !hasBt) return
            ContextCompat.startForegroundService(context, Intent(context, WorkoutService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WorkoutService::class.java))
        }
    }
}

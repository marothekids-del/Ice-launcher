package com.example.core.service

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
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Foreground keep-alive service holding a PARTIAL_WAKE_LOCK and an ongoing notification
 * with an "Exit" action so the app stays active until the user explicitly exits from notifications
 * or disables WakeLock in Settings.
 */
class IceWakeLockService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_EXIT -> {
                releaseWakeLock()
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                _isWakeLockActive.value = false
                _exitRequested.tryEmit(Unit)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_RELEASE_ONLY -> {
                releaseWakeLock()
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                _isWakeLockActive.value = false
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                ensureNotificationChannel()
                val notification = buildNotification()
                val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                } else {
                    0
                }
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
                acquireWakeLock()
                _isWakeLockActive.value = true
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        releaseWakeLock()
        _isWakeLockActive.value = false
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKELOCK_TAG).apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
            // Safe guard if already released by system
        } finally {
            wakeLock = null
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.wakelock_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.wakelock_notif_text)
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            REQ_OPEN,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val exitIntent = Intent(this, IceWakeLockService::class.java).apply {
            action = ACTION_EXIT
        }
        val exitPending = PendingIntent.getService(
            this,
            REQ_EXIT,
            exitIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.wakelock_notif_title))
            .setContentText(getString(R.string.wakelock_notif_text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPending)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.wakelock_action_exit),
                exitPending
            )
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "ice_wakelock_channel"
        private const val NOTIFICATION_ID = 4107
        private const val WAKELOCK_TAG = "ICELauncher::SessionWakeLock"
        private const val REQ_OPEN = 100
        private const val REQ_EXIT = 101

        const val ACTION_START = "com.example.action.WAKELOCK_START"
        const val ACTION_RELEASE_ONLY = "com.example.action.WAKELOCK_RELEASE"
        const val ACTION_EXIT = "com.example.action.APP_EXIT"

        private val _isWakeLockActive = MutableStateFlow(false)
        val isWakeLockActive: StateFlow<Boolean> = _isWakeLockActive.asStateFlow()

        private val _exitRequested = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val exitRequested: SharedFlow<Unit> = _exitRequested.asSharedFlow()

        fun start(context: Context) {
            val intent = Intent(context.applicationContext, IceWakeLockService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context.applicationContext, intent)
        }

        fun releaseOnly(context: Context) {
            val intent = Intent(context.applicationContext, IceWakeLockService::class.java)
            context.applicationContext.stopService(intent)
        }
    }
}

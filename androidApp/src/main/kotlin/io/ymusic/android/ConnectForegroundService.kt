package io.ymusic.android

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
import io.ymusic.settings.AppSettings
import io.ymusic.settings.put
import kmpcommon.log.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * "Stay reachable": while on, keeps the process out of the cached-app freezer and Doze's network cut, so Connect's
 * Wi-Fi beacons and the internet relay go on with the screen off and nothing playing. A partial wake lock keeps the
 * beacon timer running; the beacons themselves stay at the idle pace.
 */
class ConnectForegroundService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_TURN_OFF) {
            val app = application as YMusicApplication
            scope.launch {
                app.graphAsync().await().settings.put(AppSettings.connectStayReachable, false)
            }
            return START_NOT_STICKY
        }
        createChannel()
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification(),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0,
            )
        } catch (e: RuntimeException) {
            // Android 12+ refuses a start from the background, Android 14+ one whose type lost its permission.
            if (e !is IllegalStateException && e !is SecurityException) throw e
            (application as YMusicApplication).rootLogger.fork("stayReachable").log(Logger.Level.WARN, "foreground start refused", e)
            stopSelf()
            return START_NOT_STICKY
        }
        if (wakeLock == null) {
            wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Sonora:connect")
                .apply {
                    setReferenceCounted(false)
                    @Suppress("WakelockTimeout")
                    acquire()
                }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        // release() throws on a racy double release; the lock is gone either way.
        wakeLock?.let { runCatching { if (it.isHeld) it.release() } }
        wakeLock = null
        super.onDestroy()
    }

    private fun notification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_launcher_monochrome)
        .setContentTitle(getString(R.string.connect_reachable_title))
        .setContentText(getString(R.string.connect_reachable_text))
        .setOngoing(true)
        .setShowWhen(false)
        .setSilent(true)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setContentIntent(
            PendingIntent.getActivity(this, OPEN_REQUEST_CODE, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
        )
        .addAction(
            0,
            getString(R.string.connect_reachable_off),
            PendingIntent.getService(
                this,
                OFF_REQUEST_CODE,
                Intent(this, ConnectForegroundService::class.java).setAction(ACTION_TURN_OFF),
                PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        .build()

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.connect_reachable_channel), NotificationManager.IMPORTANCE_LOW),
            )
        }
    }

    companion object {
        private const val CHANNEL_ID = "io.sonora.connect"
        private const val NOTIFICATION_ID = 3001
        private const val ACTION_TURN_OFF = "io.sonora.connect.TURN_OFF"
        private const val OPEN_REQUEST_CODE = 300
        private const val OFF_REQUEST_CODE = 301

        fun intent(context: Context) = Intent(context, ConnectForegroundService::class.java)
    }
}

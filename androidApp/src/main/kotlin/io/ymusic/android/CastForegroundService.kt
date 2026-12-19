package io.ymusic.android

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kmpcommon.log.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Keeps the process in the foreground while a cast session is open: the cast device fetches the music from this
 * one and the queue moves on from here, both of which Android stops for an app left in the background.
 */
class CastForegroundService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var shown = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        live = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as YMusicApplication
        if (intent?.action == ACTION_STOP) {
            scope.launch { app.graphAsync().await().playback.cast?.stop() }
            if (!shown) stopSelf()
            return START_NOT_STICKY
        }
        val name = device
        createChannel()
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification(name.orEmpty()),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
            )
        } catch (e: RuntimeException) {
            // Android 12+ refuses a start from the background, Android 14+ one whose type lost its permission.
            if (e !is IllegalStateException && e !is SecurityException) throw e
            app.rootLogger.fork("cast").log(Logger.Level.WARN, "foreground start refused", e)
            stopSelf()
            return START_NOT_STICKY
        }
        shown = true
        // The session closed before this start was delivered: a start must reach the foreground before it may end.
        if (name == null) end()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (live === this) live = null
        scope.cancel()
        super.onDestroy()
    }

    private fun end() {
        if (!shown) return
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun notification(name: String) = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_launcher_monochrome)
        .setContentTitle(getString(R.string.cast_notification_title, name))
        .setContentText(getString(R.string.cast_notification_text))
        .setOngoing(true)
        .setShowWhen(false)
        .setSilent(true)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setContentIntent(
            PendingIntent.getActivity(this, OPEN_REQUEST_CODE, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
        )
        .addAction(
            0,
            getString(R.string.cast_notification_stop),
            PendingIntent.getService(
                this,
                STOP_REQUEST_CODE,
                Intent(this, CastForegroundService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        .build()

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.cast_notification_channel), NotificationManager.IMPORTANCE_LOW),
            )
        }
    }

    companion object {
        private const val CHANNEL_ID = "io.sonora.cast"
        private const val NOTIFICATION_ID = 3002
        private const val ACTION_STOP = "io.sonora.cast.STOP"
        private const val OPEN_REQUEST_CODE = 310
        private const val STOP_REQUEST_CODE = 311

        private val main = Handler(Looper.getMainLooper())

        @Volatile private var device: String? = null

        /** Main thread only. */
        private var live: CastForegroundService? = null

        /** [name]: the device a session just opened to, or null once it closed. */
        fun casting(context: Context, name: String?, log: Logger?) {
            device = name
            main.post {
                if (name == null) {
                    live?.end()
                    return@post
                }
                try {
                    ContextCompat.startForegroundService(context, Intent(context, CastForegroundService::class.java))
                } catch (e: RuntimeException) {
                    if (e !is IllegalStateException && e !is SecurityException) throw e
                    log?.log(Logger.Level.WARN, "the cast foreground service was refused", e)
                }
            }
        }
    }
}

package uz.vohid.send.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.IBinder
import android.os.PowerManager
import uz.vohid.send.ui.tr

/** Brauzer rejimi yoqiq paytda ilova fonda ham ishlashi uchun. */
class WebService : Service() {
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val web = (application as App).web
        if (intent?.action == STOP) {
            web.stop()
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(ID, notification(this, on()), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        if (wake == null) {
            wake = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "vohidsend:web").apply { acquire(6 * 60 * 60_000L) }
            @Suppress("DEPRECATION")
            wifi = getSystemService(WifiManager::class.java)
                .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "vohidsend:web").apply { acquire() }
        }
        return START_NOT_STICKY
    }

    // Android 15: dataSync xizmati vaqti tugasa to'xtashi shart
    override fun onTimeout(startId: Int, fgsType: Int) {
        (application as App).web.stop()
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        (application as App).web.stop()
        stopSelf()
    }

    override fun onDestroy() {
        wake?.takeIf { it.isHeld }?.release()
        wifi?.takeIf { it.isHeld }?.release()
    }

    companion object {
        fun on() = tr("Brauzer rejimi yoqilgan", "Browser mode is on")

        private const val ID = 1
        private const val CHANNEL = "web"
        private const val STOP = "uz.vohid.send.STOP"
        private const val ALERT_ID = 2
        private const val ALERT_CHANNEL = "alert"

        /** E'tibor talab qiladigan xabar: ovozli va ekran tepasida chiqadi. */
        fun alert(context: Context, text: String) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(ALERT_CHANNEL,
                tr("Ulanish so'rovlari", "Connection requests"), NotificationManager.IMPORTANCE_HIGH))
            val open = PendingIntent.getActivity(context, 2,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE)
            manager.notify(ALERT_ID, Notification.Builder(context, ALERT_CHANNEL)
                .setSmallIcon(R.drawable.ic_arrows)
                .setContentTitle("Vohid Send")
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build())
        }

        fun clearAlert(context: Context) = context.getSystemService(NotificationManager::class.java).cancel(ALERT_ID)

        fun show(context: Context, text: String, percent: Int? = null) =
            context.getSystemService(NotificationManager::class.java).notify(ID, notification(context, text, percent))

        private fun notification(context: Context, text: String, percent: Int? = null): Notification {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, tr("Brauzer rejimi", "Browser mode"), NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { setSound(null, null) })
            val open = PendingIntent.getActivity(context, 0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE)
            val stop = PendingIntent.getService(context, 1,
                Intent(context, WebService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
            return Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_arrows)
                .setContentTitle("Vohid Send")
                .setContentText(text)
                .setContentIntent(open)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .apply { if (percent != null) setProgress(100, percent, false) }
                .addAction(Notification.Action.Builder(null, tr("O'chirish", "Turn off"), stop).build())
                .build()
        }
    }
}

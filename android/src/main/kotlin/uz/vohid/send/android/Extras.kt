package uz.vohid.send.android

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import uz.vohid.send.ui.Entry
import uz.vohid.send.ui.tr
import java.util.concurrent.atomic.AtomicInteger

private const val CHANNEL = "received"
private val nextId = AtomicInteger(100)

/** Fayl yoki matn kelganini bildiradi. Bosilsa fayl ochiladi, matn bo'lsa ro'yxat ochiladi. */
fun notifyReceived(context: Context, entry: Entry) {
    val manager = context.getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(NotificationChannel(CHANNEL, tr("Kelgan fayllar", "Received files"), NotificationManager.IMPORTANCE_DEFAULT))
    val id = nextId.incrementAndGet()
    val intent = entry.uri?.let(Uri::parse)?.let {
        Intent(Intent.ACTION_VIEW).setDataAndType(it, context.contentResolver.getType(it))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    } ?: Intent(context, MainActivity::class.java)
        .putExtra("page", "received").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
    val open = PendingIntent.getActivity(context, id, intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    manager.notify(id, Notification.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_down)
        .setContentTitle(if (entry.isText) tr("Matn keldi", "Text received") else tr("Fayl keldi", "File received"))
        // Matnning o'zi qulflangan ekranda ko'rinmasin
        .setContentText(if (entry.isText) tr("Ko'rish uchun bosing", "Tap to view") else entry.title.substringAfterLast('/'))
        .setVisibility(Notification.VISIBILITY_PRIVATE)
        .setContentIntent(open)
        .setAutoCancel(true)
        .setGroup(CHANNEL)
        .build())
}

/** Tepadagi paneldagi tezkor tugma. */
class WebTile : TileService() {
    override fun onStartListening() = show((application as App).web.running)

    private fun show(on: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    override fun onClick() {
        val web = (application as App).web
        if (web.running) {
            web.stop()
            show(false)
        } else if (isLocked) unlockAndRun { launch() } else launch()
    }

    // Android fonda xizmat boshlashni cheklaydi, shuning uchun ilova ochilib yoqiladi
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launch() {
        val intent = Intent(this, StartActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        fun refresh(context: Context) = requestListeningState(context, ComponentName(context, WebTile::class.java))
    }
}

/** Rejimni yoqib, bosh ekranni ochadi. Boshqa ilovalar chaqira olmaydi (exported=false). */
class StartActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        (application as App).web.start()
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }
}

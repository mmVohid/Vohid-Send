package uz.vohid.send.android

import android.content.Context
import android.media.AudioAttributes
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator

private var last = 0L

/** Qisqa titrash. Telefonning bildirishnoma titrashi sozlamasiga bo'ysunadi. */
@Synchronized
fun buzz(context: Context) {
    val now = SystemClock.elapsedRealtime()
    // Ko'p fayl ketma-ket kelsa, uzluksiz titramasin
    if (now - last < 1500) return
    last = now
    @Suppress("DEPRECATION")
    context.getSystemService(Vibrator::class.java)?.vibrate(
        VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE),
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build(),
    )
}

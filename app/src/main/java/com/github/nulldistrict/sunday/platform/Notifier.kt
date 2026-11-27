/*
 * Sun Day for Android
 * Copyright (C) 2026 Sun Day for Android contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.github.nulldistrict.sunday.platform

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.github.nulldistrict.sunday.MainActivity
import com.github.nulldistrict.sunday.R
import com.github.nulldistrict.sunday.data.Prefs

/**
 * Local notifications. Timed ones use [AlarmManager] inexact alarms, so the app needs no
 * exact-alarm permission and nothing ever leaves the device.
 */
class Notifier(private val context: Context) {
    enum class Kind(val requestCode: Int, val channel: String) {
        SUNRISE(1, CHANNEL_SUN),
        SOLAR_NOON(2, CHANNEL_SUN),
        SUNSET(3, CHANNEL_SUN),
        BURN_WARNING(4, CHANNEL_BURN),
    }

    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun createChannels() {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SUN, context.getString(R.string.channel_sun), NotificationManager.IMPORTANCE_DEFAULT),
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_BURN, context.getString(R.string.channel_burn), NotificationManager.IMPORTANCE_HIGH),
        )
    }

    fun canPost(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED || android.os.Build.VERSION.SDK_INT < 33

    fun post(kind: Kind, title: String, body: String) {
        if (!canPost()) return
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, kind.channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(kind.requestCode, n)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the call.
        }
    }

    fun schedule(kind: Kind, atMillis: Long, title: String, body: String) {
        if (atMillis <= System.currentTimeMillis()) return
        alarms?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending(kind, title, body))
    }

    fun cancel(kind: Kind) {
        alarms?.cancel(pending(kind, "", ""))
        NotificationManagerCompat.from(context).cancel(kind.requestCode)
    }

    private fun pending(kind: Kind, title: String, body: String): PendingIntent {
        val i = Intent(context, AlarmReceiver::class.java)
            .setAction(ACTION_PREFIX + kind.name)
            .putExtra(EXTRA_TITLE, title)
            .putExtra(EXTRA_BODY, body)
        return PendingIntent.getBroadcast(
            context, kind.requestCode, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    companion object {
        const val CHANNEL_SUN = "sun_events"
        const val CHANNEL_BURN = "burn_warnings"
        const val ACTION_PREFIX = "com.github.nulldistrict.sunday.ALARM."
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"
    }
}

/** Fires scheduled notifications. A burn warning is dropped if the session already ended. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val kind = intent.action?.removePrefix(Notifier.ACTION_PREFIX)
            ?.let { runCatching { Notifier.Kind.valueOf(it) }.getOrNull() } ?: return
        val notifier = Notifier(context)
        if (kind == Notifier.Kind.BURN_WARNING) {
            val prefs = Prefs(context)
            val session = prefs.activeSession ?: return
            if (session.burnWarned) return
            prefs.activeSession = session.copy(burnWarned = true)
        }
        notifier.post(
            kind,
            intent.getStringExtra(Notifier.EXTRA_TITLE) ?: return,
            intent.getStringExtra(Notifier.EXTRA_BODY) ?: "",
        )
    }
}

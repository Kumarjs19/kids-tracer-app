package com.example.kidstracer.features.accounts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.kidstracer.MainActivity
import com.example.kidstracer.R

/**
 * Puts news about assignments into this phone's notification bar. It works on the phone where the work was done. Telling another
 * phone needs a server, which the app does not have.
 */
object PhoneNotices {
    private const val CHANNEL = "assignments"

    fun allowed(ctx: Context) = NotificationManagerCompat.from(ctx).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun tell(ctx: Context, title: String, text: String) {
        if (!allowed(ctx)) return
        runCatching {
            val nm = NotificationManagerCompat.from(ctx)
            if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CHANNEL, "Assignments", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            // A child's name does not show on a locked phone.
            nm.notify((System.currentTimeMillis() / 100 % Int.MAX_VALUE).toInt(), NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_notice).setContentTitle(title).setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build())
        }
    }
}

package com.maxadvertising.padipata.data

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
import com.incomebalance.core.Money
import com.maxadvertising.padipata.MainActivity
import com.maxadvertising.padipata.R

object ProjectNotifier {
    private const val CHANNEL_ID = "projects"
    private const val CHANNEL_NAME = "Project ගෙවීම්"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH).apply {
            description = "අලුත් Max project සහ ගෙවීම් තහවුරු කිරීම් පිළිබඳ දැනුම්දීම්"
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun notifyClaims(context: Context, claims: List<PaymentClaim>) {
        if (claims.isEmpty()) return
        ensureChannel(context)
        if (!canPost(context)) return
        val total = claims.sumOf { it.amount }
        if (claims.size == 1) {
            val claim = claims.first()
            show(
                context,
                NOTIFICATION_NEW,
                "අලුත් project එකක් — Max Advertising",
                claim.description + " • " + Money.format(claim.amount),
                detail = "ගෙවීමක් සලකුණු කළ පසු partner ගේ බැංකු SMS එකෙන් තහවුරු වේ."
            )
        } else {
            val title = "අලුත් project ${claims.size}ක් එකතු විය"
            val body = claims.take(3).joinToString("\n") { "• " + it.description + " — " + Money.format(it.amount) } +
                if (claims.size > 3) "\n" + "තව " + (claims.size - 3) + "ක් ඇත" else ""
            show(context, NOTIFICATION_NEW, title, body, detail = "මුළු මුදල " + Money.format(total))
        }
    }

    private fun show(context: Context, id: Int, title: String, body: String, detail: String) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context, id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setSubText(detail)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }

    private const val NOTIFICATION_NEW = 2001
}

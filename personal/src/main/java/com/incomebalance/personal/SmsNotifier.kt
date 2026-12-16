package com.incomebalance.personal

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
import com.incomebalance.core.Payment
import com.incomebalance.personal.data.LedgerItem

/**
 * Tells me the moment a bank SMS has been filed, so I can see what was added without opening
 * the app.
 */
object SmsNotifier {
    private const val CHANNEL_ID = "auto_entries"
    private const val CHANNEL_NAME = "ස්වයංක්‍රීය ආදායම් සහ වියදම්"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH).apply {
                description = "බැංකු SMS එකකින් හඳුනාගත් ආදායම් සහ වියදම්"
                enableVibration(true)
            }
        )
    }

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /** An income or expense that was read from a bank SMS. */
    fun notifyEntry(context: Context, item: LedgerItem) {
        val income = item.type == "INCOME"
        val title = if (income) "ආදායමක් එකතු විය" else "වියදමක් එකතු විය"
        val body = (if (income) "+ " else "− ") + Money.format(item.amount) + " • " + item.title
        show(context, id = if (income) NOTIFICATION_INCOME else NOTIFICATION_EXPENSE, title = title, body = body,
            detail = "බැංකු SMS එකෙන් ස්වයංක්‍රීයව ඇතුළත් විය")
    }

    /** A bank credit that paid one of the Max payments I had recorded. */
    fun notifyPayment(context: Context, payment: Payment) {
        show(
            context,
            id = NOTIFICATION_PAYMENT,
            title = "Max ගෙවීමක් ලැබුණා",
            body = "+ " + Money.format(payment.amount) + " • " + payment.note.ifBlank { "Max Advertising ගෙවීම" },
            detail = "ගෙවිය යුතු මුදලෙන් අඩු විය"
        )
    }

    private fun show(context: Context, id: Int, title: String, body: String, detail: String) {
        ensureChannel(context)
        if (!canPost(context)) return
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

    private const val NOTIFICATION_INCOME = 3001
    private const val NOTIFICATION_EXPENSE = 3002
    private const val NOTIFICATION_PAYMENT = 3003
}

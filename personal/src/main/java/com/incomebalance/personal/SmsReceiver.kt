package com.incomebalance.personal

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.incomebalance.personal.data.PersonalRepository

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = try { Telephony.Sms.Intents.getMessagesFromIntent(intent) } catch (_: Exception) { null } ?: return
        val parts = messages.mapNotNull { it.messageBody }
        if (parts.isEmpty()) return
        // Multipart SMS arrives as several PDUs. Join them before parsing so long bank messages
        // with the amount/balance in the second part are not lost.
        val body = parts.joinToString("")
        val sender = messages.firstOrNull()?.originatingAddress ?: "Bank"
        val time = messages.mapNotNull { it.timestampMillis.takeIf { t -> t > 0 } }.minOrNull() ?: System.currentTimeMillis()
        val stableId = "sms_${time}_${sender.hashCode()}_${body.hashCode()}"
        val repo = PersonalRepository.get(context)
        // A bank credit or debit is filed as income or expense straight away, with no confirmation.
        val added = repo.processSms(sender, body, time, stableId)
        if (!added) return
        val entry = repo.autoEntryFor(stableId)
        if (entry != null) {
            SmsNotifier.notifyEntry(context, entry)
        } else {
            val matched = repo.matchedPaymentFor(stableId)
            if (matched != null) SmsNotifier.notifyPayment(context, matched)
        }
    }
}

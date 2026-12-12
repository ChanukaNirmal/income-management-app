package com.incomebalance.personal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.incomebalance.core.Money
import com.incomebalance.personal.advice.Advice
import com.incomebalance.personal.advice.AdviceTip
import com.incomebalance.personal.advice.Verdict
import com.incomebalance.personal.data.PersonalSnapshot
import java.time.LocalDate

/** Spending advice in Sinhala, worked out from the confirmed bank balance. */
@Composable
fun AdviceScreen(snapshot: PersonalSnapshot, advice: Advice, onGoOther: () -> Unit) {
    val accent = colorOf(advice.verdict)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("මූල්‍ය උපදෙස්", style = MaterialTheme.typography.titleLarge, color = Ink)
            Text("ඔබේ බැංකු ශේෂය අනුව මේ මාසෙ වියදම් කළ හැකි ප්‍රමාණය", style = MaterialTheme.typography.labelSmall, color = Muted)
        }
        item {
            Surface(color = Color.White, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, CardBorder)) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(accent.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Info, null, tint = accent, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("මේ මාසෙ වියදම් කළ හැකි මුදල", style = MaterialTheme.typography.titleMedium, color = Ink)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(Money.format(advice.suggestedSpend), style = MaterialTheme.typography.headlineMedium, color = accent)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "දිනකට " + Money.format(advice.perDay) + " පමණ දක්වා වියදම් කරන්න",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Muted
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("මාසයේ වියදම්", Money.format(advice.spentThisMonth), ExpenseRed, Modifier.weight(1f))
                        MetricTile("හදිසි අරමුදල", Money.format(advice.reserve), Teal, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("මාසික ආදායම", Money.format(advice.monthlyIncome), IncomeGreen, Modifier.weight(1f))
                        MetricTile("සාමාන්‍ය වියදම", Money.format(advice.averageExpense), Amber, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    Surface(color = accent.copy(alpha = 0.08f), shape = RoundedCornerShape(12.dp)) {
                        Text(
                            advice.headline,
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = accent
                        )
                    }
                }
            }
        }
        if (advice.monthlyIncome <= 0.0) {
            item {
                OutlinedButton(onClick = onGoOther, modifier = Modifier.fillMaxWidth()) {
                    Text("ලැබීම් තහවුරු කරන්න")
                }
            }
        }
        item {
            Text("උපදෙස්", style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.padding(top = 6.dp))
        }
        advice.tips.forEach { tip ->
            item(key = "t" + tip.title) { TipCard(tip) }
        }
        item {
            Surface(color = Color(0xFFF8FAFC), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, CardBorder)) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Star, null, tint = Muted, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("කරුණු", style = MaterialTheme.typography.labelLarge, color = Ink)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "• බැංකු ශේෂය: " + Money.format(snapshot.bankBalance) + " (තහවුරු කළ ගනුදෙනු පමණි)\n" +
                            "• මාසය වෙනුවට ගෙවී ඇත: " + (100 - (advice.monthLeft * 100).toInt()) + "%\n" +
                            "• ඉතිරි කිරීමේ අනුපාතය: " + (advice.savingsRate * 100).toInt() + "%\n" +
                            "• තහවුරු කිරීමට ඇති එකතුව: " + Money.format(snapshot.unconfirmed.sumOf { it.amount }),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Muted
                    )
                }
            }
        }
        item {
            InfoNote(
                "මේ උපදෙස් ඔබගේම දත්ත මත පදනම් වූ සාමාන්‍ය මූල්‍ය මාර්ගෝපදේශයකි. " +
                    "ආයෝජන, ණය හෝ බදු පිළිබඳ අවසන් තීරණයක් ගැනීමට පෙර වෘත්තීය මූල්‍ය උපදේශකයෙකු හමු වන්න."
            )
        }
    }
}

@Composable
private fun TipCard(tip: AdviceTip) {
    val accent = colorOf(tip.tone)
    Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, CardBorder)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.size(8.dp).padding(top = 6.dp).clip(CircleShape).background(accent).offset(y = 5.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tip.title, style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.weight(1f))
                    Text(tip.tone.label, style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(4.dp))
                Text(tip.body, style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        }
    }
}

private fun colorOf(verdict: Verdict): Color = when (verdict) {
    Verdict.GOOD -> IncomeGreen
    Verdict.WATCH -> WarnAmber
    Verdict.RISK -> ExpenseRed
}

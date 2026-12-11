package com.incomebalance.personal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SetupScreen(onStart: (Double) -> Unit) {
    var balance by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    Column(
        Modifier.fillMaxSize().background(AppBg).verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(40.dp))
        Box(
            Modifier.size(86.dp).clip(RoundedCornerShape(26.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF115E59), Color(0xFF0D9488)))),
            contentAlignment = Alignment.Center
        ) { Text("₨", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(20.dp))
        Text("මගේ ඉපැයීම්", style = MaterialTheme.typography.headlineSmall, color = Ink)
        Text("බැංකු සහ ව්‍යාපාරික ආදායම් එකම තැනක", style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        Surface(color = Color.White, shape = RoundedCornerShape(22.dp), border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp)) {
                Text("ආරම්භ කරමු", style = MaterialTheme.typography.titleLarge, color = Ink)
                Spacer(Modifier.height(4.dp))
                Text("දැන් ඔබේ බැංකු ගිණුමේ ඇති ශේෂය ඇතුළත් කරන්න. ඉන්පසු එන සෑම බැංකු SMS එකක්ම ලැබීමක් හෝ ගෙවීමක් ලෙස ස්වයංක්‍රීයව සටහන් වේ.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = balance,
                    onValueChange = { balance = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                    label = { Text("ආරම්භක බැංකු ශේෂය (Rs.)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        val value = balance.replace(",", "").toDoubleOrNull()
                        if (value == null || value < 0) error = "වලංගු ශේෂයක් ඇතුළත් කරන්න" else onStart(value)
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("ආරම්භ කරන්න") }
            }
        }
        Spacer(Modifier.height(18.dp))
        FeatureLine("✉", "බැංකු SMS", "ලැබීම්/ගෙවීම් ස්වයංක්‍රීයව හඳුනාගැනීම")
        FeatureLine("▤", "Max projects", "Date, description, price ලෙස මාසික වගු")
        FeatureLine("▥", "වාර්තා", "විශ්ලේෂණ සහ PDF වාර්තා")
        Spacer(Modifier.height(10.dp))
        Text("ඔබේ බැංකු දත්ත cloud එකට නොයයි • Max agency app එකට project/payment තොරතුරු පමණි", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8), textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun FeatureLine(icon: String, title: String, detail: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(TealSoft), contentAlignment = Alignment.Center) { Text(icon, color = Teal, fontSize = 15.sp) }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, style = MaterialTheme.typography.labelLarge, color = Ink)
            Text(detail, style = MaterialTheme.typography.labelSmall, color = Muted)
        }
    }
}

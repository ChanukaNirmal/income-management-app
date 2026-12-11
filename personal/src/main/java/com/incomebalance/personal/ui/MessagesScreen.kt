package com.incomebalance.personal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.incomebalance.personal.data.PersonalSnapshot

@Composable
fun MessagesScreen(
    snapshot: PersonalSnapshot,
    hasSmsPermission: Boolean,
    onRequestSms: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("බැංකු පණිවිඩ", style = MaterialTheme.typography.titleLarge, color = Ink)
                    Text("SMS ${snapshot.messages.size}ක් • දත්ත phone එකේම", style = MaterialTheme.typography.labelSmall, color = Muted)
                }
                Surface(color = TealSoft, shape = RoundedCornerShape(9.dp)) {
                    Text("LOCAL", modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), color = Teal, style = MaterialTheme.typography.labelSmall)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        if (!hasSmsPermission) {
            item {
                Surface(color = Color(0xFFFFFBEB), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Color(0xFFFDE68A))) {
                    Column(Modifier.padding(14.dp)) {
                        Text("SMS අවසරය අවශ්‍යයි", style = MaterialTheme.typography.titleMedium, color = Color(0xFF92400E))
                        Text("අලුතෙන් එන බැංකු SMS ස්වයංක්‍රීයව මෙහි පෙන්වීමට අවසර දෙන්න.", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF92400E))
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = onRequestSms) { Text("අවසර දෙන්න") }
                    }
                }
            }
        }
        if (snapshot.messages.isEmpty()) {
            item { EmptyState("තවම බැංකු SMS නැත", "බැංකුවෙන් SMS එකක් ආ විට එය මෙහි chat එකක් ලෙස පෙනේ.", "✉") }
        } else {
            items(snapshot.messages, key = { it.id }) { message ->
                BankBubble(message)
            }
        }
        item {
            Text(
                "බැංකු SMS කියවා ගනුදෙනු හඳුනාගැනීම phone එකේදීම සිදු වේ. SMS කිසිවක් cloud එකට යවනු නොලැබේ.",
                style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8), modifier = Modifier.padding(vertical = 12.dp)
            )
        }
    }
}

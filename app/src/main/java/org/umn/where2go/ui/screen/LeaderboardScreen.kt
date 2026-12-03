@file:OptIn(ExperimentalMaterial3Api::class)

package org.umn.where2go.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.umn.where2go.R
import org.umn.where2go.data.Where2GoBackend
import org.umn.where2go.data.Where2GoBackend.ContributorEntry
import org.umn.where2go.data.Where2GoBackend.PlaceEntry
import org.umn.where2go.ui.components.PhotoBox
import org.umn.where2go.ui.theme.*

@Composable
fun LeaderboardScreen(bottomBar: @Composable () -> Unit) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var contributors by remember { mutableStateOf<List<ContributorEntry>>(emptyList()) }
    var places by remember { mutableStateOf<List<PlaceEntry>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        try {
            withContext(Dispatchers.IO) {
                contributors = Where2GoBackend.contributorBoard(context)
                places = Where2GoBackend.placeBoard(context)
            }
        } catch (e: Exception) { error = e.message ?: "Ranking gagal dimuat." }
        loading = false
    }

    val board = contributors.filter { it.rank <= 50 }
    val me = contributors.firstOrNull { it.isMe }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, bottomBar = bottomBar) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp)) {
                item { RankingHeader(tab) { tab = it } }

                if (tab == 0) {
                    if (board.isNotEmpty()) item { Podium(board.take(3)) }
                    val rest = board.drop(3)
                    if (rest.isNotEmpty()) {
                        item {
                            Text("Lainnya minggu ini", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp,
                                modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp))
                        }
                        items(rest, key = { "c${it.rank}" }) { ContributorRow(it) }
                    }
                    if (board.isEmpty()) item {
                        RankingState(loading, error, "Belum ada check-in minggu ini.\nJadilah kontributor pertama!", R.drawable.maskot_kamera)
                    }
                    me?.let { item { CurrentUserCard(it) } }
                } else {
                    items(places, key = { "p${it.rank}" }) { place ->
                        Box(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) { TopPlaceCard(place) }
                    }
                    if (places.isEmpty()) item {
                        RankingState(loading, error, "Belum ada tempat dengan check-in minggu ini.", R.drawable.maskot_bingung)
                    }
                }
            }
        }
    }
}

private fun ContributorEntry.levelText(): String {
    val level = levelOf(points)
    return "Lv. $level ${levelTitle(level)}"
}

@Composable
private fun RankingState(loading: Boolean, error: String?, empty: String, mascot: Int) {
    if (loading) {
        Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vermilion) }
    } else {
        MascotMessage(mascot, if (error != null) "Ranking gagal dimuat" else "Masih sepi nih", error ?: empty,
            Modifier.padding(horizontal = 24.dp), size = 140)
    }
}

@Composable
private fun RankingHeader(tab: Int, onTab: (Int) -> Unit) {
    Column(Modifier.statusBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp)) {
        Text("Ranking", style = MaterialTheme.typography.displayMedium)
        Text("Kontributor dan spot terpopuler minggu ini", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(14.dp))
        SegmentedTabs(listOf("Top Kontributor", "Top Tempat"), tab, onTab)
        Spacer(Modifier.height(12.dp))
        Text(if (tab == 0) "Paling banyak check-in" else "Paling banyak di-check-in",
            fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun SegmentedTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(SegmentTrack).padding(4.dp)) {
        labels.forEachIndexed { index, label ->
            val isSelected = index == selected
            Box(
                Modifier.weight(1f).clip(CircleShape)
                    .background(if (isSelected) Vermilion else Color.Transparent)
                    .clickable { onSelect(index) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) Color.White else themed(Color(0xFF8A8A8A), Color(0xFFB0A49F)))
            }
        }
    }
}

/** Podium juara 2 – 1 – 3. Slot yang belum terisi tetap digambar supaya bentuknya sama seperti Figma. */
@Composable
private fun Podium(top: List<ContributorEntry>) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Bottom
    ) {
        PodiumColumn(top.getOrNull(1), 2, 84.dp, PodiumSilver, 58.dp)
        PodiumColumn(top.getOrNull(0), 1, 110.dp, PodiumGold, 66.dp, crown = true)
        PodiumColumn(top.getOrNull(2), 3, 68.dp, PodiumBronze, 58.dp)
    }
}

@Composable
private fun PodiumColumn(c: ContributorEntry?, place: Int, blockHeight: Dp, color: Color, avatarSize: Dp, crown: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(96.dp)) {
        if (crown) Icon(Icons.Filled.EmojiEvents, "Juara 1", Modifier.size(28.dp), tint = themed(Color(0xFF1C1B1B), Color(0xFFF3E7E2)))
        if (c != null) {
            Avatar(c.avatarUrl.ifBlank { null }, avatarSize.value.toInt(), Modifier.border(1.dp, themed(Color.Black, Color(0xFFF3E7E2)), CircleShape))
            Text(c.name + if (c.isMe) " (You)" else "", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${c.checkIns} Check-in", color = SubtleGray, fontSize = 11.sp)
        } else {
            Box(Modifier.size(avatarSize).clip(CircleShape).background(themed(Color(0xFFF1F1F1), Color(0xFF2C231F))))
            Text("–", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = SubtleGray)
            Text("Belum ada", color = SubtleGray, fontSize = 11.sp)
        }
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier.width(72.dp).height(blockHeight)
                .background(if (c != null) color else color.copy(alpha = 0.35f), RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text("$place", color = Color.Black, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun ContributorRow(c: ContributorEntry) {
    Column(Modifier.padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("${c.rank}", color = SubtleGray, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.width(22.dp))
            Avatar(c.avatarUrl.ifBlank { null }, 40)
            Column(Modifier.weight(1f)) {
                Text(c.name + if (c.isMe) " (You)" else "", fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(c.levelText(), color = SubtleGray, fontSize = 11.sp)
            }
            Text("${c.checkIns} Check-in", fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        HorizontalDivider(color = themed(Color(0xFF1C1B1B), Color(0xFFF3E7E2)), thickness = 1.dp)
    }
}

@Composable
private fun CurrentUserCard(me: ContributorEntry) {
    Surface(color = RankCardBg, shape = RoundedCornerShape(20.dp), border = BorderStroke(2.dp, Vermilion),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("#${me.rank}", color = Vermilion, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
            Avatar(me.avatarUrl.ifBlank { null }, 52, ring = Color.White)
            Column(Modifier.weight(1f)) {
                Text("${me.name} (You)", color = TitleInk, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(me.levelText(), color = SubtleGray, fontSize = 11.sp)
            }
            Text("${me.checkIns} Check-in", color = TitleInk, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}

@Composable
private fun TopPlaceCard(p: PlaceEntry) {
    Surface(color = RankCardBg, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.5.dp, RankCardBorder),
        shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            PhotoBox(null, Modifier.size(58.dp), fallback = Violet, shape = RoundedCornerShape(14.dp), imageUrl = p.imageUrl)
            Column(Modifier.weight(1f)) {
                Text(p.name, color = TitleInk, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val area = p.address.substringBefore(",").trim()
                Text(listOf(area, "${p.checkIns} check-ins").filter { it.isNotBlank() }.joinToString(" · "),
                    color = themed(Color(0xFF6B7280), Color(0xFFA79C97)), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.size(34.dp).clip(CircleShape).background(themed(Color(0xFFECECEC), Color(0xFF2C231F))), contentAlignment = Alignment.Center) {
                Text("${p.rank}", color = TitleInk, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
            }
        }
    }
}

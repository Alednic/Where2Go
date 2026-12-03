package org.umn.where2go.ui.screen

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.umn.where2go.R
import org.umn.where2go.data.RoutingRepository
import org.umn.where2go.data.RoutingRepository.TravelMode
import org.umn.where2go.ui.theme.Violet
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Tujuan rute: tempat Where2Go (punya placeId) atau hasil pencarian peta. */
internal data class Destination(val name: String, val address: String, val lat: Double, val lon: Double, val placeId: Int?)

internal fun maneuverIcon(type: String, modifier: String): ImageVector = when {
    type == "arrive" -> Icons.Filled.Flag
    type == "roundabout" || type == "rotary" -> Icons.Filled.RoundaboutRight
    modifier == "uturn" -> Icons.Filled.UTurnLeft
    modifier == "sharp left" -> Icons.Filled.TurnSharpLeft
    modifier == "sharp right" -> Icons.Filled.TurnSharpRight
    modifier == "slight left" -> Icons.Filled.TurnSlightLeft
    modifier == "slight right" -> Icons.Filled.TurnSlightRight
    modifier == "left" -> Icons.Filled.TurnLeft
    modifier == "right" -> Icons.Filled.TurnRight
    else -> Icons.Filled.ArrowUpward
}

internal fun etaLabel(secondsFromNow: Double): String =
    SimpleDateFormat("HH.mm", Locale("id", "ID")).format(Date(System.currentTimeMillis() + (secondsFromNow * 1000).toLong()))

@Composable
private fun FloatingCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp) {
        Column(Modifier.padding(14.dp), content = content)
    }
}

/** Kartu saat penanda tempat diketuk: lihat detail atau minta arah. */
@Composable
internal fun DestinationCard(dest: Destination, onDetail: (() -> Unit)?, onDirections: () -> Unit, onClose: () -> Unit) {
    FloatingCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Place, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(dest.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (dest.address.isNotBlank()) Text(dest.address, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Tutup") }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (onDetail != null) OutlinedButton(onClick = onDetail, modifier = Modifier.weight(1f)) { Text("Lihat Detail") }
            Button(onClick = onDirections, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Directions, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Petunjuk Arah")
            }
        }
    }
}

/** Ringkasan rute sebelum navigasi dimulai (sesuai Figma: "Menuju … · km · menit" + Mulai Navigasi). */
@Composable
internal fun RoutePreviewCard(
    dest: Destination,
    route: RoutingRepository.Route?,
    loading: Boolean,
    error: String?,
    mode: TravelMode,
    onMode: (TravelMode) -> Unit,
    onStart: () -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit
) {
    FloatingCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TravelMode.entries.forEach { m ->
                FilterChip(selected = m == mode, onClick = { onMode(m) }, label = { Text(m.label, fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(if (m == TravelMode.WALK) Icons.Filled.DirectionsWalk else Icons.Filled.TwoWheeler, null, Modifier.size(16.dp))
                    })
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Batalkan rute") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(Violet.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Navigation, null, tint = Violet, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Menuju ${dest.name}", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when {
                        loading -> "Menghitung rute…"
                        error != null -> error
                        route != null -> "${RoutingRepository.formatDistance(route.distanceMeters)} · ${RoutingRepository.formatDuration(route.durationSeconds)}"
                        else -> ""
                    },
                    fontSize = 12.sp,
                    color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            when {
                loading -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                error != null -> TextButton(onClick = onRetry) { Text("Coba lagi") }
                route != null -> Button(onClick = onStart, colors = ButtonDefaults.buttonColors(containerColor = Violet),
                    contentPadding = PaddingValues(horizontal = 14.dp)) { Text("Mulai Navigasi", fontSize = 12.sp) }
            }
        }
    }
}

/** Kartu petunjuk di atas peta selama navigasi: belokan berikutnya + langkah setelahnya. */
@Composable
internal fun NavigationTopCards(
    current: RoutingRepository.Step?,
    metersToCurrent: Double,
    next: RoutingRepository.Step?,
    remainingMeters: Double,
    remainingSeconds: Double
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FloatingCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(maneuverIcon(current?.type.orEmpty(), current?.modifier.orEmpty()), null, tint = Violet, modifier = Modifier.size(40.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(current?.instruction ?: "Ikuti rute", fontWeight = FontWeight.Bold, fontSize = 15.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(RoutingRepository.formatDistance(metersToCurrent), color = Violet, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                }
                VerticalDivider(Modifier.height(40.dp).padding(horizontal = 10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(RoutingRepository.formatDuration(remainingSeconds), color = Violet, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("${RoutingRepository.formatDistance(remainingMeters)} · ${etaLabel(remainingSeconds)}", fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (next != null) {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth(0.88f).align(Alignment.CenterHorizontally)) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(maneuverIcon(next.type, next.modifier), null, tint = Violet, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Lalu: ${next.instruction}", fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(RoutingRepository.formatDistance(next.distanceMeters), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun NavigationBottomCard(dest: Destination, remainingMeters: Double, remainingSeconds: Double, offRoute: Boolean, onEnd: () -> Unit) {
    FloatingCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Menuju ${dest.name}", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (offRoute) "Mencari rute baru…"
                    else "${RoutingRepository.formatDistance(remainingMeters)} · ${RoutingRepository.formatDuration(remainingSeconds)} · Tiba ${etaLabel(remainingSeconds)}",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(onClick = onEnd, colors = ButtonDefaults.buttonColors(containerColor = Violet),
                contentPadding = PaddingValues(horizontal = 14.dp)) {
                Icon(Icons.Filled.Stop, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Akhiri Navigasi", fontSize = 12.sp)
            }
        }
    }
}

@Composable
internal fun ArrivedCard(dest: Destination, onCheckIn: (() -> Unit)?, onDone: () -> Unit) {
    FloatingCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.maskot_senang), null, Modifier.size(64.dp), contentScale = ContentScale.Fit)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Kamu sudah sampai!", fontWeight = FontWeight.ExtraBold)
                Text(dest.name, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onDone, modifier = Modifier.weight(1f)) { Text("Selesai") }
            if (onCheckIn != null) Button(onClick = onCheckIn, modifier = Modifier.weight(1f)) { Text("Check-in") }
        }
    }
}

internal val RouteColor = Color(0xFFE8451D)

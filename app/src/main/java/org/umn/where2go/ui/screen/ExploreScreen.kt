@file:OptIn(ExperimentalMaterial3Api::class)

package org.umn.where2go.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Casino
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import org.umn.where2go.R
import org.umn.where2go.data.Place
import org.umn.where2go.data.Vibe
import org.umn.where2go.data.distanceLabel
import org.umn.where2go.ui.components.PhotoBox
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import org.umn.where2go.ui.components.PlaceCard
import org.umn.where2go.ui.theme.*
import org.umn.where2go.viewmodel.ExploreFilter
import org.umn.where2go.viewmodel.ExploreViewModel

@Composable
fun ExploreScreen(
    vm: ExploreViewModel,
    onPlaceClick: (Int) -> Unit,
    bottomBar: @Composable () -> Unit,
    darkTheme: Boolean,
    onThemeChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(vm) { vm.loadFavorites(context) }
    var surprise by remember { mutableStateOf<Place?>(null) }
    surprise?.let { picked ->
        SurpriseDialog(
            place = picked,
            onDismiss = { surprise = null },
            onOpen = { surprise = null; onPlaceClick(picked.id) },
            onShuffle = {
                val pool = vm.filteredPlaces
                surprise = pool.filter { it.id != picked.id }.ifEmpty { pool }.randomOrNull()
            }
        )
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = bottomBar
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 24.dp, top = 16.dp, end = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Explore",
                    style = MaterialTheme.typography.displayMedium
                )

                IconButton(
                    onClick = { onThemeChange(!darkTheme) }
                ) {
                    Icon(
                        imageVector = if (darkTheme) {
                            Icons.Filled.LightMode
                        } else {
                            Icons.Filled.DarkMode
                        },
                        contentDescription = if (darkTheme) {
                            "Ganti ke light mode"
                        } else {
                            "Ganti ke dark mode"
                        },
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            SearchField(
                vm.query,
                vm::onQueryChange,
                Modifier.padding(horizontal = 24.dp)
            )

            Spacer(Modifier.height(12.dp))

            LazyRow(
                contentPadding = PaddingValues(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(ExploreFilter.entries.toList()) { filter ->
                    FilterPill(
                        filter = filter,
                        selected = vm.filter == filter,
                        onClick = { vm.selectFilter(filter) }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            when {
                vm.isLoading -> {
                    Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                vm.errorMessage != null -> {
                    Column(
                        Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(vm.errorMessage.orEmpty(), style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = vm::refreshPlaces) { Text("Coba lagi") }
                    }
                }

                vm.filteredPlaces.isEmpty() -> {
                    Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Tidak ada tempat yang cocok",
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 24.dp,
                            end = 24.dp,
                            top = 4.dp,
                            bottom = 16.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        item(key = "surprise") {
                            SurpriseMeCard(onClick = {
                                // Acak dari daftar yang sedang tampil (ikut filter & pencarian).
                                val pool = vm.filteredPlaces
                                surprise = pool.filter { it.id != surprise?.id }.ifEmpty { pool }.randomOrNull()
                            })
                        }
                        items(
                            vm.filteredPlaces,
                            key = { place -> place.id }
                        ) { place ->
                            PlaceCard(
                                place,
                                onClick = { onPlaceClick(place.id) },
                                isFavorite = place.id in vm.favorites,
                                onFavoriteClick = { vm.toggleFavorite(context, place.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SurpriseMeCard(onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), shadowElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .background(Brush.horizontalGradient(listOf(Vermilion, Color(0xFFC86DD7), Violet)))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Surprise Me!", color = Color.White, fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Filled.Casino, null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Text("Temukan tempat random seru", color = Color.White.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.bodySmall)
            }
            Image(painterResource(R.drawable.maskot_senang), null, Modifier.size(52.dp), contentScale = ContentScale.Fit)
        }
    }
}

@Composable
private fun SurpriseDialog(place: Place, onDismiss: () -> Unit, onOpen: () -> Unit, onShuffle: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Image(painterResource(R.drawable.maskot_senang), null, Modifier.size(90.dp), contentScale = ContentScale.Fit) },
        title = { Text("Gimana kalau ke sini?", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PhotoBox(place.imageRes, Modifier.fillMaxWidth().height(140.dp), fallback = Violet,
                    shape = RoundedCornerShape(14.dp), imageUrl = place.imageUrl)
                Text(place.name, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
                if (place.address.isNotBlank()) {
                    Text(place.address, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                }
                Text(
                    listOf(place.vibe.takeIf { it != Vibe.UNKNOWN }?.label,
                        place.distanceLabel().takeIf { place.distanceKm >= 0 },
                        if (place.rating > 0) "★ %.1f".format(place.rating) else null)
                        .filterNotNull().joinToString(" · "),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = { Button(onClick = onOpen) { Text("Lihat Detail") } },
        dismissButton = {
            TextButton(onClick = onShuffle) {
                Icon(Icons.Filled.Casino, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Acak Lagi")
            }
        }
    )
}

@Composable
private fun SearchField(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = {
            Text("Cari tempat, vibe, area...")
        },
        leadingIcon = {
            Icon(Icons.Filled.Search, null)
        },
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = SearchBg,
            unfocusedContainerColor = SearchBg,
            focusedTextColor = InkDark,
            unfocusedTextColor = InkDark,
            unfocusedBorderColor = SearchBorder
        ),
        modifier = modifier.fillMaxWidth()
    )
}

private data class PillStyle(
    val accent: Color,
    val tint: Color,
    val icon: ImageVector?
)

@Composable
private fun ExploreFilter.style(primary: Color) = when (this) {
    ExploreFilter.ALL ->
        PillStyle(primary, PeachTint, null)

    ExploreFilter.QUIET ->
        PillStyle(ChipTeal, ChipTealBg, Icons.Filled.Eco)

    ExploreFilter.STUDY ->
        PillStyle(ChipSky, ChipSkyBg, Icons.Filled.MenuBook)

    ExploreFilter.BUDGET ->
        PillStyle(ChipAmber, ChipAmberBg, Icons.Filled.Savings)
}

@Composable
private fun FilterPill(
    filter: ExploreFilter,
    selected: Boolean,
    onClick: () -> Unit
) {
    val style = filter.style(MaterialTheme.colorScheme.primary)

    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) style.accent else style.tint,
        border = BorderStroke(1.dp, style.accent)
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = 16.dp,
                vertical = 8.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = filter.label,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Color.White else InkDark
            )

            style.icon?.let { icon ->
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (selected) Color.White else style.accent
                )
            }
        }
    }
}

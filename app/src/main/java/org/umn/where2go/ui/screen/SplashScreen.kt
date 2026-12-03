package org.umn.where2go.ui.screen

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.umn.where2go.R

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    LaunchedEffect(Unit) { delay(2000); onFinished() }

    Box(Modifier.fillMaxSize()) {
        Image(
            painterResource(R.drawable.splash_bg), null,
            Modifier.fillMaxSize(), contentScale = ContentScale.Crop
        )
        Box(
            Modifier.fillMaxSize()
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.82f))
        )
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(0.8f))

            Text(
                "Where2Go", color = Color.White,
                style = MaterialTheme.typography.displayMedium
            )
            Spacer(Modifier.height(4.dp))

            // File maskot punya ruang kosong ±23% di sisi kiri-kanan. Supaya badan maskot = 80% lebar layar,
            // gambarnya selebar layar lalu diperbesar 1,04x (ruang kosongnya yang terpotong, bukan maskotnya).
            Box(Modifier.fillMaxWidth()) {
                Image(
                    painterResource(R.drawable.maskot_where2go_peta), "Maskot Where2Go",
                    Modifier.fillMaxWidth().align(Alignment.Center).graphicsLayer(scaleX = 1.04f, scaleY = 1.04f),
                    contentScale = ContentScale.Fit
                )
            }

            Text(
                "Find your vibe. Find your space.", color = Color.White,
                style = MaterialTheme.typography.bodyLarge
            )

            Spacer(Modifier.weight(1.2f))
        }
    }
}
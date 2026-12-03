package org.umn.where2go.ui.screen

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.TilesOverlay

/*
 * Dark mode untuk peta OpenStreetMap (osmdroid).
 * Gambar peta OSM selalu terang, jadi di dark mode kita beri filter warna:
 *  1. balik terang-gelap (jalan putih jadi gelap),
 *  2. putar hue 180° supaya warnanya kembali asli (air tetap biru, taman tetap hijau),
 *  3. sedikit diredupkan & dihangatkan agar serasi dengan latar coklat-arang aplikasi.
 * Di light mode filter dilepas, jadi peta tampil persis seperti biasa.
 */
private val darkTilesFilter: ColorMatrixColorFilter by lazy {
    val invert = ColorMatrix(floatArrayOf(
        -1f, 0f, 0f, 0f, 255f,
        0f, -1f, 0f, 0f, 255f,
        0f, 0f, -1f, 0f, 255f,
        0f, 0f, 0f, 1f, 0f
    ))
    val hueRotate180 = ColorMatrix(floatArrayOf(
        -0.574f, 1.430f, 0.144f, 0f, 0f,
        0.426f, 0.430f, 0.144f, 0f, 0f,
        0.426f, 1.430f, -0.856f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    ))
    val dimWarm = ColorMatrix(floatArrayOf(
        0.88f, 0f, 0f, 0f, 6f,
        0f, 0.84f, 0f, 0f, 2f,
        0f, 0f, 0.80f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    ))
    invert.postConcat(hueRotate180)
    invert.postConcat(dimWarm)
    ColorMatrixColorFilter(invert)
}

// Warna bawaan osmdroid saat tile belum termuat (dipakai lagi saat kembali ke light mode).
private val LIGHT_LOADING_BG = android.graphics.Color.rgb(216, 208, 208)
private val LIGHT_LOADING_LINE = android.graphics.Color.rgb(200, 192, 192)

internal fun MapView.applyMapTheme(dark: Boolean) {
    val tiles: TilesOverlay = overlayManager.tilesOverlay
    tiles.setColorFilter(if (dark) darkTilesFilter else null)
    tiles.loadingBackgroundColor = if (dark) android.graphics.Color.rgb(0x17, 0x11, 0x0F) else LIGHT_LOADING_BG
    tiles.loadingLineColor = if (dark) android.graphics.Color.rgb(0x2C, 0x22, 0x1E) else LIGHT_LOADING_LINE
    invalidate()
}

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

/**
 * Penanda "lokasi saya" berbentuk lencana bulat berisi wajah maskot Where2Go:
 * lingkaran putih (garis luar), cincin oranye, latar peach, lalu kepala maskot di dalamnya.
 */
internal fun mascotLocationBitmap(context: android.content.Context, sizePx: Int = 132): android.graphics.Bitmap {
    val out = android.graphics.Bitmap.createBitmap(sizePx, sizePx + sizePx / 6, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    val c = sizePx / 2f
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    // Bayangan lembut di bawah lencana
    paint.color = android.graphics.Color.argb(60, 0, 0, 0)
    canvas.drawOval(c - sizePx * 0.28f, sizePx * 1.02f, c + sizePx * 0.28f, sizePx * 1.12f, paint)
    // Ekor kecil supaya terlihat seperti pin
    paint.color = android.graphics.Color.rgb(0xE8, 0x45, 0x1D)
    val tail = android.graphics.Path().apply {
        moveTo(c - sizePx * 0.12f, sizePx * 0.9f); lineTo(c + sizePx * 0.12f, sizePx * 0.9f); lineTo(c, sizePx * 1.06f); close()
    }
    canvas.drawPath(tail, paint)
    // Lingkaran putih, cincin oranye, isi peach
    paint.color = android.graphics.Color.WHITE
    canvas.drawCircle(c, c, c, paint)
    paint.color = android.graphics.Color.rgb(0xE8, 0x45, 0x1D)
    canvas.drawCircle(c, c, c - sizePx * 0.05f, paint)
    paint.color = android.graphics.Color.rgb(0xFF, 0xE7, 0xDD)
    val inner = c - sizePx * 0.11f
    canvas.drawCircle(c, c, inner, paint)
    // Kepala maskot (bagian atas gambar maskot senang), dipotong bulat
    val mascot = android.graphics.BitmapFactory.decodeResource(context.resources, org.umn.where2go.R.drawable.maskot_senang)
    if (mascot != null) {
        val src = android.graphics.Rect((mascot.width * 0.14f).toInt(), 0, (mascot.width * 0.86f).toInt(), (mascot.height * 0.62f).toInt())
        val dst = android.graphics.RectF(c - inner, c - inner * 0.95f, c + inner, c + inner * 1.05f)
        canvas.save()
        canvas.clipPath(android.graphics.Path().apply { addCircle(c, c, inner, android.graphics.Path.Direction.CW) })
        canvas.drawBitmap(mascot, src, dst, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        canvas.restore()
    }
    return out
}

internal fun MapView.applyMapTheme(dark: Boolean) {
    val tiles: TilesOverlay = overlayManager.tilesOverlay
    tiles.setColorFilter(if (dark) darkTilesFilter else null)
    tiles.loadingBackgroundColor = if (dark) android.graphics.Color.rgb(0x17, 0x11, 0x0F) else LIGHT_LOADING_BG
    tiles.loadingLineColor = if (dark) android.graphics.Color.rgb(0x2C, 0x22, 0x1E) else LIGHT_LOADING_LINE
    invalidate()
}

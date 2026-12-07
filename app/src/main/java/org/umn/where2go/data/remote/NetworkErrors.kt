package org.umn.where2go.data.remote

import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Pesan yang ditampilkan ke pengguna kalau HP tidak terhubung ke internet. */
const val OFFLINE_MESSAGE = "Tidak ada koneksi internet. Bagian ini akan muncul lagi saat HP online."

/**
 * Error koneksi (bukan ditolak server). Tetap turunan IOException, jadi logika sinkron
 * tetap menganggapnya "coba lagi nanti", tapi pesannya ramah, bukan "Unable to resolve host…".
 */
class OfflineException(message: String = OFFLINE_MESSAGE, cause: Throwable? = null) : IOException(message, cause)

/** true kalau error berasal dari jaringan (tidak ada internet, DNS gagal, timeout). */
fun Throwable.isNetworkProblem(): Boolean {
    var e: Throwable? = this
    while (e != null) {
        if (e is OfflineException || e is UnknownHostException || e is ConnectException ||
            e is NoRouteToHostException || e is SocketTimeoutException ||
            e.javaClass.simpleName.contains("UnresolvedAddress") || e.javaClass.simpleName.contains("Timeout")) return true
        e = e.cause
    }
    return false
}

/** Ubah error jaringan mentah menjadi [OfflineException] dengan pesan ramah; error lain dibiarkan. */
fun Throwable.toFriendly(): Throwable = if (this !is OfflineException && isNetworkProblem()) OfflineException(cause = this) else this

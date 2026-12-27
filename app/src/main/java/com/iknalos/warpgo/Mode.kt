package com.iknalos.warpgo

import androidx.annotation.StringRes

/**
 * Every way WarpGo can reach Cloudflare. [id] is also what the Go core reports
 * in Stats(). The six routes are preserved from version 1.0.6; WireGuard 1701
 * was present in the shipped APK and is kept here as well.
 */
enum class Mode(
    val id: String,
    val label: String,
    val wgPort: Int = 0,
    val http2: Boolean = false,
) {
    WG_4500("wireguard-4500", "WireGuard · port 4500", wgPort = 4500),
    WG_2408("wireguard-2408", "WireGuard · port 2408", wgPort = 2408),
    WG_500("wireguard-500", "WireGuard · port 500", wgPort = 500),
    MASQUE_H3("masque-h3", "MASQUE · HTTP/3"),
    MASQUE_H2("masque-h2", "MASQUE · HTTP/2", http2 = true),
    WG_1701("wireguard-1701", "WireGuard · port 1701", wgPort = 1701);

    val isMasque: Boolean get() = wgPort == 0

    @get:StringRes
    val titleRes: Int
        get() = when (this) {
            WG_4500 -> R.string.network_mode_wg4500
            WG_2408 -> R.string.network_mode_wg2408
            WG_500 -> R.string.network_mode_wg500
            MASQUE_H3 -> R.string.network_mode_h3
            MASQUE_H2 -> R.string.network_mode_h2
            WG_1701 -> R.string.network_mode_wg1701
        }

    @get:StringRes
    val subtitleRes: Int?
        get() = when (this) {
            WG_2408 -> R.string.network_mode_wg2408_sub
            MASQUE_H3 -> R.string.network_mode_h3_sub
            MASQUE_H2 -> R.string.network_mode_h2_sub
            else -> null
        }

    companion object {
        fun fromId(id: String?): Mode? = entries.firstOrNull { it.id == id }

        /**
         * Auto tries what worked last time on this network first, then WireGuard
         * on 4500 (what WarpGo always used), the other WireGuard ports, then
         * MASQUE. Networks where WireGuard works keep using WireGuard.
         */
        fun autoOrder(remembered: Mode?): List<Mode> {
            val base = listOf(WG_4500, WG_2408, WG_500, MASQUE_H3, MASQUE_H2, WG_1701)
            return if (remembered == null) base else listOf(remembered) + (base - remembered)
        }
    }
}

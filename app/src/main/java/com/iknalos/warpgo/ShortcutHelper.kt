package com.iknalos.warpgo

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Log

/** Preserves the v1.0.6 quick on/off shortcuts without adding new permissions. */
object ShortcutHelper {
    private const val TAG = "WarpGoShortcut"
    const val ID_ON = "on_vpn"
    const val ID_OFF = "off_vpn"
    const val ACTION_PIN_RESULT = "com.iknalos.warpgo.PIN_RESULT"

    fun ensurePinned(activity: Activity) {
        pinNext(activity)
    }

    fun pinNext(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        try {
            val manager = context.getSystemService(ShortcutManager::class.java) ?: return
            if (!manager.isRequestPinShortcutSupported) return
            val pinned = manager.pinnedShortcuts.orEmpty().map { it.id }.toSet()
            val hasOn = ID_ON in pinned
            val hasOff = ID_OFF in pinned
            if (hasOn && hasOff) return

            val icon = Icon.createWithResource(context, context.applicationInfo.icon)
            val onIntent = Intent(context, OnVpnActivity::class.java)
                .setAction("com.iknalos.warpgo.ACTION_ON_VPN")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val offIntent = Intent(context, OffVpnActivity::class.java)
                .setAction("com.iknalos.warpgo.ACTION_OFF_VPN")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

            val on = ShortcutInfo.Builder(context, ID_ON)
                .setShortLabel(context.getString(R.string.shortcut_on_label))
                .setLongLabel(context.getString(R.string.shortcut_on_label))
                .setIcon(icon).setIntent(onIntent).build()
            val off = ShortcutInfo.Builder(context, ID_OFF)
                .setShortLabel(context.getString(R.string.shortcut_off_label))
                .setLongLabel(context.getString(R.string.shortcut_off_label))
                .setIcon(icon).setIntent(offIntent).build()
            manager.dynamicShortcuts = listOf(on, off)

            val next = if (hasOn) off else on
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_IMMUTABLE else 0
            val callback = PendingIntent.getBroadcast(
                context, if (hasOn) 1 else 0,
                Intent(context, ShortcutPinReceiver::class.java).setAction(ACTION_PIN_RESULT),
                flags,
            )
            manager.requestPinShortcut(next, callback.intentSender)
        } catch (e: Throwable) {
            Log.e(TAG, "pin shortcut failed", e)
        }
    }
}

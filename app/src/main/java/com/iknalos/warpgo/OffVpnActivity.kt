package com.iknalos.warpgo

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import com.iknalos.warpgo.core.TunnelController

/** Home-screen shortcut from v1.0.6: disconnect without opening the app. */
class OffVpnActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            TunnelController.disconnect(applicationContext)
            Toast.makeText(this, R.string.shortcut_off, Toast.LENGTH_SHORT).show()
        } catch (e: Throwable) {
            Toast.makeText(this, getString(R.string.warp_error, e.message ?: e.toString()), Toast.LENGTH_LONG).show()
        }
        finish()
    }
}

package com.iknalos.warpgo

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.widget.Toast
import com.iknalos.warpgo.core.TunnelController

/** Home-screen shortcut from v1.0.6: connect with MASQUE HTTP/3. */
class OnVpnActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            val prepare = VpnService.prepare(this)
            if (prepare != null) {
                startActivityForResult(prepare, REQ_VPN)
            } else {
                connectNow()
            }
        } catch (e: Throwable) {
            Toast.makeText(this, getString(R.string.warp_error, e.message ?: e.toString()), Toast.LENGTH_LONG).show()
            finish()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_VPN) {
            if (resultCode == RESULT_OK) connectNow()
            else {
                Toast.makeText(this, R.string.vpn_permission_required, Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    private fun connectNow() {
        try {
            val running = runCatching { WarpManager.stats().running }.getOrDefault(false)
            if (!running) TunnelController.connectMode(applicationContext, Mode.MASQUE_H3)
            Toast.makeText(this, R.string.shortcut_on, Toast.LENGTH_SHORT).show()
        } catch (e: Throwable) {
            Toast.makeText(this, getString(R.string.warp_error, e.message ?: e.toString()), Toast.LENGTH_LONG).show()
        }
        finish()
    }

    companion object { private const val REQ_VPN = 20001 }
}

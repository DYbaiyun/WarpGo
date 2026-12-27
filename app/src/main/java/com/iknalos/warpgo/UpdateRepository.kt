package com.iknalos.warpgo

import android.content.Context
import com.iknalos.warpgo.update.UpdateInfo
import com.iknalos.warpgo.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Shared, non-blocking update state. The actual download/checksum code stays in Updater. */
object UpdateRepository {
    @Volatile var latest: UpdateInfo? = null
        private set
    @Volatile var lastError: String? = null
        private set
    private val checkLock = Mutex()
    @Volatile private var lastCheckedAt = 0L

    suspend fun check(manual: Boolean): UpdateInfo? = checkLock.withLock {
        if (!manual && System.currentTimeMillis() - lastCheckedAt in 0..30_000) return latest
        return try {
            val info = withContext(Dispatchers.IO) { Updater.check() }
            latest = info
            lastError = null
            lastCheckedAt = System.currentTimeMillis()
            info
        } catch (e: Exception) {
            lastError = e.message ?: e.toString()
            lastCheckedAt = System.currentTimeMillis()
            if (manual) null else latest
        }
    }

    fun available(context: Context): UpdateInfo? {
        val info = latest ?: return null
        return info.takeIf { it.build > Updater.installedBuild(context) }
    }
}

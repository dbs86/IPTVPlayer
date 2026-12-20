package com.david.iptvplayer.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps big provider downloads (channel lists, movie and show catalogues) on the device so the
 * app opens straight into them instead of downloading everything on every launch.
 */
@Singleton
class DiskCache @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val dir = File(context.filesDir, "catalogue").apply { mkdirs() }

    fun fileFor(key: String) = File(dir, "c" + Integer.toHexString(key.hashCode()) + ".json")

    /** The saved text for [key] and how old it is in milliseconds, or null if nothing is saved. */
    fun read(key: String): Pair<String, Long>? {
        val file = fileFor(key)
        if (!file.exists()) return null
        return try {
            file.readText() to (System.currentTimeMillis() - file.lastModified())
        } catch (e: Exception) {
            null
        }
    }

    fun write(key: String, text: String) {
        try {
            val file = fileFor(key)
            val tmp = File(dir, file.name + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        } catch (e: Exception) {
            // The cache is only a speed-up; ignore a full disk or similar.
        }
    }

    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }
}

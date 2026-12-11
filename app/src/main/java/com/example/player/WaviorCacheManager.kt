package com.example.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

@OptIn(UnstableApi::class)
object WaviorCacheManager {
    private const val MAX_CACHE_BYTES = 200L * 1024L * 1024L // 200 MB
    private const val CACHE_DIR_NAME = "wavior_exoplayer_cache"

    @Volatile
    private var cache: SimpleCache? = null

    fun getCache(context: Context): SimpleCache {
        return cache ?: synchronized(this) {
            cache ?: run {
                val cacheDir = File(context.applicationContext.cacheDir, CACHE_DIR_NAME)
                if (!cacheDir.exists()) cacheDir.mkdirs()
                SimpleCache(
                    cacheDir,
                    LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES),
                    StandaloneDatabaseProvider(context.applicationContext)
                ).also { cache = it }
            }
        }
    }

    fun getCacheSizeBytes(context: Context): Long {
        val activeCache = cache
        if (activeCache != null) {
            return runCatching { activeCache.cacheSpace }.getOrDefault(0L)
        }
        val cacheDir = File(context.applicationContext.cacheDir, CACHE_DIR_NAME)
        return directorySizeBytes(cacheDir)
    }

    fun clearCache(context: Context): Long {
        val activeCache = cache
        if (activeCache != null) {
            runCatching {
                activeCache.keys.toList().forEach { key ->
                    activeCache.removeResource(key)
                }
            }
        } else {
            val cacheDir = File(context.applicationContext.cacheDir, CACHE_DIR_NAME)
            cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        }
        return getCacheSizeBytes(context)
    }

    private fun directorySizeBytes(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { directorySizeBytes(it) } ?: 0L
    }
}

package com.example.midikaraokeplayer.util

import android.content.Context

/**
 * Application-level persistent download state store.
 * Prevents in-app download progress modals from vanishing during Android system Activity recreations or focus changes.
 */
object DownloadStateStore {

    private const val PREFS_NAME = "bossing_download_state"
    private const val KEY_IS_DOWNLOADING = "is_downloading"
    private const val KEY_DOWNLOAD_ID = "active_download_id"

    fun setDownloading(context: Context, downloadId: Long, isDownloading: Boolean) {
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_DOWNLOAD_ID, downloadId)
                .putBoolean(KEY_IS_DOWNLOADING, isDownloading)
                .apply()
        }
    }

    fun isDownloading(context: Context): Boolean {
        return runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_IS_DOWNLOADING, false)
        }.getOrDefault(false)
    }

    fun getDownloadId(context: Context): Long {
        return runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getLong(KEY_DOWNLOAD_ID, -1L)
        }.getOrDefault(-1L)
    }

    fun clear(context: Context) {
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
        }
    }
}

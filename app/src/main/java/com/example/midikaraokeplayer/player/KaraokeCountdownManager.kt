package com.example.midikaraokeplayer.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.midikaraokeplayer.R
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages loading and caching of BosSing Custom Countdown images (4, 3, 2, 1, GO!).
 *
 * Scans `/sdcard/BosSing/CountDown/` and related storage volumes for:
 * - Countdown_4.png (Step 4)
 * - Countdown_3.png (Step 3)
 * - Countdown_2.png (Step 2)
 * - Countdown_1.png (Step 1)
 * - Countdown_0.png (Step 0: GO!)
 *
 * If external custom images are not found, falls back gracefully to bundled drawables:
 * `R.drawable.countdown_4` through `R.drawable.countdown_0`.
 */
class KaraokeCountdownManager(private val context: Context) {

    companion object {
        private const val TAG = "KaraokeCountdownManager"

        val FALLBACK_DRAWABLES = mapOf(
            4 to R.drawable.countdown_4,
            3 to R.drawable.countdown_3,
            2 to R.drawable.countdown_2,
            1 to R.drawable.countdown_1,
            0 to R.drawable.countdown_0
        )
    }

    private val bitmapCache = ConcurrentHashMap<Int, ImageBitmap>()

    init {
        preloadImages()
    }

    /**
     * Preloads all countdown step images into memory on a background thread.
     */
    fun preloadImages() {
        Thread {
            for (step in 0..4) {
                loadImageForStep(step)
            }
        }.apply {
            name = "CountdownImagePreloader"
            priority = Thread.MIN_PRIORITY
            isDaemon = true
            start()
        }
    }

    /**
     * Gets the cached [ImageBitmap] for the given step (0..4), loading it if necessary.
     */
    fun getImageForStep(step: Int): ImageBitmap? {
        val cached = bitmapCache[step]
        if (cached != null) return cached
        return loadImageForStep(step)
    }

    /**
     * Resolves the fallback Android drawable resource ID for a given step.
     */
    fun getFallbackDrawableRes(step: Int): Int {
        return FALLBACK_DRAWABLES[step] ?: R.drawable.countdown_0
    }

    private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
        val (height: Int, width: Int) = options.outHeight to options.outWidth
        var inSampleSize = 1

        if (height > reqHeight || width > reqWidth) {
            val halfHeight: Int = height / 2
            val halfWidth: Int = width / 2

            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun loadImageForStep(step: Int): ImageBitmap? {
        val maxTargetPx = 384

        // 1. Check external storage /sdcard/BosSing/CountDown/
        val customFile = findCustomFile(step)
        if (customFile != null && customFile.exists() && customFile.canRead()) {
            try {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(customFile.absolutePath, boundsOpts)

                val sampleSize = calculateInSampleSize(boundsOpts, maxTargetPx, maxTargetPx)
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val bmp = BitmapFactory.decodeFile(customFile.absolutePath, decodeOpts)
                if (bmp != null) {
                    val imageBmp = bmp.asImageBitmap()
                    bitmapCache[step] = imageBmp
                    return imageBmp
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to decode custom countdown image from ${customFile.absolutePath}", t)
            }
        }

        // 2. Fall back to bundled resources in APK (safely downsampled to prevent OOM on Android TV)
        val resId = FALLBACK_DRAWABLES[step] ?: return null
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(context.resources, resId, boundsOpts)

            val sampleSize = calculateInSampleSize(boundsOpts, maxTargetPx, maxTargetPx)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bmp = BitmapFactory.decodeResource(context.resources, resId, decodeOpts)
            if (bmp != null) {
                val imageBmp = bmp.asImageBitmap()
                bitmapCache[step] = imageBmp
                imageBmp
            } else null
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to decode bundled countdown drawable for step $step", t)
            null
        }
    }

    private fun findCustomFile(step: Int): File? {
        val candidateDirs = listOf(
            File("/storage/emulated/0/BosSing/CountDown"),
            File("/sdcard/BosSing/CountDown"),
            File("/storage/emulated/0/BosSing/Countdown"),
            File("/sdcard/BosSing/Countdown"),
            File("/storage/emulated/0/BosSing/countdown"),
            File("/sdcard/BosSing/countdown")
        )

        val candidateNames = listOf(
            "Countdown_$step.png",
            "countdown_$step.png",
            "Countdown_$step.webp",
            "countdown_$step.webp",
            "Countdown_$step.jpg",
            "countdown_$step.jpg",
            "$step.png",
            "$step.webp"
        )

        for (dir in candidateDirs) {
            if (dir.exists() && dir.isDirectory) {
                for (name in candidateNames) {
                    val file = File(dir, name)
                    if (file.exists() && file.length() > 0) {
                        return file
                    }
                }
            }
        }
        return null
    }

    /**
     * Releases cached bitmaps to reclaim memory.
     */
    fun clearCache() {
        bitmapCache.clear()
    }
}

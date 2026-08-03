package com.countdown.widget.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File

/**
 * Owns the app's copies of user-chosen background photos.
 *
 * The photo picker hands back a temporary `content://` grant: it is scoped to the
 * process that asked for it and does not survive a reboot. A widget rendering from
 * one would lose its background, so on save the chosen image is decoded, downsized,
 * and written into internal storage, and the URI of *that* file is what gets
 * persisted on the countdown.
 *
 * Downsizing is not optional, and it is not about disk. A bitmap handed to Glance
 * travels to the launcher through a Binder transaction with a hard payload limit
 * of roughly 1-2 MB. Over that, the launcher drops the update *silently* - no
 * crash, no log the user can see, the widget just keeps whatever it drew last.
 * That is why every decode here is bounded by an explicit pixel budget rather
 * than by whatever the source image happens to be.
 */
class BackgroundImageStore(private val context: Context) {

    private val directory: File
        get() = File(context.filesDir, DIRECTORY_NAME).apply { mkdirs() }

    /**
     * Copies [source] into internal storage and returns the stored file's URI, or
     * `null` if the image could not be read or decoded.
     *
     * [countdownKey] scopes the filename so re-picking for the same countdown
     * replaces its previous image rather than accumulating orphans.
     */
    fun save(source: Uri, countdownKey: String): String? {
        // Stored at the widget budget, so the file on disk is already small enough
        // to render without any further shrinking at read time.
        val bitmap = decodeBounded(source, STORE_MAX_EDGE_PX, Bitmap.Config.ARGB_8888)
            ?: return null
        val target = File(directory, fileNameFor(countdownKey))

        return try {
            target.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }
            Uri.fromFile(target).toString()
        } catch (_: Exception) {
            // A failed copy must not block saving the countdown itself; the
            // countdown simply keeps its theme colour.
            target.delete()
            null
        } finally {
            bitmap.recycle()
        }
    }

    /** Deletes the stored copy at [uri], if the app owns it. No-op otherwise. */
    fun delete(uri: String?) {
        val file = fileOf(uri) ?: return
        // Only ever delete inside our own directory: a stray value must not be
        // able to point this at something else.
        if (file.parentFile?.absolutePath == directory.absolutePath) file.delete()
    }

    /**
     * Decodes [uri] for the in-app card.
     *
     * Returns `null` when the file is gone or undecodable, which callers render as
     * the theme's flat colour rather than as an error.
     */
    fun loadBitmap(uri: String?): Bitmap? {
        if (uri.isNullOrBlank()) return null
        return runCatching {
            decodeBounded(Uri.parse(uri), STORE_MAX_EDGE_PX, Bitmap.Config.ARGB_8888)
        }.getOrNull()
    }

    /**
     * Decodes [uri] for the home screen widget, under the stricter budget that
     * keeps the bitmap inside the RemoteViews payload limit.
     *
     * Separate from [loadBitmap] because the two surfaces have different ceilings:
     * the in-app card is drawn in this process and can afford a larger bitmap,
     * while anything bound for the launcher has to cross a Binder transaction.
     * RGB_565 halves the byte count and costs nothing visible - a background photo
     * has no alpha channel to preserve.
     */
    fun loadWidgetBitmap(uri: String?): Bitmap? {
        if (uri.isNullOrBlank()) return null
        return runCatching {
            decodeBounded(Uri.parse(uri), WIDGET_MAX_EDGE_PX, Bitmap.Config.RGB_565)
        }.getOrNull()
    }

    /** Whether [uri] still resolves to a readable stored image. */
    fun exists(uri: String?): Boolean = fileOf(uri)?.exists() == true

    private fun fileOf(uri: String?): File? {
        if (uri.isNullOrBlank()) return null
        val parsed = runCatching { Uri.parse(uri) }.getOrNull() ?: return null
        // Only file:// URIs are ours; a content:// value predates this store.
        val path = parsed.path?.takeIf { parsed.scheme == null || parsed.scheme == "file" }
        return path?.let(::File)
    }

    /**
     * Decodes [uri] with its longest edge held at or below [maxEdgePx].
     *
     * Two passes. First a bounds-only read, so a 12 MP source is never fully
     * decoded just to be thrown away. Then a sampled decode, followed by an exact
     * rescale: `inSampleSize` only moves in powers of two, so sampling alone
     * leaves the result anywhere up to 2x over budget. Sampling gets it close
     * cheaply; the rescale lands it exactly.
     */
    private fun decodeBounded(uri: Uri, maxEdgePx: Int, config: Bitmap.Config): Bitmap? {
        // A bounds-only pass always returns null; outWidth is what reports success.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        decode(uri, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, maxEdgePx)
            inPreferredConfig = config
        }
        val sampled = decode(uri, options) ?: return null
        return scaleToBudget(sampled, maxEdgePx)
    }

    /**
     * Shrinks [bitmap] so its longest edge is exactly [maxEdgePx], if it is over.
     *
     * Returns the input untouched when already within budget, so the common case
     * allocates nothing.
     */
    private fun scaleToBudget(bitmap: Bitmap, maxEdgePx: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxEdgePx) return bitmap

        val ratio = maxEdgePx.toDouble() / longest
        val width = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val height = (bitmap.height * ratio).toInt().coerceAtLeast(1)

        return Bitmap.createScaledBitmap(bitmap, width, height, true).also { scaled ->
            // createScaledBitmap can hand back the same instance; only recycle a copy.
            if (scaled !== bitmap) bitmap.recycle()
        }
    }

    /**
     * Reads [uri] through whichever path fits its scheme.
     *
     * `file://` URIs are decoded directly: they are the app's own copies, and
     * going through the content resolver for them adds a failure mode - some
     * resolvers refuse a bare file URI - for no benefit. Anything else (the
     * picker's `content://`) goes through the resolver, which is the only way to
     * read it.
     */
    private fun decode(uri: Uri, options: BitmapFactory.Options): Bitmap? = runCatching {
        val path = uri.path
        if ((uri.scheme == null || uri.scheme == "file") && path != null) {
            // Checked explicitly: decodeFile reports a missing or empty file only
            // by returning null, and not every implementation does even that.
            // "The file is gone" is a reachable state - the user can clear app
            // data - and it has to resolve to the theme colour, not a stray bitmap.
            val file = File(path)
            if (!file.isFile || file.length() == 0L) return@runCatching null
            BitmapFactory.decodeFile(path, options)
        } else {
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            }
        }
    }.getOrNull()

    companion object {
        private const val DIRECTORY_NAME = "countdown_backgrounds"
        private const val JPEG_QUALITY = 85

        /**
         * Longest edge for the stored copy and the in-app card.
         *
         * 800px covers the largest card on a high-density screen. Because the file
         * is written at this size, the widget's read never has to shrink much.
         */
        internal const val STORE_MAX_EDGE_PX = 800

        /**
         * Longest edge for a bitmap bound for the launcher.
         *
         * 600px at RGB_565 is ~0.7 MB at worst, against a Binder payload ceiling
         * of roughly 1-2 MB. A widget occupies a few hundred dp, so this is past
         * the point where more pixels are visible - it is headroom, not detail
         * being thrown away.
         */
        internal const val WIDGET_MAX_EDGE_PX = 600

        private fun fileNameFor(countdownKey: String): String = "bg_$countdownKey.jpg"

        /**
         * Smallest power-of-two sample size that brings the longest edge to
         * [maxEdgePx] or below. Visible for test.
         *
         * The bound is an upper one. An earlier version looped while the *halved*
         * edge stayed at or above the target, which is the opposite condition: it
         * guaranteed the result was never smaller than the target and left a
         * typical phone photo at ~2000px / 11 MB, over the RemoteViews limit, so
         * the launcher discarded the widget update without a word.
         */
        internal fun sampleSizeFor(width: Int, height: Int, maxEdgePx: Int): Int {
            val longest = maxOf(width, height)
            if (longest <= 0) return 1

            var sample = 1
            while (longest / sample > maxEdgePx) sample *= 2
            return sample
        }
    }
}

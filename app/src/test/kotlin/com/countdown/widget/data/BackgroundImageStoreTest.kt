package com.countdown.widget.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Covers the store that makes a picked photo outlive the picker's grant.
 *
 * The interesting cases are the failure ones: a missing file, a foreign URI, a
 * value pointing outside the store's own directory. Each must degrade rather than
 * throw, because every one of them is reachable from real stored data.
 */
@RunWith(RobolectricTestRunner::class)
class BackgroundImageStoreTest {

    private lateinit var context: Context
    private lateinit var store: BackgroundImageStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = BackgroundImageStore(context)
    }

    /** Writes a real JPEG into cache and returns its URI, as a stand-in for a pick. */
    private fun sourceImage(name: String = "source.jpg", size: Int = 64): Uri {
        val file = File(context.cacheDir, name)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bitmap.recycle()
        return Uri.fromFile(file)
    }

    // --- Saving ---------------------------------------------------------------

    @Test
    fun `saving copies the image into app storage`() {
        val stored = store.save(sourceImage(), countdownKey = "7")

        assertNotNull("save should return a URI", stored)
        assertTrue("stored copy should exist", store.exists(stored))
    }

    @Test
    fun `the stored uri is not the source uri`() {
        val source = sourceImage()

        val stored = store.save(source, countdownKey = "7")

        // The whole point: what gets persisted is the app's own file, not the
        // caller's URI, which may be a temporary grant.
        assertTrue(stored != source.toString())
    }

    @Test
    fun `the stored copy lives inside app internal storage`() {
        val stored = store.save(sourceImage(), countdownKey = "7")

        // Compared as files, not strings: a file:// URI percent-encodes a Windows
        // path, so a prefix check on the raw string would fail spuriously.
        val file = File(Uri.parse(stored!!).path!!)
        assertEquals(context.filesDir.name, file.parentFile!!.parentFile!!.name)
        assertTrue("stored outside the backgrounds directory", file.absolutePath.contains("countdown_backgrounds"))
    }

    @Test
    fun `re-saving for the same countdown replaces rather than accumulates`() {
        val first = store.save(sourceImage("a.jpg"), countdownKey = "7")
        val second = store.save(sourceImage("b.jpg"), countdownKey = "7")

        assertEquals(first, second)
        val directory = File(Uri.parse(second!!).path!!).parentFile!!
        assertEquals(1, directory.listFiles()!!.size)
    }

    @Test
    fun `different countdowns get separate files`() {
        val first = store.save(sourceImage("a.jpg"), countdownKey = "7")
        val second = store.save(sourceImage("b.jpg"), countdownKey = "8")

        assertTrue(first != second)
        assertTrue(store.exists(first))
        assertTrue(store.exists(second))
    }

    @Test
    fun `saving an unreadable source returns null`() {
        val missing = Uri.fromFile(File(context.cacheDir, "does-not-exist.jpg"))

        assertNull(store.save(missing, countdownKey = "7"))
    }

    @Test
    fun `saving a non-image does not throw`() {
        // Robolectric's BitmapFactory shadow decodes any byte stream, so the
        // null-on-undecodable path cannot be asserted here - only that a garbage
        // input is handled rather than propagating an exception.
        val garbage = File(context.cacheDir, "notes.txt").apply { writeText("not an image") }

        store.save(Uri.fromFile(garbage), countdownKey = "7")
    }

    // --- Loading --------------------------------------------------------------

    @Test
    fun `a saved image can be loaded back`() {
        val stored = store.save(sourceImage(), countdownKey = "7")

        assertNotNull(store.loadBitmap(stored))
    }

    @Test
    fun `loading null or blank yields null`() {
        assertNull(store.loadBitmap(null))
        assertNull(store.loadBitmap(""))
        assertNull(store.loadBitmap("   "))
    }

    @Test
    fun `a saved image can be loaded for the widget`() {
        val stored = store.save(sourceImage(size = 2000), countdownKey = "7")

        assertNotNull("the widget must be able to decode a stored image", store.loadWidgetBitmap(stored))
    }

    @Test
    fun `the widget decode stays within its pixel budget`() {
        val stored = store.save(sourceImage(size = 2000), countdownKey = "7")

        val bitmap = store.loadWidgetBitmap(stored)!!
        assertTrue(
            "widget bitmap is ${bitmap.width}x${bitmap.height}, over budget",
            maxOf(bitmap.width, bitmap.height) <= BackgroundImageStore.WIDGET_MAX_EDGE_PX,
        )
    }

    @Test
    fun `the widget decode stays within the payload limit`() {
        val stored = store.save(sourceImage(size = 4000), countdownKey = "7")

        val bitmap = store.loadWidgetBitmap(stored)!!
        assertTrue(
            "widget bitmap is ${bitmap.byteCount / 1024}KB, too close to the payload limit",
            bitmap.byteCount <= BINDER_SAFE_BYTES,
        )
    }

    @Test
    fun `the stored file is already within the store budget`() {
        val stored = store.save(sourceImage(size = 4000), countdownKey = "7")

        val bitmap = store.loadBitmap(stored)!!
        assertTrue(
            "stored image decodes to ${bitmap.width}x${bitmap.height}, over budget",
            maxOf(bitmap.width, bitmap.height) <= BackgroundImageStore.STORE_MAX_EDGE_PX,
        )
    }

    @Test
    fun `loading null or blank for the widget yields null`() {
        assertNull(store.loadWidgetBitmap(null))
        assertNull(store.loadWidgetBitmap(""))
    }

    @Test
    fun `a missing file yields null on the widget path too`() {
        val gone = Uri.fromFile(File(context.filesDir, "countdown_backgrounds/bg_gone.jpg"))

        assertNull(store.loadWidgetBitmap(gone.toString()))
    }

    @Test
    fun `loading a missing file yields null rather than throwing`() {
        // This is the "user cleared their data" path, and it must render as the
        // theme colour rather than crash the widget.
        val gone = Uri.fromFile(File(context.filesDir, "countdown_backgrounds/bg_gone.jpg"))

        assertNull(store.loadBitmap(gone.toString()))
    }

    @Test
    fun `loading a malformed uri does not throw`() {
        // The contract that matters is that a stray stored value cannot crash the
        // widget. Whether it decodes to null depends on the platform's decoder.
        store.loadBitmap("not a uri at all")
        store.loadBitmap("://broken")
    }

    // --- Deleting -------------------------------------------------------------

    @Test
    fun `deleting removes the stored copy`() {
        val stored = store.save(sourceImage(), countdownKey = "7")

        store.delete(stored)

        assertFalse(store.exists(stored))
    }

    @Test
    fun `deleting null or blank is a no-op`() {
        store.delete(null)
        store.delete("")
    }

    @Test
    fun `deleting refuses a path outside the store`() {
        val outsider = File(context.filesDir, "important.txt").apply { writeText("keep me") }

        store.delete(Uri.fromFile(outsider).toString())

        // A stray stored value must not be able to delete arbitrary app files.
        assertTrue("a file outside the store was deleted", outsider.exists())
    }

    @Test
    fun `exists is false for an unsaved uri`() {
        assertFalse(store.exists(null))
        assertFalse(store.exists(""))
        assertFalse(store.exists("file:///nope/missing.jpg"))
    }

    // --- Downsampling ---------------------------------------------------------

    @Test
    fun `a small image is not downsampled`() {
        assertEquals(1, BackgroundImageStore.sampleSizeFor(400, 300, WIDGET_MAX))
    }

    @Test
    fun `an image exactly at the target is not downsampled`() {
        assertEquals(1, BackgroundImageStore.sampleSizeFor(600, 600, WIDGET_MAX))
        assertEquals(1, BackgroundImageStore.sampleSizeFor(800, 600, STORE_MAX))
    }

    @Test
    fun `a large image is downsampled by a power of two`() {
        // 4000px longest edge against a 600px target: /8 = 500, the first power of
        // two that lands at or below it.
        assertEquals(8, BackgroundImageStore.sampleSizeFor(4000, 3000, WIDGET_MAX))
        assertEquals(16, BackgroundImageStore.sampleSizeFor(8000, 6000, WIDGET_MAX))
    }

    @Test
    fun `the sample size is always a power of two`() {
        // inSampleSize is only honoured at powers of two; anything else is rounded
        // down by the decoder, which would put the result back over budget.
        PHOTO_SIZES.forEach { (w, h) ->
            val sample = BackgroundImageStore.sampleSizeFor(w, h, WIDGET_MAX)
            assertTrue(
                "${w}x$h gave sample $sample, not a power of two",
                sample > 0 && sample and (sample - 1) == 0,
            )
        }
    }

    @Test
    fun `downsampling brings the longest edge to the target or below`() {
        // This is the regression that mattered: the previous implementation
        // guaranteed the opposite bound, leaving a normal phone photo at ~2000px.
        listOf(WIDGET_MAX, STORE_MAX).forEach { target ->
            PHOTO_SIZES.forEach { (w, h) ->
                val sample = BackgroundImageStore.sampleSizeFor(w, h, target)
                val longest = maxOf(w, h) / sample
                assertTrue(
                    "${w}x$h sampled by $sample gives ${longest}px, over the ${target}px budget",
                    longest <= target,
                )
            }
        }
    }

    @Test
    fun `no sampled photo can exceed the RemoteViews payload limit`() {
        // The failure this guards is silent: over the Binder limit the launcher
        // drops the update and the widget keeps its old background, with no crash
        // and nothing the user can see.
        PHOTO_SIZES.forEach { (w, h) ->
            val sample = BackgroundImageStore.sampleSizeFor(w, h, WIDGET_MAX)
            // RGB_565 is what the widget path decodes with: 2 bytes per pixel.
            val bytes = (w / sample) * (h / sample) * 2
            assertTrue(
                "${w}x$h decodes to ${bytes / 1024}KB, too close to the payload limit",
                bytes <= BINDER_SAFE_BYTES,
            )
        }
    }

    @Test
    fun `the sample size never drops below one`() {
        // A zero or negative sample size makes BitmapFactory throw.
        assertTrue(BackgroundImageStore.sampleSizeFor(0, 0, WIDGET_MAX) >= 1)
        assertTrue(BackgroundImageStore.sampleSizeFor(1, 1, WIDGET_MAX) >= 1)
    }

    @Test
    fun `orientation does not change the sample size`() {
        assertEquals(
            BackgroundImageStore.sampleSizeFor(4000, 3000, WIDGET_MAX),
            BackgroundImageStore.sampleSizeFor(3000, 4000, WIDGET_MAX),
        )
    }

    @Test
    fun `a tighter budget never samples less aggressively`() {
        PHOTO_SIZES.forEach { (w, h) ->
            assertTrue(
                "${w}x$h: the widget budget must sample at least as hard as the store",
                BackgroundImageStore.sampleSizeFor(w, h, WIDGET_MAX) >=
                    BackgroundImageStore.sampleSizeFor(w, h, STORE_MAX),
            )
        }
    }

    @Test
    fun `the widget budget is tighter than the store budget`() {
        assertTrue(
            BackgroundImageStore.WIDGET_MAX_EDGE_PX < BackgroundImageStore.STORE_MAX_EDGE_PX,
        )
    }

    @Test
    fun `both budgets sit in the specified range`() {
        listOf(WIDGET_MAX, STORE_MAX).forEach { budget ->
            assertTrue("$budget is outside the 600-800px range", budget in 600..800)
        }
    }

    private companion object {
        val WIDGET_MAX = BackgroundImageStore.WIDGET_MAX_EDGE_PX
        val STORE_MAX = BackgroundImageStore.STORE_MAX_EDGE_PX

        /** Real capture sizes, from a 2MP selfie up to a 48MP sensor. */
        val PHOTO_SIZES = listOf(
            1920 to 1080,
            2000 to 1500,
            3000 to 4000,
            4032 to 3024,
            6000 to 8000,
            8000 to 6000,
        )

        /**
         * Byte ceiling a widget bitmap is held to.
         *
         * The Binder transaction limit is around 1 MB in practice; 800KB leaves
         * room for the rest of the RemoteViews payload alongside the image.
         */
        const val BINDER_SAFE_BYTES = 800 * 1024
    }
}

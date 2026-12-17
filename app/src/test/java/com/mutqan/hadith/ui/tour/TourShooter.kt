package com.mutqan.hadith.ui.tour

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.unit.Density
import com.mutqan.hadith.ui.common.LocalOpenCompanion
import com.mutqan.hadith.ui.common.LocalOpenNarrator
import com.mutqan.hadith.ui.theme.Accent
import com.mutqan.hadith.ui.theme.MutqanHadithTheme
import com.mutqan.hadith.ui.theme.appAccent
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.io.File

/**
 * The screenshot tour's modes. Each one is a folder of PNGs under MUTQAN_TOUR_OUT, named for what
 * the reviewer compares: language, theme, then the size or text scale when it differs from a phone.
 * The window size and language come from each mode's `@Config` in [UiTourModes]; the theme and the
 * text scale are applied here.
 */
enum class TourMode(val folder: String, val dark: Boolean, val fontScale: Float = 1f) {
    AR_LIGHT("ar-light", dark = false),
    AR_DARK("ar-dark", dark = true),
    EN_LIGHT("en-light", dark = false),
    EN_DARK("en-dark", dark = true),
    AR_SMALL("ar-small", dark = false),
    AR_LARGE_TEXT("ar-large-text", dark = false, fontScale = 1.3f),
    AR_FULL("ar-full", dark = false),
}

/** The folder the tour writes to, or null when the tour is not asked for (an ordinary test run). */
val tourOut: File? = System.getenv("MUTQAN_TOUR_OUT")?.takeIf { it.isNotBlank() }?.let(::File)

/** Redesign prototype: MUTQAN_ACCENT=emerald draws the tour in the emerald accent; red ink otherwise. */
val tourAccent: Accent = if (System.getenv("MUTQAN_ACCENT").equals("emerald", ignoreCase = true)) Accent.Emerald else Accent.RedInk

/**
 * Shows content in a [TourMode] and saves what is on screen as `<out>/<mode folder>/<name>.png`.
 *
 * Compose's `captureToImage()` times out under Robolectric (it waits for a hardware redraw that never
 * comes), so each window's root view is drawn into a bitmap instead; with native graphics that is the
 * real Android text and drawing stack. Dialogs and bottom sheets are windows of their own: they are
 * drawn over the screen in the order they opened, with the dim behind them.
 */
class TourShooter(private val compose: ComposeContentTestRule, private val mode: TourMode) {

    private var screen: View? = null

    fun show(content: @Composable () -> Unit) {
        compose.setContent {
            screen = LocalView.current
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, mode.fontScale),
                // Names render as links, as they do in the app; the taps go nowhere here.
                LocalOpenNarrator provides {},
                LocalOpenCompanion provides {},
            ) {
                appAccent = tourAccent
                MutqanHadithTheme(darkTheme = mode.dark, accent = tourAccent, content = content)
            }
        }
        settle()
    }

    /** Waits until nothing is loading: no spinner on screen and Compose idle. */
    fun settle() {
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate), useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        }
        compose.waitForIdle()
    }

    fun capture(name: String) {
        val out = checkNotNull(tourOut)
        settle()
        val base = checkNotNull(screen).rootView
        val bitmap = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        base.draw(canvas)
        for ((window, params) in windowsAbove(base)) {
            if (params != null && params.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0) {
                canvas.drawColor(android.graphics.Color.argb((params.dimAmount * 255).toInt(), 0, 0, 0))
            }
            val gravity = params?.gravity ?: Gravity.CENTER
            val x = when (gravity and Gravity.HORIZONTAL_GRAVITY_MASK) {
                Gravity.LEFT -> 0
                Gravity.RIGHT -> base.width - window.width
                else -> (base.width - window.width) / 2
            }
            val y = when (gravity and Gravity.VERTICAL_GRAVITY_MASK) {
                Gravity.TOP -> 0
                Gravity.BOTTOM -> base.height - window.height
                else -> (base.height - window.height) / 2
            }
            canvas.save()
            canvas.translate(x.toFloat(), y.toFloat())
            window.draw(canvas)
            canvas.restore()
        }
        val file = File(File(out, mode.folder), "$name.png")
        file.parentFile?.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The other windows on screen (dialogs, sheets, popups) in the order they were added. */
    @Suppress("UNCHECKED_CAST")
    private fun windowsAbove(base: View): List<Pair<View, WindowManager.LayoutParams?>> {
        val type = Class.forName("android.view.WindowManagerGlobal")
        val global = type.getMethod("getInstance").invoke(null)
        val views = type.getDeclaredField("mViews").apply { isAccessible = true }.get(global) as List<View>
        val params = type.getDeclaredField("mParams").apply { isAccessible = true }.get(global) as List<WindowManager.LayoutParams>
        val start = views.indexOf(base)
        return views.withIndex()
            .filter { (i, v) -> i > start && v.isShown && v.width > 0 && v.height > 0 }
            .map { (i, v) -> v to params.getOrNull(i) }
    }
}

/** Writes every failed step to `<out>/<mode folder>/_errors.txt`, one line each, so a run is checked by reading one file. */
class TourErrors(private val mode: TourMode) : TestWatcher() {
    override fun failed(e: Throwable, description: Description) {
        val out = tourOut ?: return
        val file = File(File(out, mode.folder), "_errors.txt")
        file.parentFile?.mkdirs()
        val where = e.stackTrace.firstOrNull { it.className.startsWith("com.mutqan") }
        file.appendText("tour problem: ${description.methodName}: ${e.javaClass.simpleName}: ${e.message?.lineSequence()?.firstOrNull()} (at $where)\n")
    }
}

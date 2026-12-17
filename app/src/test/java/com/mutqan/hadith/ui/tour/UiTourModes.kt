package com.mutqan.hadith.ui.tour

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// One class per mode: Robolectric fixes the window size, language and night mode per class, before the
// activity starts. Qualifiers starting with "+" add to robolectric.properties (Arabic); "en-" replaces it.
// Run one mode with --tests "*UiTourArLight", one step in all modes with --tests "*UiTour*.s05_*".

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "+w411dp-h891dp-xxhdpi")
class UiTourArLight : UiTour(TourMode.AR_LIGHT)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "+w411dp-h891dp-night-xxhdpi")
class UiTourArDark : UiTour(TourMode.AR_DARK)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w411dp-h891dp-xxhdpi")
class UiTourEnLight : UiTour(TourMode.EN_LIGHT)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w411dp-h891dp-night-xxhdpi")
class UiTourEnDark : UiTour(TourMode.EN_DARK)

/** A small, older phone: where text wraps and rows run out of room first. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "+w360dp-h640dp-xhdpi")
class UiTourArSmall : UiTour(TourMode.AR_SMALL)

/** Text at 130 %: the test for clipped tashkeel and rows that cannot grow. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "+w411dp-h891dp-xxhdpi")
class UiTourArLargeText : UiTour(TourMode.AR_LARGE_TEXT)

/** A very tall window, so a long screen shows whole in one picture (what lies below the fold). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "+w411dp-h2400dp-xhdpi")
class UiTourArFull : UiTour(TourMode.AR_FULL)

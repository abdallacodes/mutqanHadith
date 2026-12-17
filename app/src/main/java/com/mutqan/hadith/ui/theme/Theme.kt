package com.mutqan.hadith.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Redesign prototype: the accent the whole app is drawn in. [RedInk] is rubrication (red for titles,
 * transmission terms and the one main action, gold gone); [Emerald] is the same page with a deeper,
 * restrained emerald. The screenshot tour sets it from MUTQAN_ACCENT.
 */
enum class Accent { RedInk, Emerald }

var appAccent: Accent = Accent.RedInk

/** One accent's page in one mode: the few values the Material scheme and [MutqanColors] are built from. */
private class Page(
    val paper: Color, val raised: Color, val dim: Color,
    val ink: Color, val inkSoft: Color, val inkFaint: Color, val hairline: Color,
    val accent: Color, val onAccent: Color, val accentMist: Color, val onAccentMist: Color,
    val quiet: Color, val inverseAccent: Color,
)

private fun pageOf(accent: Accent, dark: Boolean): Page = when (accent) {
    Accent.RedInk -> if (!dark) Page(
        RubricPaper, RubricPaperRaised, RubricPaperDim, RubricInk, RubricInkSoft, RubricInkFaint, RubricHairline,
        RubricRed, RubricPaper, RubricRedMist, RubricRedDeep, RubricBrown, RubricRedLight,
    ) else Page(
        RubricNight, RubricNightRaised, RubricNightDim, RubricNightInk, RubricNightInkSoft, RubricNightInkFaint,
        RubricNightHairline, RubricRedLight, RubricRedLightDeep, RubricRedNightMist, RubricRedMist, RubricBrownLight, RubricRed,
    )
    Accent.Emerald -> if (!dark) Page(
        ForestPaper, ForestPaperRaised, ForestPaperDim, ForestInk, ForestInkSoft, ForestInkFaint, ForestHairline,
        ForestEmerald, Color.White, ForestEmeraldMist, ForestEmeraldDeep, ForestSage, ForestEmeraldLight,
    ) else Page(
        ForestNight, ForestNightRaised, ForestNightDim, ForestNightInk, ForestNightInkSoft, ForestNightInkFaint,
        ForestNightHairline, ForestEmeraldLight, ForestEmeraldLightDeep, ForestEmeraldNightMist, ForestEmeraldMist,
        ForestSageLight, ForestEmerald,
    )
}

// The page is the surface: cards are not lifted off it any more, so every container slot is the paper except
// the dim one (a quiet field, an input). Secondary is a neutral ink, not gold: the accent is the only colour.
private fun schemeOf(p: Page, dark: Boolean): ColorScheme {
    val scheme = if (dark) darkColorScheme() else lightColorScheme()
    return scheme.copy(
        primary = p.accent,
        onPrimary = p.onAccent,
        primaryContainer = p.accentMist,
        onPrimaryContainer = p.onAccentMist,
        inversePrimary = p.inverseAccent,
        secondary = p.inkSoft,
        onSecondary = p.paper,
        secondaryContainer = p.dim,
        onSecondaryContainer = p.ink,
        tertiary = p.inkSoft,
        onTertiary = p.paper,
        tertiaryContainer = p.dim,
        onTertiaryContainer = p.ink,
        background = p.paper,
        onBackground = p.ink,
        surface = p.paper,
        onSurface = p.ink,
        surfaceVariant = p.dim,
        onSurfaceVariant = p.inkSoft,
        surfaceTint = p.paper,
        surfaceBright = p.raised,
        surfaceDim = p.dim,
        surfaceContainerLowest = p.paper,
        surfaceContainerLow = p.paper,
        surfaceContainer = p.raised,
        surfaceContainerHigh = p.dim,
        surfaceContainerHighest = p.dim,
        outline = p.inkFaint,
        outlineVariant = p.hairline,
        error = if (dark) WrongDark else WrongLight,
        onError = if (dark) Color(0xFF410002) else Color.White,
        errorContainer = if (dark) WrongContainerDark else WrongContainerLight,
        onErrorContainer = if (dark) Color(0xFFFFDAD6) else Color(0xFF410002),
        inverseSurface = p.ink,
        inverseOnSurface = p.paper,
        scrim = Color.Black,
    )
}

/** Colors the Material scheme has no slot for: drill feedback and the mastery scale. */
@Immutable
data class MutqanColors(
    /** Red ink (or the emerald): screen and section titles, transmission terms in a chain, the hadith number. */
    val rubric: Color,
    /** Faint ink: margin notes that matter least (counts, dates), and the "not yet" mark. */
    val inkFaint: Color,
    val correct: Color,
    val correctContainer: Color,
    val wrong: Color,
    val wrongContainer: Color,
    val masteryLow: Color,
    val masteryMid: Color,
    val masteryHigh: Color,
    val heatStrong: Color,
    val heatFair: Color,
    val heatFragile: Color,
)

private fun extrasOf(p: Page, dark: Boolean) = MutqanColors(
    rubric = p.accent,
    inkFaint = p.inkFaint,
    correct = if (dark) CorrectDark else CorrectLight,
    correctContainer = if (dark) CorrectContainerDark else CorrectContainerLight,
    wrong = if (dark) WrongDark else WrongLight,
    wrongContainer = if (dark) WrongContainerDark else WrongContainerLight,
    // The scale runs from faint ink to the accent: no third hue, the ring's fill and percentage carry the rest.
    masteryLow = p.inkFaint,
    masteryMid = p.quiet,
    masteryHigh = p.accent,
    heatStrong = if (dark) HeatStrongDark else HeatStrongLight,
    heatFair = if (dark) HeatFairDark else HeatFairLight,
    heatFragile = if (dark) HeatFragileDark else HeatFragileLight,
)

private val LocalMutqanColors = staticCompositionLocalOf { extrasOf(pageOf(Accent.RedInk, false), false) }

object MutqanTheme {
    val colors: MutqanColors
        @Composable @ReadOnlyComposable get() = LocalMutqanColors.current
}

/**
 * Layout direction is not set here: Compose takes it from the app's locale, right-to-left for Arabic
 * and left-to-right for English. Brand colors are fixed (no dynamic color) so the accent holds on every phone.
 */
@Composable
fun MutqanHadithTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accent: Accent = appAccent,
    content: @Composable () -> Unit,
) {
    val page = pageOf(accent, darkTheme)
    CompositionLocalProvider(
        LocalMutqanColors provides extrasOf(page, darkTheme),
    ) {
        MaterialTheme(
            colorScheme = schemeOf(page, darkTheme),
            typography = Typography,
            content = content,
        )
    }
}

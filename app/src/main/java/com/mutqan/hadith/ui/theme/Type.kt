package com.mutqan.hadith.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.mutqan.hadith.R

/** Naskh face with tall ascenders/descenders, so full tashkeel is never clipped. */
val AmiriFamily = FontFamily(
    Font(R.font.amiri_regular, FontWeight.Normal),
    Font(R.font.amiri_bold, FontWeight.Bold),
)

/** The interface face: IBM Plex Sans Arabic (OFL, licenses/OFL-IBMPlexSansArabic.txt), with Latin digits of its own. */
val PlexArabicFamily = FontFamily(
    Font(R.font.plex_arabic_regular, FontWeight.Normal),
    Font(R.font.plex_arabic_medium, FontWeight.Medium),
    Font(R.font.plex_arabic_semibold, FontWeight.SemiBold),
)

/** Hadith text and Quranic quotes: generous line height keeps stacked diacritics apart. */
val MatnTextStyle = TextStyle(
    fontFamily = AmiriFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 25.sp,
    lineHeight = 48.sp,
)

val MatnCompactTextStyle = MatnTextStyle.copy(fontSize = 20.sp, lineHeight = 38.sp)

/** Narrator names in chains. */
val NarratorTextStyle = TextStyle(
    fontFamily = AmiriFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 20.sp,
    lineHeight = 34.sp,
)

/** A margin note: one quiet line beside the text (a takhrij, a stage, a count), never a pill. */
val MarginNoteStyle = TextStyle(
    fontFamily = PlexArabicFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 14.sp,
    lineHeight = 24.sp,
)

// The interface is set in Plex Arabic, a size larger than Material's default so it reads without squinting;
// titles are Amiri, as a scribe's heading would be. Line heights leave room for Arabic ascenders.
private fun plex(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = PlexArabicFamily, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private fun amiri(size: Int, line: Int) =
    TextStyle(fontFamily = AmiriFamily, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = line.sp)

val Typography = Typography(
    displayLarge = amiri(52, 68),
    displayMedium = amiri(42, 56),
    displaySmall = amiri(34, 48),
    headlineLarge = amiri(30, 44),
    headlineMedium = amiri(27, 40),
    headlineSmall = amiri(24, 36),
    titleLarge = amiri(23, 36),
    titleMedium = plex(17, 28, FontWeight.Medium),
    titleSmall = plex(15, 25, FontWeight.Medium),
    bodyLarge = plex(17, 30),
    bodyMedium = plex(16, 28),
    bodySmall = plex(14, 24),
    labelLarge = plex(15, 24, FontWeight.Medium),
    labelMedium = plex(13, 22, FontWeight.Medium),
    labelSmall = plex(12, 20, FontWeight.Medium),
)

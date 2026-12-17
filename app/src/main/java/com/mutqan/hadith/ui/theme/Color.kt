package com.mutqan.hadith.ui.theme

import androidx.compose.ui.graphics.Color

// Redesign prototype (proto/redesign): two accents over the same paper-and-ink page, chosen by [Accent].
// Contrast on the page (WCAG): ink 15, soft ink 8.2, red ink 6.7 (dark 7.6), emerald 8.3 (dark 10.1).

// -- A · Red ink (rubrication): warm paper, near-black ink, red for titles, transmission terms and the one main action.
val RubricPaper = Color(0xFFF7F1E5)
val RubricPaperRaised = Color(0xFFFBF7EE)
val RubricPaperDim = Color(0xFFEDE5D5)
val RubricInk = Color(0xFF1E1A16)
val RubricInkSoft = Color(0xFF4E463D)
val RubricInkFaint = Color(0xFF8F8476)
val RubricHairline = Color(0xFFD9CFBD)
val RubricRed = Color(0xFF9E2A17)
val RubricRedMist = Color(0xFFF3DED4)
val RubricRedDeep = Color(0xFF4A1209)
val RubricBrown = Color(0xFF7A6A55)

val RubricNight = Color(0xFF15120F)
val RubricNightRaised = Color(0xFF1D1915)
val RubricNightDim = Color(0xFF2A251F)
val RubricNightInk = Color(0xFFECE5D8)
val RubricNightInkSoft = Color(0xFFBDB2A3)
val RubricNightInkFaint = Color(0xFF7D7368)
val RubricNightHairline = Color(0xFF3A332B)
val RubricRedLight = Color(0xFFEE8A72)
val RubricRedLightDeep = Color(0xFF3A0D05)
val RubricRedNightMist = Color(0xFF4A1C12)
val RubricBrownLight = Color(0xFFC9B190)

// -- B · Emerald, deeper and restrained: cooler paper, green-black ink, one deep emerald.
val ForestPaper = Color(0xFFF6F4EE)
val ForestPaperRaised = Color(0xFFFBFAF6)
val ForestPaperDim = Color(0xFFE8E5DB)
val ForestInk = Color(0xFF17201C)
val ForestInkSoft = Color(0xFF414B46)
val ForestInkFaint = Color(0xFF8A938D)
val ForestHairline = Color(0xFFD5D2C6)
val ForestEmerald = Color(0xFF0A5240)
val ForestEmeraldMist = Color(0xFFD6E7DF)
val ForestEmeraldDeep = Color(0xFF03261C)
val ForestSage = Color(0xFF5E8676)

val ForestNight = Color(0xFF0E1412)
val ForestNightRaised = Color(0xFF151C19)
val ForestNightDim = Color(0xFF202925)
val ForestNightInk = Color(0xFFE3E8E5)
val ForestNightInkSoft = Color(0xFFB0BAB4)
val ForestNightInkFaint = Color(0xFF6F7A73)
val ForestNightHairline = Color(0xFF2E3833)
val ForestEmeraldLight = Color(0xFF86CDB3)
val ForestEmeraldLightDeep = Color(0xFF00382B)
val ForestEmeraldNightMist = Color(0xFF123F33)
val ForestSageLight = Color(0xFF8FB5A5)

// Feedback colors for drills, with light/dark variants (both accents).
val CorrectLight = Color(0xFF2E7D32)
val CorrectContainerLight = Color(0xFFD7F0D9)
val CorrectDark = Color(0xFF7BD38A)
val CorrectContainerDark = Color(0xFF173A1D)
val WrongLight = Color(0xFFB3261E)
val WrongContainerLight = Color(0xFFFADAD6)
val WrongDark = Color(0xFFFFB4AB)
val WrongContainerDark = Color(0xFF4A1612)

// Chain heatmap: forest green, ochre and coral for strong, fair and fragile links.
val HeatStrongLight = Color(0xFF2A7350)
val HeatFairLight = Color(0xFF9A6A12)
val HeatFragileLight = Color(0xFFC23B3B)
val HeatStrongDark = Color(0xFF6FCB9F)
val HeatFairDark = Color(0xFFE6B25A)
val HeatFragileDark = Color(0xFFFF8A80)

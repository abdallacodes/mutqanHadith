package com.mutqan.hadith.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertTopPositionInRootIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.mutqan.hadith.ui.common.UiState
import com.mutqan.hadith.ui.common.UiStateHost
import com.mutqan.hadith.ui.common.contentWidth
import com.mutqan.hadith.ui.theme.MutqanHadithTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The loaded content keeps the modifier its screen hands to [UiStateHost]. It once dropped it, and the
 * narrator page drew the narrator's name under the top bar (UI review 2026-12-17, P0-1).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "+w800dp-h1200dp")
class UiStateHostTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun loadedContentKeepsTheScaffoldPadding() {
        compose.setContent {
            MutqanHadithTheme {
                UiStateHost(UiState.Success("قزعة"), onRetry = {}, modifier = Modifier.padding(top = 64.dp)) { name ->
                    Text(name, Modifier.testTag("content"))
                }
            }
        }
        compose.onNodeWithTag("content").assertTopPositionInRootIsEqualTo(64.dp)
    }

    @Test
    fun loadedContentKeepsTheWidthCap() {
        compose.setContent {
            MutqanHadithTheme {
                UiStateHost(UiState.Success("قزعة"), onRetry = {}, modifier = Modifier.contentWidth()) { name ->
                    Text(name, Modifier.fillMaxWidth().testTag("content"))
                }
            }
        }
        compose.onNodeWithTag("content").assertWidthIsEqualTo(640.dp)
    }
}

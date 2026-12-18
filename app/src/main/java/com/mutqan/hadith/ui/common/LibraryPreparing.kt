package com.mutqan.hadith.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mutqan.hadith.R
import com.mutqan.hadith.data.library.LibraryUnpacking
import java.text.NumberFormat

/**
 * The whole screen while the bundled library is unpacked: what is going on, that it happens once, and how far it has
 * got by the bytes unpacked ([progress] 0..1, or [LibraryUnpacking.UNKNOWN] for a bar that only moves). No time is
 * promised: it depends on the phone.
 */
@Composable
fun LibraryPreparing(progress: Float, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.library_preparing), style = MaterialTheme.typography.titleLarge)
            if (progress == LibraryUnpacking.UNKNOWN) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Text(NumberFormat.getPercentInstance().format(progress), style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                stringResource(R.string.library_preparing_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

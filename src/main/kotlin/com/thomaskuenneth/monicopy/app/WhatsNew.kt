/*
 * Copyright 2017 - 2026 Thomas Kuenneth
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.thomaskuenneth.monicopy.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.thomaskuenneth.monicopy.generated.resources.Res
import com.thomaskuenneth.monicopy.generated.resources.title
import com.thomaskuenneth.monicopy.generated.resources.whats_new
import com.thomaskuenneth.monicopy.ui.DefaultFadingEdgeHeight
import com.thomaskuenneth.monicopy.ui.UIConstants.PREFERRED_HORIZONTAL_PADDING
import com.thomaskuenneth.monicopy.ui.fadingEdge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

private const val RELEASE_NOTES = "/whatsnew.md"

@Composable
fun WhatsNew(
    appVersion: String,
    modifier: Modifier = Modifier,
) {
    val notes by produceState(initialValue = emptyList()) {
        value = withContext(Dispatchers.IO) { readReleaseNotes() }
    }
    val scrollState = rememberScrollState()
    Column(
        modifier = modifier
            .padding(horizontal = PREFERRED_HORIZONTAL_PADDING)
            .fadingEdge(scrollState)
            .verticalScroll(scrollState)
            .padding(vertical = DefaultFadingEdgeHeight),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(Res.string.whats_new, stringResource(Res.string.title), appVersion),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.headlineSmall,
        )
        notes.forEach { note ->
            Text(
                text = "• ${note.removePrefix("- ")}",
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

private fun readReleaseNotes(): List<String> =
    checkNotNull(AppUiState::class.java.getResourceAsStream(RELEASE_NOTES)) { "$RELEASE_NOTES is not in the app" }
        .bufferedReader()
        .useLines { lines -> lines.filter { it.isNotBlank() }.toList() }

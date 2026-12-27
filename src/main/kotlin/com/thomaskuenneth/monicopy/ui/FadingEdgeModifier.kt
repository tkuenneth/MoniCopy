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
package com.thomaskuenneth.monicopy.ui

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

val DefaultFadingEdgeHeight = 16.dp

fun Modifier.fadingEdge(scrollableState: ScrollableState) = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()

        val fadeHeightPx = DefaultFadingEdgeHeight.toPx()
        val height = size.height
        if (height > 0) {
            val fits = height > 2 * fadeHeightPx
            val topFadeStop = if (fits) fadeHeightPx / height else 0.5f
            val bottomFadeStop = if (fits) (height - fadeHeightPx) / height else 0.5f

            val topAlpha = if (scrollableState.canScrollBackward) Color.Transparent else Color.Black
            val bottomAlpha = if (scrollableState.canScrollForward) Color.Transparent else Color.Black

            drawRect(
                brush = Brush.verticalGradient(
                    0f to topAlpha,
                    topFadeStop to Color.Black,
                    bottomFadeStop to Color.Black,
                    1f to bottomAlpha,
                ),
                blendMode = BlendMode.DstIn,
            )
        }
    }

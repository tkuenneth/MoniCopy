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

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import de.infix.testBalloon.framework.core.TestCompartment
import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val LIST = "list"
private const val MOSTLY = 0.9f

@OptIn(ExperimentalTestApi::class)
val FadingEdgeModifierTests by testSuite(compartment = { TestCompartment.RealTime }) {
    test("a list fades only at the ends that hide something") {
        val scrollState = ScrollState(0)

        runComposeUiTest {
            showRedListOnGreen(scrollState)

            edges().let { (top, bottom) ->
                assertEquals(Color.Red, top)
                assertTrue(bottom.green > MOSTLY, "The lower end does not fade: $bottom")
            }

            runOnIdle { scrollState.dispatchRawDelta(scrollState.maxValue / 2f) }
            edges().let { (top, bottom) ->
                assertTrue(top.green > MOSTLY, "The upper end does not fade: $top")
                assertTrue(bottom.green > MOSTLY, "The lower end does not fade: $bottom")
            }

            runOnIdle { scrollState.dispatchRawDelta(scrollState.maxValue.toFloat()) }
            edges().let { (top, bottom) ->
                assertTrue(top.green > MOSTLY, "The upper end does not fade: $top")
                assertEquals(Color.Red, bottom)
            }
        }
    }
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.showRedListOnGreen(scrollState: ScrollState) = setContent {
    Box(Modifier.testTag(LIST).size(100.dp).background(Color.Green)) {
        Box(Modifier.fadingEdge(scrollState).verticalScroll(scrollState)) {
            Box(Modifier.size(width = 100.dp, height = 300.dp).background(Color.Red))
        }
    }
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.edges(): Pair<Color, Color> =
    onNodeWithTag(LIST).captureToImage().toPixelMap().let { it[it.width / 2, 0] to it[it.width / 2, it.height - 1] }

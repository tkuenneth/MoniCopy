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

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import com.thomaskuenneth.monicopy.copy.CopySessionReason
import com.thomaskuenneth.monicopy.copy.CopySessionReport
import com.thomaskuenneth.monicopy.copy.CopyState
import com.thomaskuenneth.monicopy.copy.CopyUiState
import com.thomaskuenneth.monicopy.generated.resources.Res
import com.thomaskuenneth.monicopy.generated.resources.session_issues
import de.infix.testBalloon.framework.core.TestCompartment
import de.infix.testBalloon.framework.core.testSuite
import java.time.Instant
import org.jetbrains.compose.resources.getString

@OptIn(ExperimentalTestApi::class)
val InFlightPaneTests by testSuite(compartment = { TestCompartment.RealTime }) {
    test("issues of the run are listed") {
        val heading = getString(Res.string.session_issues)
        val report = CopySessionReport().with(CopySessionReason.CouldNotCopy, ISSUE, Instant.EPOCH)

        runComposeUiTest {
            setContent { InFlightPane(CopyUiState(copyState = CopyState.COPYING, sessionReport = report)) }

            onNodeWithText(heading).assertIsDisplayed()
            onNodeWithText(ISSUE, substring = true).assertIsDisplayed()
        }
    }

    val countCases = listOf(
        Triple(1L, 1L, "1 file in 1 folder"),
        Triple(1L, 2L, "1 file in 2 folders"),
        Triple(2L, 1L, "2 files in 1 folder"),
        Triple(0L, 0L, "0 files in 0 folders"),
    )
    for ((files, folders, expected) in countCases) {
        test("the counts read $expected") {
            runComposeUiTest {
                setContent {
                    InFlightPane(CopyUiState(copyState = CopyState.COPYING, fileCount = files, subfolderCount = folders))
                }

                onNodeWithText(expected).assertIsDisplayed()
            }
        }
    }

    test("without issues there is no list") {
        val heading = getString(Res.string.session_issues)

        runComposeUiTest {
            setContent { InFlightPane(CopyUiState(copyState = CopyState.COPYING)) }

            onNodeWithText(heading).assertDoesNotExist()
        }
    }
}

private const val ISSUE = "disk is full"

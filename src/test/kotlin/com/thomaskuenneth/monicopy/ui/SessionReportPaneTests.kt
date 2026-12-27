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

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.thomaskuenneth.monicopy.copy.CopySessionReason
import com.thomaskuenneth.monicopy.copy.CopySessionReport
import de.infix.testBalloon.framework.core.TestCompartment
import de.infix.testBalloon.framework.core.testSuite
import java.time.Instant

@OptIn(ExperimentalTestApi::class)
val SessionReportPaneTests by testSuite(compartment = { TestCompartment.RealTime }) {
    test("a list that shows its end follows new issues") {
        var report by mutableStateOf(CopySessionReport())
        runComposeUiTest {
            setContent { SessionReportPane(report, Modifier.size(PANE_SIZE)) }

            for (number in 1..MORE_ISSUES_THAN_FIT) {
                report = report.withIssue(number)
                waitForIdle()
            }

            onNodeWithText(issue(MORE_ISSUES_THAN_FIT)).assertIsDisplayed()
        }
    }

    test("a list that shows its end keeps showing it when an earlier group grows") {
        var report by mutableStateOf(CopySessionReport().withIssue(LAST_GROUP_ISSUE, CopySessionReason.CouldNotDelete))
        runComposeUiTest {
            setContent { SessionReportPane(report, Modifier.size(PANE_SIZE)) }

            for (number in 1..MORE_ISSUES_THAN_FIT) {
                report = report.withIssue(number)
                waitForIdle()
            }

            onNodeWithText(issue(LAST_GROUP_ISSUE)).assertIsDisplayed()
        }
    }

    test("a list that was scrolled up stays where it is") {
        var report by mutableStateOf(
            (1..MORE_ISSUES_THAN_FIT).fold(CopySessionReport()) { report, number -> report.withIssue(number) },
        )
        runComposeUiTest {
            setContent { SessionReportPane(report, Modifier.size(PANE_SIZE)) }
            onNode(hasScrollToIndexAction()).performScrollToIndex(0)

            report = report.withIssue(MORE_ISSUES_THAN_FIT + 1)
            waitForIdle()

            onNodeWithText(issue(1)).assertIsDisplayed()
        }
    }
}

private const val MORE_ISSUES_THAN_FIT = 40
private const val LAST_GROUP_ISSUE = 1_000
private val PANE_SIZE = 300.dp

private fun issue(number: Int) = "issue $number"

private fun CopySessionReport.withIssue(number: Int, reason: CopySessionReason = CopySessionReason.CouldNotCopy) =
    with(reason, issue(number), Instant.ofEpochSecond(number.toLong()))

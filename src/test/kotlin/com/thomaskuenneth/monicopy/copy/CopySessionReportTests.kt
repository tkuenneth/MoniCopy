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
package com.thomaskuenneth.monicopy.copy

import de.infix.testBalloon.framework.core.testSuite
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

val CopySessionReportTests by testSuite {
    test("a new report has no content") {
        assertFalse(CopySessionReport().hasContent)
    }

    test("messages are kept under their reason and time") {
        val report = CopySessionReport()
            .with(CopySessionReason.CouldNotCopy, "first", FIRST)
            .with(CopySessionReason.CouldNotCopy, "second", SECOND)
            .with(CopySessionReason.CouldNotDelete, "third", SECOND)

        assertTrue(report.hasContent)
        assertEquals(
            mapOf(
                CopySessionReason.CouldNotCopy to mapOf(FIRST to "first", SECOND to "second"),
                CopySessionReason.CouldNotDelete to mapOf(SECOND to "third"),
            ),
            report.entries,
        )
    }
}

private val FIRST = Instant.ofEpochSecond(1)
private val SECOND = Instant.ofEpochSecond(2)

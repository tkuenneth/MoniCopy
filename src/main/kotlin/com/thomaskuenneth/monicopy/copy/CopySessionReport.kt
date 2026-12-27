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

import java.time.Instant

enum class CopySessionReason {
    CouldNotCopy,
    CouldNotDelete,
    NotADirectory,
    Interrupted,
    CouldNotSetLastModified,
}

data class CopySessionReport(
    val entries: Map<CopySessionReason, Map<Instant, String>> = emptyMap(),
) {
    val hasContent: Boolean
        get() = entries.values.any { it.isNotEmpty() }

    fun with(reason: CopySessionReason, message: String, time: Instant): CopySessionReport =
        CopySessionReport(entries + (reason to entries[reason].orEmpty() + (time to message)))
}

object NanoInstantGenerator {
    private val baselineInstant: Instant = Instant.now()
    private val baselineNanoTime: Long = System.nanoTime()

    fun getPreciseInstant(): Instant {
        val nanosElapsed = System.nanoTime() - baselineNanoTime
        return baselineInstant.plusNanos(nanosElapsed)
    }
}

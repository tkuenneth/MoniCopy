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

import com.thomaskuenneth.monicopy.Pausable
import com.thomaskuenneth.monicopy.blockingGetString
import com.thomaskuenneth.monicopy.generated.resources.Res
import com.thomaskuenneth.monicopy.generated.resources.interruption_while_waiting_to_resume

class CopyRun(
    private val onIssue: CopyRun.(reason: CopySessionReason, message: String) -> Unit,
) : Pausable {

    private val lock = Any()

    @Volatile
    var isPaused = false
        private set

    @Volatile
    var isCancelled = false
        private set

    fun pause() {
        isPaused = true
    }

    fun resume() {
        synchronized(lock) {
            isPaused = false
            wakeUp()
        }
    }

    fun cancel() {
        synchronized(lock) {
            isCancelled = true
            wakeUp()
        }
    }

    override fun checkForPause() {
        synchronized(lock) {
            while (true) {
                if (isCancelled) throw CopyCancelledException()
                if (!isPaused) return
                try {
                    @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
                    (lock as Object).wait()
                } catch (ex: InterruptedException) {
                    report(
                        CopySessionReason.Interrupted,
                        blockingGetString(Res.string.interruption_while_waiting_to_resume),
                        ex,
                    )
                }
            }
        }
    }

    fun report(reason: CopySessionReason, message: String, thrown: Throwable? = null) {
        onIssue(reason, listOfNotNull(message, thrown?.stackTraceToString()?.trimEnd()).joinToString("\n"))
    }

    private fun wakeUp() {
        @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
        (lock as Object).notifyAll()
    }
}

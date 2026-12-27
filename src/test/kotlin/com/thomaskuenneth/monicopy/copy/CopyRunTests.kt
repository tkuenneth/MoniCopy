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

import com.thomaskuenneth.monicopy.awaitThreadState
import com.thomaskuenneth.monicopy.generated.resources.Res
import com.thomaskuenneth.monicopy.generated.resources.interruption_while_waiting_to_resume
import de.infix.testBalloon.framework.core.TestCompartment
import de.infix.testBalloon.framework.core.testSuite
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.compose.resources.getString

val CopyRunTests by testSuite(
    compartment = { TestCompartment.Sequential },
) {
    test("a cancelled run stays cancelled after Continue") {
        val run = CopyRun { _, _ -> }
        run.pause()
        run.cancel()
        run.resume()

        assertFailsWith<CopyCancelledException> { run.checkForPause() }
    }

    test("a paused run reports an interruption and keeps waiting until Continue") {
        val issues = LinkedBlockingQueue<Pair<CopySessionReason, String>>()
        val run = CopyRun { reason, message -> issues += reason to message }
        run.pause()
        val done = CountDownLatch(1)
        val worker = thread(name = "pause-interrupt-test", isDaemon = true) {
            run.checkForPause()
            done.countDown()
        }

        try {
            assertTrue(awaitThreadState(worker, Thread.State.WAITING))
            worker.interrupt()
            val (reason, message) = assertNotNull(issues.poll(TIMEOUT_SECONDS, TimeUnit.SECONDS))
            assertEquals(CopySessionReason.Interrupted, reason)
            assertTrue(message.startsWith(getString(Res.string.interruption_while_waiting_to_resume) + "\n"))
            assertTrue(message.contains("InterruptedException"))
            assertTrue(awaitThreadState(worker, Thread.State.WAITING))
        } finally {
            run.resume()
        }
        assertTrue(done.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
    }
}

private const val TIMEOUT_SECONDS = 30L

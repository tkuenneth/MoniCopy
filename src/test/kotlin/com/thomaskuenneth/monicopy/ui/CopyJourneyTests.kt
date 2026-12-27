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

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import com.thomaskuenneth.monicopy.InMemoryPreferences
import com.thomaskuenneth.monicopy.NavigationState
import com.thomaskuenneth.monicopy.copy.ControllableCopyEngine
import com.thomaskuenneth.monicopy.copy.CopyEngine
import com.thomaskuenneth.monicopy.copy.CopyRun
import com.thomaskuenneth.monicopy.copy.CopyViewModel
import com.thomaskuenneth.monicopy.copy.DefaultCopyEngine
import com.thomaskuenneth.monicopy.copy.DefaultCopyRepository
import com.thomaskuenneth.monicopy.copy.ScriptedDirectoryChooser
import com.thomaskuenneth.monicopy.createSubdirectory
import com.thomaskuenneth.monicopy.generated.resources.Res
import com.thomaskuenneth.monicopy.generated.resources.action_continue
import com.thomaskuenneth.monicopy.generated.resources.cancel
import com.thomaskuenneth.monicopy.generated.resources.copying_complete
import com.thomaskuenneth.monicopy.generated.resources.delete_orphaned_files
import com.thomaskuenneth.monicopy.generated.resources.deleting_complete
import com.thomaskuenneth.monicopy.generated.resources.destination_folder
import com.thomaskuenneth.monicopy.generated.resources.finish
import com.thomaskuenneth.monicopy.generated.resources.pause
import com.thomaskuenneth.monicopy.generated.resources.session_issues
import com.thomaskuenneth.monicopy.generated.resources.source_folder
import com.thomaskuenneth.monicopy.generated.resources.start
import com.thomaskuenneth.monicopy.temporaryDirectoryFixture
import de.infix.testBalloon.framework.core.TestCompartment
import de.infix.testBalloon.framework.core.testSuite
import java.io.File
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import org.jetbrains.compose.resources.getString

val CopyJourneyTests by testSuite(compartment = { TestCompartment.RealTime }) {
    temporaryDirectoryFixture().asParameterForEach {
        test("choosing two folders and pressing Start copies the files and deletes the orphans") { directory ->
            copyJourneyTest(directory) {
                button(labels.start).assertIsNotEnabled()
                chooseFolders()
                onNodeWithText(labels.deleteOrphans).performClick()

                button(labels.start).performClick()

                onNodeWithText(labels.copied).assertIsDisplayed()
                onNodeWithText(labels.orphansDeleted).assertIsDisplayed()
                assertEquals(source.list()?.sorted(), destination.list()?.sorted())
                button(labels.finish).performClick()
                button(labels.start).assertIsDisplayed()
            }
        }

        test("a file that cannot be copied is listed under the issues") { directory ->
            copyJourneyTest(directory) {
                assertTrue(destination.resolve(FILE).mkdir())
                chooseFolders()

                button(labels.start).performClick()

                onNodeWithText(labels.issues).assertIsDisplayed()
                onNodeWithText(source.resolve(FILE).path, substring = true).assertIsDisplayed()
            }
        }

        test("Continue finishes a paused run") { directory ->
            val engine = ControllableCopyEngine()
            copyJourneyTest(directory, engine) {
                startAndPause(engine)

                button(labels.continueLabel).performClick()

                button(labels.finish).assertIsDisplayed()
            }
        }

        test("Cancel ends a paused run") { directory ->
            val engine = ControllableCopyEngine()
            copyJourneyTest(directory, engine) {
                startAndPause(engine)

                button(labels.cancel).performClick()

                button(labels.start).assertIsDisplayed()
                assertTrue(engine.runs.single().isCancelled)
            }
        }

        test("Pause stops a real copy halfway and Continue completes it") { directory ->
            val engine = WaitingCopyEngine()
            copyJourneyTest(directory, engine, Dispatchers.Default) {
                startLongCopy(engine)

                button(labels.pause).performClick()
                engine.startSignal.countDown()

                waitUntil(timeoutMillis = TIMEOUT_MILLIS) { copiedFiles() == 1 }
                assertNothingMoreIsCopied()
                button(labels.continueLabel).performClick()
                waitUntilAtLeastOneExists(hasText(labels.finish), TIMEOUT_MILLIS)
                assertEquals(source.list()?.sorted(), destination.list()?.sorted())
            }
        }

        test("Cancel stops a real copy halfway and deletes nothing") { directory ->
            val engine = WaitingCopyEngine()
            copyJourneyTest(directory, engine, Dispatchers.Default) {
                startLongCopy(engine)

                button(labels.cancel).performClick()
                engine.startSignal.countDown()

                waitUntil(timeoutMillis = TIMEOUT_MILLIS) { copiedFiles() == 1 }
                assertNothingMoreIsCopied()
                button(labels.start).assertIsDisplayed()
                assertTrue(orphan.exists())
            }
        }
    }
}

private const val FILE = "file.txt"
private const val ORPHAN = "orphan.txt"
private const val MORE_FILES = 3
private const val TIMEOUT_MILLIS = 30_000L
private const val NO_PROGRESS_MILLIS = 1_000L

private class WaitingCopyEngine(
    private val engine: CopyEngine = DefaultCopyEngine(),
) : CopyEngine by engine {
    val startSignal = CountDownLatch(1)

    @Volatile
    var isWaiting = false
        private set

    override fun copy(
        fromPath: String,
        toPath: String,
        ignores: List<String>,
        run: CopyRun,
        onProgress: (Int) -> Unit,
        onCounts: (fileCount: Long, subfolderCount: Long) -> Unit,
        onCopyDecision: (copied: Boolean) -> Unit,
        preserveSymbolicLinks: Boolean,
    ) = engine.copy(
        fromPath,
        toPath,
        ignores,
        run,
        onProgress,
        onCounts,
        onCopyDecision = { copied ->
            isWaiting = true
            startSignal.await()
            onCopyDecision(copied)
        },
        preserveSymbolicLinks,
    )
}

private class CopyJourneyLabels(
    val start: String,
    val pause: String,
    val continueLabel: String,
    val cancel: String,
    val finish: String,
    val sourceFolder: String,
    val destinationFolder: String,
    val deleteOrphans: String,
    val copied: String,
    val orphansDeleted: String,
    val issues: String,
)

private class CopyJourneyScope(
    composeUiTest: ComposeUiTest,
    val labels: CopyJourneyLabels,
    val source: File,
    val destination: File,
    private val viewModel: CopyViewModel,
) : ComposeUiTest by composeUiTest {
    val orphan = destination.resolve(ORPHAN)

    fun button(label: String) = onNodeWithText(label)

    fun chooseFolders() {
        onNodeWithContentDescription(labels.sourceFolder).performClick()
        onNodeWithContentDescription(labels.destinationFolder).performClick()
    }

    fun startLongCopy(engine: WaitingCopyEngine) {
        repeat(MORE_FILES) { source.resolve("$it.txt").writeText("content") }
        chooseFolders()
        onNodeWithText(labels.deleteOrphans).performClick()
        button(labels.start).performClick()
        waitUntil(timeoutMillis = TIMEOUT_MILLIS) { engine.isWaiting }
    }

    fun copiedFiles(): Int = (destination.list().orEmpty().toSet() - ORPHAN).size

    fun assertNothingMoreIsCopied() {
        assertFailsWith<ComposeTimeoutException> {
            waitUntil(timeoutMillis = NO_PROGRESS_MILLIS) { copiedFiles() > 1 }
        }
    }

    fun startAndPause(engine: ControllableCopyEngine) {
        engine.duringFirstCopy = viewModel::onActionButtonClick
        chooseFolders()
        button(labels.start).performClick()
    }
}

@OptIn(ExperimentalTestApi::class)
private suspend fun copyJourneyTest(
    directory: Path,
    engine: CopyEngine = DefaultCopyEngine(),
    dispatcher: CoroutineDispatcher? = null,
    block: CopyJourneyScope.() -> Unit,
) {
    val labels = CopyJourneyLabels(
        start = getString(Res.string.start),
        pause = getString(Res.string.pause),
        continueLabel = getString(Res.string.action_continue),
        cancel = getString(Res.string.cancel),
        finish = getString(Res.string.finish),
        sourceFolder = getString(Res.string.source_folder),
        destinationFolder = getString(Res.string.destination_folder),
        deleteOrphans = getString(Res.string.delete_orphaned_files),
        copied = getString(Res.string.copying_complete, 1, 0),
        orphansDeleted = getString(Res.string.deleting_complete),
        issues = getString(Res.string.session_issues),
    )
    val source = File(directory.createSubdirectory("source")).apply { resolve(FILE).writeText("content") }
    val destination = File(directory.createSubdirectory("dest")).apply { resolve(ORPHAN).writeText("old") }
    runComposeUiTest {
        val copyDispatcher = dispatcher ?: StandardTestDispatcher(mainClock.scheduler)
        val viewModel = CopyViewModel(
            engine = engine,
            repository = DefaultCopyRepository(InMemoryPreferences()),
            directoryChooser = ScriptedDirectoryChooser().apply { enqueue(source.path, destination.path) },
            defaultDispatcher = copyDispatcher,
            ioDispatcher = copyDispatcher,
        )
        setContent {
            val uiState by viewModel.uiState.collectAsState()
            MoniCopyScreen(
                uiState = uiState,
                viewModel = viewModel,
                navigationState = NavigationState(),
                modifier = Modifier.fillMaxSize(),
            )
        }
        CopyJourneyScope(this, labels, source, destination, viewModel).block()
    }
}

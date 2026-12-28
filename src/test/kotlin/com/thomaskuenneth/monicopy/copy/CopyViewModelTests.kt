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

import androidx.lifecycle.ViewModelStore
import com.thomaskuenneth.monicopy.DirectoryValidationIssue
import com.thomaskuenneth.monicopy.createSubdirectory
import com.thomaskuenneth.monicopy.temporaryDirectoryBasedFixture
import de.infix.testBalloon.framework.core.TestCompartment
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.TestFixture
import de.infix.testBalloon.framework.core.TestSuiteScope
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import java.io.File
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.withTimeout

val CopyViewModelTests by testSuite(
    compartment = {
        TestCompartment.MainDispatcher(
            mainDispatcher = StandardTestDispatcher(),
            testConfig = TestConfig.testScope(isEnabled = false),
        )
    },
) {
    copyViewModelHarnessFixture().asParameterForEach {
        test("copy then delete orphans reaches FINISHED") { harness ->
            harness.viewModel.onActionButtonClick()

            val finished = harness.runUntilFinished()

            assertEquals(listOf("copy", "deleteOrphans"), harness.engine.calls)
            assertTrue(finished.copyPhaseComplete)
            assertTrue(finished.orphanPhaseComplete)
        }

        test("copy without delete orphans reaches FINISHED") { harness ->
            harness.viewModel.onDeleteOrphansChanged(false)
            assertEquals(listOf(false), harness.repository.savedDeleteOrphans)

            harness.viewModel.onActionButtonClick()

            val finished = harness.runUntilFinished()

            assertEquals(listOf("copy"), harness.engine.calls)
            assertTrue(finished.copyPhaseComplete)
            assertFalse(finished.orphanPhaseComplete)
        }

        test("copy phase completes when copy returns, before orphan delete finishes") { harness ->
            var duringDelete: CopyUiState? = null
            harness.engine.duringDelete = { duringDelete = harness.viewModel.uiState.value }
            harness.viewModel.onActionButtonClick()

            val finished = harness.runUntilFinished()

            val state = assertNotNull(duringDelete)
            assertEquals(CopyState.DELETING, state.copyState)
            assertTrue(state.copyPhaseComplete)
            assertFalse(state.orphanPhaseComplete)
            assertTrue(finished.orphanPhaseComplete)
        }

        test("cancel during copy returns to IDLE") { harness ->
            var beforeCancel: CopyState? = null
            harness.engine.duringFirstCopy = {
                beforeCancel = harness.viewModel.uiState.value.copyState
                harness.viewModel.cancelOperation()
            }
            harness.viewModel.onActionButtonClick()

            harness.runUntilIdle()

            assertEquals(CopyState.COPYING, beforeCancel)
            val idle = harness.viewModel.uiState.value
            assertEquals(CopyState.IDLE, idle.copyState)
            assertFalse(idle.copyPhaseComplete)
            assertFalse(idle.orphanPhaseComplete)
            assertTrue(harness.engine.runs.single().isCancelled)
            assertEquals(listOf("copy"), harness.engine.calls)
        }

        test("progress and the numbers of copied and skipped files reach the state") { harness ->
            harness.engine.copyDecisions = listOf(true, false, true)

            harness.viewModel.onActionButtonClick()

            val finished = harness.runUntilFinished()
            assertEquals(2, finished.filesCopied)
            assertEquals(1, finished.filesSkipped)
            assertEquals(100, finished.copyProgressPercent)
            assertEquals(100, finished.orphanProgressPercent)
        }

        test("a run starts with an empty list of issues") { harness ->
            harness.engine.issues = listOf(CopySessionReason.CouldNotCopy to "earlier run")
            harness.viewModel.onActionButtonClick()
            harness.runUntilFinished()
            harness.viewModel.onActionButtonClick()
            harness.engine.issues = emptyList()

            harness.viewModel.onActionButtonClick()

            assertFalse(harness.runUntilFinished().sessionReport.hasContent)
        }

        test("issues of a run reach the state in the order they were reported") { harness ->
            harness.engine.issues = listOf(
                CopySessionReason.CouldNotCopy to "first",
                CopySessionReason.CouldNotCopy to "second",
                CopySessionReason.NotADirectory to "third",
            )

            harness.viewModel.onActionButtonClick()

            val entries = harness.runUntilFinished().sessionReport.entries
            assertEquals(listOf("first", "second"), entries[CopySessionReason.CouldNotCopy]?.toSortedMap()?.values?.toList())
            assertEquals(listOf("third"), entries[CopySessionReason.NotADirectory]?.values?.toList())
        }

        test("closing the view model stops the run") { harness ->
            val store = ViewModelStore().apply { put("copy", harness.viewModel) }
            harness.engine.duringFirstCopy = store::clear
            harness.viewModel.onActionButtonClick()

            harness.runUntilIdle()

            assertTrue(harness.engine.runs.single().isCancelled)
            assertEquals(listOf("copy"), harness.engine.calls)
        }

        test("a pause that comes after a change of phase does not stop the run") { harness ->
            harness.engine.duringDelete = {
                harness.viewModel.pause(CopyState.COPYING, CopyState.COPY_PAUSED)
            }
            harness.viewModel.onActionButtonClick()

            harness.runUntilFinished()

            assertFalse(harness.engine.runs.last().isPaused)
        }

        test("a new run starts only after the cancelled one has ended") { defaultHarness ->
            val harness = defaultHarness.onRealThreads()
            val firstMayEnd = CountDownLatch(1)
            harness.engine.duringFirstCopy = firstMayEnd::await
            harness.viewModel.onActionButtonClick()
            assertTrue(harness.engine.copyStarts.tryAcquire(TIMEOUT_SECONDS, TimeUnit.SECONDS))

            harness.viewModel.cancelOperation()
            harness.viewModel.onActionButtonClick()

            assertFalse(harness.engine.copyStarts.tryAcquire(NO_START_MILLIS, TimeUnit.MILLISECONDS))
            firstMayEnd.countDown()
            harness.awaitFinished()
            assertEquals(listOf("copy", "copy", "deleteOrphans"), harness.engine.calls)
        }

        test("a third run also waits for the first one when the second was cancelled early") { defaultHarness ->
            val harness = defaultHarness.onRealThreads()
            val firstMayEnd = CountDownLatch(1)
            harness.engine.duringFirstCopy = firstMayEnd::await
            harness.viewModel.onActionButtonClick()
            assertTrue(harness.engine.copyStarts.tryAcquire(TIMEOUT_SECONDS, TimeUnit.SECONDS))

            repeat(2) {
                harness.viewModel.cancelOperation()
                harness.viewModel.onActionButtonClick()
            }

            assertFalse(harness.engine.copyStarts.tryAcquire(NO_START_MILLIS, TimeUnit.MILLISECONDS))
            firstMayEnd.countDown()
            harness.awaitFinished()
            assertEquals(listOf("copy", "copy", "deleteOrphans"), harness.engine.calls)
        }

        test("a cancelled run stays cancelled when a new one is started") { harness ->
            var afterRestart: CopyUiState? = null
            harness.engine.duringFirstCopy = {
                harness.viewModel.cancelOperation()
                harness.viewModel.onActionButtonClick()
                harness.engine.runs.single().report(CopySessionReason.CouldNotCopy, "too late")
                harness.engine.firstOnCounts?.invoke(7, 3)
                afterRestart = harness.viewModel.uiState.value
            }
            harness.viewModel.onActionButtonClick()

            harness.runUntilFinished()

            val state = assertNotNull(afterRestart)
            assertEquals(CopyState.COPYING, state.copyState)
            assertFalse(state.sessionReport.hasContent)
            assertNull(state.fileCount)
            assertTrue(harness.engine.runs.first().isCancelled)
            assertFalse(harness.engine.runs.last().isCancelled)
        }

        test("a copy that ends while paused goes on after Continue") { harness ->
            harness.engine.duringFirstCopy = harness.viewModel::onActionButtonClick
            harness.viewModel.onActionButtonClick()
            harness.runUntilIdle()
            assertEquals(CopyState.COPY_PAUSED, harness.viewModel.uiState.value.copyState)
            assertTrue(harness.viewModel.uiState.value.copyPhaseComplete)
            assertEquals(listOf("copy"), harness.engine.calls)

            harness.viewModel.onActionButtonClick()

            harness.runUntilFinished()
            assertEquals(listOf("copy", "deleteOrphans"), harness.engine.calls)
        }

        test("Start copies nothing and reports it when the source has disappeared") { harness ->
            assertTrue(harness.directory.resolve("source").toFile().delete())

            harness.viewModel.onActionButtonClick()

            harness.runUntilIdle()
            assertEquals(DirectoryValidationIssue.CannotRead, harness.viewModel.uiState.value.directoryValidation.issue)
            assertEquals(CopyState.IDLE, harness.viewModel.uiState.value.copyState)
            assertTrue(harness.engine.calls.isEmpty())
        }

        test("a source that is back can be used after the next check") { harness ->
            val source = harness.directory.resolve("source").toFile()
            assertTrue(source.delete())
            harness.viewModel.recheckDirectories()
            harness.runUntilIdle()
            assertEquals(DirectoryValidationIssue.CannotRead, harness.viewModel.uiState.value.directoryValidation.issue)

            assertTrue(source.mkdir())
            harness.viewModel.recheckDirectories()

            harness.runUntilIdle()
            assertNull(harness.viewModel.uiState.value.directoryValidation.issue)
        }

        test("a missing source is not created again") { defaultHarness ->
            val missing = defaultHarness.directory.resolve("renamed-away").toFile()

            val harness = CopyViewModelHarness(
                directory = defaultHarness.directory,
                preferences = defaultHarness.preferences.copy(sourceDir = missing.absolutePath),
                dispatcher = defaultHarness.dispatcher,
            )

            assertFalse(missing.exists())
            assertEquals(
                DirectoryValidationIssue.CannotRead,
                harness.viewModel.uiState.value.directoryValidation.issue,
            )
        }

        test("pause and continue during copy") { harness ->
            val observed = mutableListOf<Pair<CopyState, Boolean>>()
            harness.engine.duringFirstCopy = {
                repeat(2) {
                    harness.viewModel.onActionButtonClick()
                    observed += harness.viewModel.uiState.value.copyState to harness.engine.runs.last().isPaused
                }
            }
            harness.viewModel.onActionButtonClick()

            harness.runUntilFinished()

            assertEquals(listOf(CopyState.COPY_PAUSED to true, CopyState.COPYING to false), observed)
        }

        test("pause and continue during delete orphans") { harness ->
            val observed = mutableListOf<Pair<CopyState, Boolean>>()
            harness.engine.duringDelete = {
                repeat(2) {
                    harness.viewModel.onActionButtonClick()
                    observed += harness.viewModel.uiState.value.copyState to harness.engine.runs.last().isPaused
                }
            }
            harness.viewModel.onActionButtonClick()

            val finished = harness.runUntilFinished()

            assertEquals(listOf(CopyState.DELETE_PAUSED to true, CopyState.DELETING to false), observed)
            assertEquals(listOf("copy", "deleteOrphans"), harness.engine.calls)
            assertTrue(finished.copyPhaseComplete)
            assertTrue(finished.orphanPhaseComplete)
        }

        test("add and remove ignored directories persist through the repository") { harness ->
            val ignorePath = harness.directory.createSubdirectory("ignored")
            harness.directoryChooser.enqueue(ignorePath)

            harness.viewModel.addIgnore()
            harness.runUntilIdle()

            assertEquals(1, harness.viewModel.uiState.value.ignores.size)
            assertEquals(ignorePath, harness.viewModel.uiState.value.ignores.single().absolutePath)
            assertEquals(listOf(listOf(ignorePath)), harness.repository.savedIgnores)

            val ignored = harness.viewModel.uiState.value.ignores.single()
            harness.viewModel.toggleIgnoreSelection(ignored)
            harness.viewModel.removeSelectedIgnores()

            assertTrue(harness.viewModel.uiState.value.ignores.isEmpty())
            assertEquals(listOf(listOf(ignorePath), emptyList()), harness.repository.savedIgnores)
        }

        test("a second click does not open a second folder dialog") { harness ->
            harness.directoryChooser.whileOpen = { awaitCancellation() }

            harness.viewModel.selectDirectory(DirectoryRole.Source)
            harness.viewModel.addIgnore()
            harness.runUntilIdle()

            assertEquals(1, harness.directoryChooser.requestCount)
        }

        test("FINISHED action returns to IDLE") { harness ->
            harness.viewModel.onDeleteOrphansChanged(false)
            harness.viewModel.onActionButtonClick()
            harness.runUntilFinished()

            harness.viewModel.onActionButtonClick()

            assertEquals(CopyState.IDLE, harness.viewModel.uiState.value.copyState)
        }

        test("ignored directories are passed to the copy and to the deletion of orphans") { harness ->
            val ignored = harness.directory.createSubdirectory("ignored")
            harness.directoryChooser.enqueue(ignored)
            harness.viewModel.addIgnore()
            harness.runUntilIdle()

            harness.viewModel.onActionButtonClick()

            harness.runUntilFinished()
            assertEquals(List(2) { listOf(ignored) }, harness.engine.passedIgnores)
        }

        test("preserve symbolic links preference loads, saves, and is passed to the engine") { defaultHarness ->
            val harness = CopyViewModelHarness(
                directory = defaultHarness.directory,
                preferences = CopyPreferences(
                    sourceDir = defaultHarness.directory.createSubdirectory("source"),
                    destDir = defaultHarness.directory.createSubdirectory("dest"),
                    deleteOrphans = false,
                    preserveSymbolicLinks = false,
                ),
                dispatcher = defaultHarness.dispatcher,
            )
            assertFalse(harness.viewModel.uiState.value.preserveSymbolicLinks)

            harness.viewModel.onPreserveSymbolicLinksChanged(true)
            assertTrue(harness.viewModel.uiState.value.preserveSymbolicLinks)
            assertEquals(listOf(true), harness.repository.savedPreserveSymbolicLinks)

            harness.viewModel.onActionButtonClick()
            harness.runUntilFinished()

            assertEquals(true, harness.engine.lastPreserveSymbolicLinks)
        }
    }

    for (role in DirectoryRole.entries) {
        testSuite("$role directory") {
            copyViewModelHarnessFixture().asParameterForEach {
                test("selecting a directory updates state and repository") { harness ->
                    val other = harness.viewModel.uiState.value.directory(role.other)
                    val picked = harness.directory.createSubdirectory("picked-$role")
                    harness.directoryChooser.enqueue(picked)

                    harness.viewModel.selectDirectory(role)
                    harness.runUntilIdle()

                    assertEquals(picked, harness.viewModel.uiState.value.directory(role))
                    assertEquals(other, harness.viewModel.uiState.value.directory(role.other))
                    assertEquals(listOf(picked), harness.repository.savedDirectories(role))
                    assertTrue(harness.repository.savedDirectories(role.other).isEmpty())
                }

                test("cancelling the chooser keeps the directory and saves nothing") { harness ->
                    val before = harness.viewModel.uiState.value.directory(role)
                    harness.directoryChooser.enqueue(null)

                    harness.viewModel.selectDirectory(role)
                    harness.runUntilIdle()

                    assertEquals(1, harness.directoryChooser.requestCount)
                    assertEquals(before, harness.viewModel.uiState.value.directory(role))
                    assertTrue(harness.repository.savedDirectories(role).isEmpty())
                    assertTrue(harness.repository.savedHistories.getValue(role).isEmpty())
                }

                test("clearing resets only this directory and persists the cleared value") { harness ->
                    val other = harness.viewModel.uiState.value.directory(role.other)
                    assertNotNull(harness.viewModel.uiState.value.directory(role))

                    harness.viewModel.clearDirectory(role)

                    assertNull(harness.viewModel.uiState.value.directory(role))
                    assertEquals(other, harness.viewModel.uiState.value.directory(role.other))
                    assertEquals(listOf(null), harness.repository.savedDirectories(role))
                    assertTrue(harness.repository.savedDirectories(role.other).isEmpty())
                    assertEquals(0, harness.directoryChooser.requestCount)
                }

                test("Start does nothing after clearing") { harness ->
                    harness.viewModel.clearDirectory(role)

                    harness.viewModel.onActionButtonClick()

                    assertEquals(CopyState.IDLE, harness.viewModel.uiState.value.copyState)
                    assertTrue(harness.engine.calls.isEmpty())
                }

                test("a cleared directory can be selected again and only a missing destination is created") { harness ->
                    harness.viewModel.clearDirectory(role)
                    val picked = harness.directory.resolve("reselected-$role").toFile().absolutePath
                    harness.directoryChooser.enqueue(picked)

                    harness.viewModel.selectDirectory(role)
                    harness.runUntilIdle()

                    assertEquals(picked, harness.viewModel.uiState.value.directory(role))
                    assertEquals(listOf(null, picked), harness.repository.savedDirectories(role))
                    assertEquals(role == DirectoryRole.Destination, File(picked).isDirectory)
                    assertEquals(
                        DirectoryValidationIssue.CannotRead.takeIf { role == DirectoryRole.Source },
                        harness.viewModel.uiState.value.directoryValidation.issue,
                    )
                }

                test("the history starts with the saved directory") { harness ->
                    val saved = harness.viewModel.uiState.value.directory(role)

                    assertEquals(listOf(saved), harness.viewModel.uiState.value.history(role))
                }

                test("the saved directory moves to the front of a persisted history that contains it") { defaultHarness ->
                    val saved = assertNotNull(defaultHarness.viewModel.uiState.value.directory(role))
                    val harness = defaultHarness.withHistory(role, listOf("/older", saved))

                    assertEquals(listOf(saved, "/older"), harness.viewModel.uiState.value.history(role))
                }

                test("the saved directory is added to the front of a persisted history that lacks it") { defaultHarness ->
                    val saved = assertNotNull(defaultHarness.viewModel.uiState.value.directory(role))
                    val harness = defaultHarness.withHistory(role, listOf("/older"))

                    assertEquals(listOf(saved, "/older"), harness.viewModel.uiState.value.history(role))
                }

                test("choosing a directory adds it to the front of this history only and persists it") { harness ->
                    val initial = harness.viewModel.uiState.value.history(role)
                    val otherHistory = harness.viewModel.uiState.value.history(role.other)
                    val picked = harness.directory.createSubdirectory("picked-$role")
                    harness.directoryChooser.enqueue(picked)

                    harness.viewModel.selectDirectory(role)
                    harness.runUntilIdle()

                    val expected = listOf(picked) + initial
                    assertEquals(expected, harness.viewModel.uiState.value.history(role))
                    assertEquals(listOf(expected), harness.repository.savedHistories.getValue(role))
                    assertEquals(otherHistory, harness.viewModel.uiState.value.history(role.other))
                    assertTrue(harness.repository.savedHistories.getValue(role.other).isEmpty())
                }

                test("selecting a recent directory fills the field and moves it to the front") { defaultHarness ->
                    val saved = assertNotNull(defaultHarness.viewModel.uiState.value.directory(role))
                    val harness = defaultHarness.withHistory(role, listOf(saved, "/older"))

                    harness.viewModel.selectRecentDirectory(role, "/older")

                    assertEquals("/older", harness.viewModel.uiState.value.directory(role))
                    assertEquals(listOf("/older"), harness.repository.savedDirectories(role))
                    assertEquals(listOf("/older", saved), harness.viewModel.uiState.value.history(role))
                    assertEquals(listOf(listOf("/older", saved)), harness.repository.savedHistories.getValue(role))
                    assertEquals(0, harness.directoryChooser.requestCount)
                }

                test("the current directory is not among the recent directories") { defaultHarness ->
                    val saved = assertNotNull(defaultHarness.viewModel.uiState.value.directory(role))
                    val harness = defaultHarness.withHistory(role, listOf(saved, "/older"))

                    assertEquals(listOf("/older"), harness.viewModel.uiState.value.recentDirectories(role))
                }

                test("choosing another directory makes the previous one recent") { harness ->
                    val previous = assertNotNull(harness.viewModel.uiState.value.directory(role))
                    assertTrue(harness.viewModel.uiState.value.recentDirectories(role).isEmpty())
                    harness.directoryChooser.enqueue(harness.directory.createSubdirectory("picked-$role"))

                    harness.viewModel.selectDirectory(role)
                    harness.runUntilIdle()

                    assertEquals(listOf(previous), harness.viewModel.uiState.value.recentDirectories(role))
                }

                test("clearing makes the cleared directory recent") { harness ->
                    val cleared = assertNotNull(harness.viewModel.uiState.value.directory(role))

                    harness.viewModel.clearDirectory(role)

                    assertEquals(listOf(cleared), harness.viewModel.uiState.value.recentDirectories(role))
                }

                test("clearing keeps the history") { harness ->
                    val history = harness.viewModel.uiState.value.history(role)

                    harness.viewModel.clearDirectory(role)

                    assertEquals(history, harness.viewModel.uiState.value.history(role))
                    assertTrue(harness.repository.savedHistories.getValue(role).isEmpty())
                }
            }
        }
    }
}

private const val TIMEOUT_SECONDS = 5L
private const val NO_START_MILLIS = 500L

private val DirectoryRole.other: DirectoryRole
    get() = when (this) {
        DirectoryRole.Source -> DirectoryRole.Destination
        DirectoryRole.Destination -> DirectoryRole.Source
    }

private fun CopyViewModelHarness.withHistory(role: DirectoryRole, history: List<String>) =
    CopyViewModelHarness(
        directory = directory,
        preferences = preferences.copy(histories = mapOf(role to history)),
        dispatcher = dispatcher,
    )

@OptIn(ExperimentalCoroutinesApi::class)
private fun CopyViewModelHarness.runUntilIdle() = dispatcher.scheduler.advanceUntilIdle()

private fun CopyViewModelHarness.runUntilFinished(): CopyUiState {
    runUntilIdle()
    return viewModel.uiState.value.also { assertEquals(CopyState.FINISHED, it.copyState) }
}

private fun CopyViewModelHarness.onRealThreads() =
    CopyViewModelHarness(directory = directory, preferences = preferences, copyDispatcher = Dispatchers.Default)

private suspend fun CopyViewModelHarness.awaitFinished() = withTimeout(TIMEOUT_SECONDS.seconds) {
    viewModel.uiState.first { it.copyState == CopyState.FINISHED }
}

private fun TestSuiteScope.copyViewModelHarnessFixture(): TestFixture<CopyViewModelHarness> =
    temporaryDirectoryBasedFixture(
        create = ::CopyViewModelHarness,
        directoryOf = { it.directory },
    )

private class CopyViewModelHarness(
    val directory: Path,
    val preferences: CopyPreferences = CopyPreferences(
        sourceDir = directory.createSubdirectory("source"),
        destDir = directory.createSubdirectory("dest"),
        deleteOrphans = true,
    ),
    val dispatcher: TestDispatcher = StandardTestDispatcher(),
    copyDispatcher: CoroutineDispatcher = dispatcher,
) {
    val engine = ControllableCopyEngine()
    val repository = RecordingCopyRepository(preferences)
    val directoryChooser = ScriptedDirectoryChooser()
    val viewModel = CopyViewModel(
        engine = engine,
        repository = repository,
        directoryChooser = directoryChooser,
        defaultDispatcher = copyDispatcher,
        ioDispatcher = dispatcher,
    )
}

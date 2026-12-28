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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thomaskuenneth.monicopy.DirectoryValidationResult
import com.thomaskuenneth.monicopy.generated.resources.Res
import com.thomaskuenneth.monicopy.generated.resources.add_ignored_directory
import com.thomaskuenneth.monicopy.platform.DirectoryChooser
import com.thomaskuenneth.monicopy.prepareDestination
import com.thomaskuenneth.monicopy.validateDirectories
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.StringResource
import org.koin.core.annotation.KoinViewModel

enum class CopyState {
    IDLE, COPYING, COPY_PAUSED, DELETING, DELETE_PAUSED, FINISHED
}

data class CopyUiState(
    val copyState: CopyState = CopyState.IDLE,
    val sourceDir: String? = null,
    val destDir: String? = null,
    val directoryValidation: DirectoryValidationResult = DirectoryValidationResult(canProceed = false),
    val ignores: List<File> = emptyList(),
    val histories: Map<DirectoryRole, List<String>> = emptyMap(),
    val selectedIgnores: Set<File> = emptySet(),
    val deleteOrphans: Boolean = false,
    val preserveSymbolicLinks: Boolean = true,
    val copyProgressPercent: Int? = null,
    val orphanProgressPercent: Int? = null,
    val fileCount: Long? = null,
    val subfolderCount: Long? = null,
    val copyPhaseComplete: Boolean = false,
    val orphanPhaseComplete: Boolean = false,
    val filesCopied: Long = 0,
    val filesSkipped: Long = 0,
    val sessionReport: CopySessionReport = CopySessionReport(),
) {
    val isOperationMode: Boolean
        get() = copyState != CopyState.IDLE

    val isFindingFiles: Boolean
        get() = fileCount == null &&
            (copyState == CopyState.COPYING || copyState == CopyState.COPY_PAUSED)

    val isFindingOrphans: Boolean
        get() = orphanProgressPercent == null &&
            (copyState == CopyState.DELETING || copyState == CopyState.DELETE_PAUSED)

    val isPaused: Boolean
        get() = copyState == CopyState.COPY_PAUSED || copyState == CopyState.DELETE_PAUSED

    fun directory(role: DirectoryRole): String? = when (role) {
        DirectoryRole.Source -> sourceDir
        DirectoryRole.Destination -> destDir
    }

    fun withDirectory(role: DirectoryRole, path: String?): CopyUiState = when (role) {
        DirectoryRole.Source -> copy(sourceDir = path)
        DirectoryRole.Destination -> copy(destDir = path)
    }

    fun history(role: DirectoryRole): List<String> = histories[role].orEmpty()

    fun recentDirectories(role: DirectoryRole): List<String> = history(role).filterNot { it == directory(role) }

    fun withHistory(role: DirectoryRole, paths: List<String>): CopyUiState =
        copy(histories = histories + (role to paths))

    fun withCopyDecision(copied: Boolean): CopyUiState =
        if (copied) copy(filesCopied = filesCopied + 1) else copy(filesSkipped = filesSkipped + 1)

    fun withCopyState(from: CopyState, to: CopyState): CopyUiState =
        if (copyState == from) copy(copyState = to) else this

    fun withClearedOperationUi(copyState: CopyState): CopyUiState = copy(
        copyState = copyState,
        copyProgressPercent = null,
        orphanProgressPercent = null,
        fileCount = null,
        subfolderCount = null,
        copyPhaseComplete = false,
        orphanPhaseComplete = false,
        filesCopied = 0,
        filesSkipped = 0,
    )
}

@KoinViewModel
class CopyViewModel(
    private val engine: CopyEngine,
    private val repository: CopyRepository,
    private val directoryChooser: DirectoryChooser,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val oneRunAtATime = Mutex()
    private var job: Job? = null
    private var choosing: Job? = null
    private var run: CopyRun? = null
    private val _uiState = MutableStateFlow(CopyUiState())
    val uiState: StateFlow<CopyUiState> = _uiState.asStateFlow()

    init {
        loadPreferences()
        maybePrepareDestination()
        checkDirectories()
    }

    override fun onCleared() {
        run?.cancel()
        repository.saveIgnores(_uiState.value.ignores.map { it.absolutePath })
        super.onCleared()
    }

    fun addIgnore() {
        chooseDirectory(Res.string.add_ignored_directory, _uiState.value.sourceDir) { path ->
            val directory = File(path)
            mutate { state ->
                if (directory in state.ignores) state else state.copy(ignores = state.ignores + directory)
            }
            repository.saveIgnores(_uiState.value.ignores.map { it.absolutePath })
        }
    }

    fun removeSelectedIgnores() {
        mutate { state ->
            state.copy(
                ignores = state.ignores.filterNot { it in state.selectedIgnores },
                selectedIgnores = emptySet(),
            )
        }
        repository.saveIgnores(_uiState.value.ignores.map { it.absolutePath })
    }

    fun toggleIgnoreSelection(directory: File) {
        mutate { state ->
            val selected = if (directory in state.selectedIgnores) {
                state.selectedIgnores - directory
            } else {
                state.selectedIgnores + directory
            }
            state.copy(selectedIgnores = selected)
        }
    }

    fun onDeleteOrphansChanged(enabled: Boolean) {
        mutate { it.copy(deleteOrphans = enabled) }
        repository.saveDeleteOrphans(enabled)
    }

    fun onPreserveSymbolicLinksChanged(enabled: Boolean) {
        mutate { it.copy(preserveSymbolicLinks = enabled) }
        repository.savePreserveSymbolicLinks(enabled)
    }

    fun selectDirectory(role: DirectoryRole) {
        chooseDirectory(role.title, _uiState.value.directory(role)) { path -> selectRecentDirectory(role, path) }
    }

    private fun chooseDirectory(title: StringResource, initialPath: String?, onChosen: (String) -> Unit) {
        if (choosing?.isActive == true) return
        choosing = viewModelScope.launch {
            directoryChooser.chooseDirectory(title, initialPath)?.let(onChosen)
        }
    }

    fun selectRecentDirectory(role: DirectoryRole, path: String) {
        updateDirectory(role, path)
        val history = _uiState.value.history(role).withRecentDirectory(path)
        mutate { it.withHistory(role, history) }
        repository.saveHistory(role, history)
    }

    fun clearDirectory(role: DirectoryRole) {
        updateDirectory(role, null)
    }

    fun recheckDirectories() {
        viewModelScope.launch(ioDispatcher) { checkDirectories() }
    }

    fun cancelOperation() {
        when (_uiState.value.copyState) {
            CopyState.COPYING, CopyState.COPY_PAUSED, CopyState.DELETING, CopyState.DELETE_PAUSED -> {
                run?.cancel()
                job?.cancel()
                mutate { it.withClearedOperationUi(CopyState.IDLE) }
            }
            CopyState.IDLE, CopyState.FINISHED -> Unit
        }
    }

    fun onActionButtonClick() {
        when (_uiState.value.copyState) {
            CopyState.IDLE -> {
                val settings = _uiState.value
                val from = settings.sourceDir ?: return
                val to = settings.destDir ?: return
                mutate { it.withClearedOperationUi(CopyState.COPYING).copy(sessionReport = CopySessionReport()) }
                val newRun = CopyRun { reason, message ->
                    val time = NanoInstantGenerator.getPreciseInstant()
                    mutate { it.copy(sessionReport = it.sessionReport.with(reason, message, time)) }
                }
                run = newRun
                job = viewModelScope.launch(defaultDispatcher) {
                    oneRunAtATime.withLock { copyAndDeleteOrphans(from, to, settings, newRun) }
                }
            }
            CopyState.COPYING -> pause(CopyState.COPYING, CopyState.COPY_PAUSED)
            CopyState.COPY_PAUSED -> resume(CopyState.COPY_PAUSED, CopyState.COPYING)
            CopyState.DELETING -> pause(CopyState.DELETING, CopyState.DELETE_PAUSED)
            CopyState.DELETE_PAUSED -> resume(CopyState.DELETE_PAUSED, CopyState.DELETING)
            CopyState.FINISHED -> {
                mutate { it.withClearedOperationUi(CopyState.IDLE) }
            }
        }
    }

    internal fun pause(from: CopyState, to: CopyState) {
        if (_uiState.updateAndGet { it.withCopyState(from, to) }.copyState == to) run?.pause()
    }

    private fun resume(from: CopyState, to: CopyState) {
        mutate { it.withCopyState(from, to) }
        run?.resume()
    }

    private fun loadPreferences() {
        val prefs = repository.load()
        _uiState.update {
            val loaded = it.copy(
                deleteOrphans = prefs.deleteOrphans,
                preserveSymbolicLinks = prefs.preserveSymbolicLinks,
                sourceDir = prefs.sourceDir,
                destDir = prefs.destDir,
                ignores = prefs.ignores.map(::File),
            )
            loaded.copy(
                histories = DirectoryRole.entries.associateWith { role ->
                    val history = prefs.histories[role].orEmpty()
                    loaded.directory(role)?.let(history::withRecentDirectory) ?: history
                },
            )
        }
    }

    private fun updateDirectory(role: DirectoryRole, path: String?) {
        when (role) {
            DirectoryRole.Source -> repository.saveSourceDir(path)
            DirectoryRole.Destination -> repository.saveDestDir(path)
        }
        mutate { it.withDirectory(role, path) }
        maybePrepareDestination()
        checkDirectories()
    }

    private fun checkDirectories() {
        mutate { it.copy(directoryValidation = validateDirectories(it.sourceDir, it.destDir)) }
    }

    private fun maybePrepareDestination() {
        val state = _uiState.value
        if (state.sourceDir != null && state.destDir != null) {
            prepareDestination(state.destDir)
        }
    }

    private suspend fun copyAndDeleteOrphans(from: String, to: String, settings: CopyUiState, run: CopyRun) {
        val validation = validateDirectories(from, to)
        if (!validation.canProceed) {
            run.mutate { it.withClearedOperationUi(CopyState.IDLE).copy(directoryValidation = validation) }
            return
        }
        val ignores = settings.ignores.map { it.absolutePath }
        engine.copy(
            from,
            to,
            ignores,
            run,
            onProgress = { percent -> run.mutate { it.copy(copyProgressPercent = percent) } },
            onCounts = { files, subfolders ->
                run.mutate { it.copy(fileCount = files, subfolderCount = subfolders) }
            },
            onCopyDecision = { copied -> run.mutate { it.withCopyDecision(copied) } },
            preserveSymbolicLinks = settings.preserveSymbolicLinks,
        )
        run.mutate { it.copy(copyPhaseComplete = true) }
        if (settings.deleteOrphans) {
            moveTo(CopyState.DELETING)
            engine.deleteOrphans(
                from,
                to,
                ignores,
                run,
                onProgress = { percent -> run.mutate { it.copy(orphanProgressPercent = percent) } },
            )
            run.mutate { it.copy(orphanPhaseComplete = true) }
        }
        moveTo(CopyState.FINISHED)
    }

    private suspend fun moveTo(next: CopyState) {
        do {
            val current = _uiState.first { !it.isPaused }
        } while (!_uiState.compareAndSet(current, current.copy(copyState = next)))
    }

    private fun CopyRun.mutate(transform: (CopyUiState) -> CopyUiState) {
        _uiState.update { if (isCancelled) it else transform(it) }
    }

    private fun mutate(transform: (CopyUiState) -> CopyUiState) {
        _uiState.update(transform)
    }
}

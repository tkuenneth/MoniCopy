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
import com.thomaskuenneth.monicopy.blockingGetString
import com.thomaskuenneth.monicopy.generated.resources.Res
import com.thomaskuenneth.monicopy.generated.resources.add_ignored_directory
import com.thomaskuenneth.monicopy.platform.DirectoryChooser
import com.thomaskuenneth.monicopy.prepareDestination
import com.thomaskuenneth.monicopy.validateDirectories
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
) : ViewModel() {

    private val oneRunAtATime = Mutex()
    private var run: Job? = null
    private val _uiState = MutableStateFlow(CopyUiState())
    val uiState: StateFlow<CopyUiState> = _uiState.asStateFlow()

    init {
        loadPreferences()
        maybePrepareDestination()
        checkDirectories()
    }

    override fun onCleared() {
        repository.saveIgnores(_uiState.value.ignores.map { it.absolutePath })
        super.onCleared()
    }

    fun addIgnore() {
        val title = blockingGetString(Res.string.add_ignored_directory)
        val result = directoryChooser.chooseDirectory(title, _uiState.value.sourceDir)
        if (result != null) {
            val directory = File(result)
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
        val title = blockingGetString(role.title)
        directoryChooser.chooseDirectory(title, _uiState.value.directory(role))?.let { path ->
            selectRecentDirectory(role, path)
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
        viewModelScope.launch(Dispatchers.IO) { checkDirectories() }
    }

    fun cancelOperation() {
        when (_uiState.value.copyState) {
            CopyState.COPYING, CopyState.COPY_PAUSED, CopyState.DELETING, CopyState.DELETE_PAUSED -> {
                run?.cancel()
                mutate { it.withClearedOperationUi(CopyState.IDLE) }
                engine.cancel()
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
                mutate { it.withClearedOperationUi(CopyState.COPYING) }
                run = viewModelScope.launch(Dispatchers.Default) {
                    oneRunAtATime.withLock { copyAndDeleteOrphans(from, to, settings) }
                }
            }
            CopyState.COPYING -> {
                mutate { it.copy(copyState = CopyState.COPY_PAUSED) }
            }
            CopyState.COPY_PAUSED -> {
                mutate { it.copy(copyState = CopyState.COPYING) }
                engine.resume()
            }
            CopyState.DELETING -> {
                mutate { it.copy(copyState = CopyState.DELETE_PAUSED) }
            }
            CopyState.DELETE_PAUSED -> {
                mutate { it.copy(copyState = CopyState.DELETING) }
                engine.resume()
            }
            CopyState.FINISHED -> {
                mutate { it.withClearedOperationUi(CopyState.IDLE) }
            }
        }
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

    private suspend fun copyAndDeleteOrphans(from: String, to: String, settings: CopyUiState) {
        val job = currentCoroutineContext().job
        val validation = validateDirectories(from, to)
        if (!validation.canProceed) {
            job.mutate { it.withClearedOperationUi(CopyState.IDLE).copy(directoryValidation = validation) }
            return
        }
        val ignores = settings.ignores.map { it.absolutePath }
        CopySessionReporter.begin()
        engine.copyStateProvider = { if (job.isActive) _uiState.value.copyState else CopyState.IDLE }
        engine.copy(
            from,
            to,
            ignores,
            onProgress = { percent -> job.mutate { it.copy(copyProgressPercent = percent) } },
            onCounts = { files, subfolders ->
                job.mutate { it.copy(fileCount = files, subfolderCount = subfolders) }
            },
            onCopyDecision = { copied -> job.mutate { it.withCopyDecision(copied) } },
            preserveSymbolicLinks = settings.preserveSymbolicLinks,
        )
        job.mutate { it.copy(copyPhaseComplete = true) }
        if (settings.deleteOrphans) {
            job.moveTo(CopyState.DELETING)
            engine.deleteOrphans(
                from,
                to,
                ignores,
                onProgress = { percent -> job.mutate { it.copy(orphanProgressPercent = percent) } },
            )
            job.mutate { it.copy(orphanPhaseComplete = true) }
        }
        job.moveTo(CopyState.FINISHED)
    }

    private suspend fun Job.moveTo(next: CopyState) {
        do {
            val current = _uiState.first { !it.isPaused }
            ensureActive()
        } while (!_uiState.compareAndSet(current, current.copy(copyState = next)))
    }

    private fun Job.mutate(transform: (CopyUiState) -> CopyUiState) {
        _uiState.update { if (isActive) transform(it) else it }
    }

    private fun mutate(transform: (CopyUiState) -> CopyUiState) {
        _uiState.update(transform)
    }
}

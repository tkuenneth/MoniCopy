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

import com.thomaskuenneth.monicopy.platform.DirectoryChooser
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Semaphore
import org.jetbrains.compose.resources.StringResource

internal class RecordingCopyRepository(
    private val preferences: CopyPreferences,
) : CopyRepository {
    val savedSourceDirs = mutableListOf<String?>()
    val savedDestDirs = mutableListOf<String?>()
    val savedDeleteOrphans = mutableListOf<Boolean>()
    val savedPreserveSymbolicLinks = mutableListOf<Boolean>()
    val savedIgnores = mutableListOf<List<String>>()
    val savedHistories = DirectoryRole.entries.associateWith { mutableListOf<List<String>>() }

    fun savedDirectories(role: DirectoryRole): List<String?> = when (role) {
        DirectoryRole.Source -> savedSourceDirs
        DirectoryRole.Destination -> savedDestDirs
    }

    override fun load(): CopyPreferences = preferences
    override fun saveSourceDir(path: String?) {
        savedSourceDirs += path
    }

    override fun saveDestDir(path: String?) {
        savedDestDirs += path
    }

    override fun saveDeleteOrphans(enabled: Boolean) {
        savedDeleteOrphans += enabled
    }

    override fun savePreserveSymbolicLinks(enabled: Boolean) {
        savedPreserveSymbolicLinks += enabled
    }

    override fun saveIgnores(ignores: List<String>) {
        savedIgnores += ignores
    }

    override fun saveHistory(role: DirectoryRole, paths: List<String>) {
        savedHistories.getValue(role) += paths
    }
}

internal class ControllableCopyEngine : CopyEngine {
    val calls = CopyOnWriteArrayList<String>()
    val runs = CopyOnWriteArrayList<CopyRun>()
    val copyStarts = Semaphore(0)
    var duringFirstCopy: () -> Unit = {}
    var duringDelete: () -> Unit = {}
    var copyDecisions = emptyList<Boolean>()
    var issues = emptyList<Pair<CopySessionReason, String>>()
    var lastPreserveSymbolicLinks: Boolean? = null
    val passedIgnores = CopyOnWriteArrayList<List<String>>()
    @Volatile
    var firstOnCounts: ((fileCount: Long, subfolderCount: Long) -> Unit)? = null

    override fun copy(
        fromPath: String,
        toPath: String,
        ignores: List<String>,
        run: CopyRun,
        onProgress: (Int) -> Unit,
        onCounts: (fileCount: Long, subfolderCount: Long) -> Unit,
        onCopyDecision: (copied: Boolean) -> Unit,
        preserveSymbolicLinks: Boolean,
    ) {
        runs += run
        passedIgnores += ignores
        lastPreserveSymbolicLinks = preserveSymbolicLinks
        calls += "copy"
        copyStarts.release()
        if (firstOnCounts == null) {
            firstOnCounts = onCounts
            duringFirstCopy()
        }
        issues.forEach { (reason, message) -> run.report(reason, message) }
        copyDecisions.forEach(onCopyDecision)
        onProgress(100)
    }

    override fun deleteOrphans(
        sourcePath: String,
        destPath: String,
        ignores: List<String>,
        run: CopyRun,
        onProgress: (Int) -> Unit,
    ) {
        runs += run
        passedIgnores += ignores
        calls += "deleteOrphans"
        duringDelete()
        onProgress(100)
    }
}

internal class ScriptedDirectoryChooser : DirectoryChooser {
    var whileOpen: suspend () -> Unit = {}
    private val results = mutableListOf<String?>()
    var requestCount = 0
        private set

    fun enqueue(vararg paths: String?) {
        results.addAll(paths)
    }

    override suspend fun chooseDirectory(title: StringResource, initialPath: String?): String? {
        requestCount++
        whileOpen()
        return results.removeFirstOrNull()
    }
}

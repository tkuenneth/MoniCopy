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

import com.thomaskuenneth.monicopy.FileCopier
import com.thomaskuenneth.monicopy.FileStore
import com.thomaskuenneth.monicopy.FolderMap
import com.thomaskuenneth.monicopy.MD5
import com.thomaskuenneth.monicopy.blockingGetString
import com.thomaskuenneth.monicopy.generated.resources.Res
import com.thomaskuenneth.monicopy.generated.resources.could_not_copy
import com.thomaskuenneth.monicopy.generated.resources.could_not_delete
import com.thomaskuenneth.monicopy.generated.resources.could_not_set_last_modified
import com.thomaskuenneth.monicopy.generated.resources.folder_not_readable
import com.thomaskuenneth.monicopy.generated.resources.interruption_while_joining_threads
import com.thomaskuenneth.monicopy.generated.resources.not_a_directory
import com.thomaskuenneth.monicopy.generated.resources.source_missing_or_empty
import org.koin.core.annotation.Single
import java.io.File
import java.io.IOException
import java.nio.file.DirectoryIteratorException
import java.nio.file.DirectoryStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path

@Single
class DefaultCopyEngine : CopyEngine {

    internal var copier = FileCopier()
    private val mdFrom = MD5()
    private val sbFrom = StringBuilder()
    private val mdTo = MD5()
    private val sbTo = StringBuilder()
    private val symbolicLinks = ArrayList<File>(FileStore.SYMBOLIC_LINKS_INITIAL_CAPACITY)
    private val symbolicLinkPreserver = SymbolicLinkPreserver()

    internal val rememberedSymbolicLinks: List<File>
        get() = symbolicLinks

    internal var fileStoreFactory: (CopyRun) -> FileStore = { FileStore(it) }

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
        try {
            copyInternal(
                File(fromPath), File(toPath), ignores, run, onProgress, onCounts, onCopyDecision, preserveSymbolicLinks,
            )
        } catch (_: CopyCancelledException) {
        }
    }

    override fun deleteOrphans(
        sourcePath: String,
        destPath: String,
        ignores: List<String>,
        run: CopyRun,
        onProgress: (Int) -> Unit,
    ) {
        try {
            deleteOrphansInternal(File(sourcePath), File(destPath), ignores, run, onProgress)
        } catch (_: CopyCancelledException) {
        }
    }

    private fun copyInternal(
        from: File,
        to: File,
        ignores: List<String>,
        run: CopyRun,
        onProgress: (Int) -> Unit,
        onCounts: (fileCount: Long, subfolderCount: Long) -> Unit,
        onCopyDecision: (copied: Boolean) -> Unit,
        preserveSymbolicLinks: Boolean,
    ) {
        val store = fileStoreFactory(run)
        val files = store.fill(from, ignores)
        rememberSymbolicLinksFrom(store)
        if (files == null) {
            onCounts(0L, 0L)
            reportInitialProgress(0L, onProgress)
            maybePreserveSymbolicLinks(preserveSymbolicLinks, from, to, run)
            return
        }
        for (directory in store.unreadableDirectories) {
            reportCouldNotCopy(run, directory.absolutePath, blockingGetString(Res.string.folder_not_readable))
        }
        val numberOfFiles = store.numberOfFiles
        val subfolderCount = (store.numberOfDirectories - 1).coerceAtLeast(0)
        onCounts(numberOfFiles, subfolderCount)
        val folders = BackupFolders(to)
        var numberOfProcessedFiles = 0L
        var lastReported = reportInitialProgress(numberOfFiles, onProgress)
        for (fileToCopy in files) {
            run.checkForPause()
            copyFile(fileToCopy, File(to, relativePathUnder(from, fileToCopy)), folders, run, onCopyDecision)
            lastReported = reportSteppedProgress(
                processed = ++numberOfProcessedFiles,
                total = numberOfFiles,
                lastReported = lastReported,
                onProgress = onProgress,
            )
        }
        maybePreserveSymbolicLinks(preserveSymbolicLinks, from, to, run)
    }

    private fun copyFile(
        source: File,
        destination: File,
        folders: BackupFolders,
        run: CopyRun,
        onCopyDecision: (copied: Boolean) -> Unit,
    ) {
        try {
            folders.prepareFor(destination)
            deleteIfLink(destination)
            val mustBeCopied = mustBeCopied(source, destination, run)
            onCopyDecision(mustBeCopied)
            if (!mustBeCopied) return
            val ok = if (mdFrom.canReadFromBuffer()) {
                copier.copy(mdFrom.buffer, mdFrom.lengthOfFile, destination)
            } else {
                copier.copy(source, destination)
            }
            if (ok) {
                copyLastModified(source, destination, run)
            } else {
                reportCouldNotCopy(run, source.absolutePath, "length mismatch after copy")
            }
        } catch (e: IOException) {
            reportCouldNotCopy(run, source.absolutePath, e.localizedMessage)
        }
    }

    private fun copyLastModified(source: File, destination: File, run: CopyRun) {
        try {
            Files.setLastModifiedTime(destination.toPath(), Files.getLastModifiedTime(source.toPath()))
        } catch (e: IOException) {
            run.report(
                CopySessionReason.CouldNotSetLastModified,
                blockingGetString(Res.string.could_not_set_last_modified, destination.absolutePath),
                e,
            )
        }
    }

    private fun maybePreserveSymbolicLinks(
        preserveSymbolicLinks: Boolean,
        from: File,
        to: File,
        run: CopyRun,
    ) {
        if (!preserveSymbolicLinks) return
        symbolicLinkPreserver.preserve(symbolicLinks, from, to, run) { source, detail ->
            reportCouldNotCopy(run, source.absolutePath, detail)
        }
    }

    private fun reportCouldNotCopy(run: CopyRun, path: String, detail: String?) {
        val message = blockingGetString(Res.string.could_not_copy, path, detail.orEmpty())
        run.report(CopySessionReason.CouldNotCopy, message)
    }

    private fun deleteOrphansInternal(
        sourceDir: File,
        destDir: File,
        ignores: List<String>,
        run: CopyRun,
        onProgress: (Int) -> Unit,
    ) {
        val store = fileStoreFactory(run)
        val files = store.fill(destDir, ignores)
        rememberSymbolicLinksFrom(store)
        if (files == null) {
            reportInitialProgress(0L, onProgress)
            return
        }
        val numberOfFiles = store.numberOfFiles
        for (directory in store.unreadableDirectories) {
            reportCouldNotDelete(run, directory.absolutePath, blockingGetString(Res.string.folder_not_readable))
        }
        val folders = collectFolders(destDir, ignores)
        val total = numberOfFiles + folders.size.toLong()
        var processed = 0L
        var lastReported = reportInitialProgress(total, onProgress)
        for (fileToDelete in files) {
            run.checkForPause()
            deleteOrphanEntry(fileToDelete, sourceDir, destDir, run)
            lastReported = reportSteppedProgress(
                processed = ++processed,
                total = total,
                lastReported = lastReported,
                onProgress = onProgress,
            )
        }
        for (linkToDelete in store.symbolicLinks) {
            run.checkForPause()
            deleteOrphanEntry(linkToDelete, sourceDir, destDir, run)
        }
        for (folder in folders) {
            run.checkForPause()
            if (!folder.isDirectory) {
                val message = blockingGetString(Res.string.not_a_directory, folder.absolutePath)
                run.report(CopySessionReason.NotADirectory, message)
            } else {
                val children = folder.list()
                if (children != null && children.isEmpty()) {
                    if (folder.absoluteFile != destDir.absoluteFile) {
                        deleteWhileSourceIsAvailable(folder, sourceDir, run)
                    }
                }
            }
            lastReported = reportSteppedProgress(
                processed = ++processed,
                total = total,
                lastReported = lastReported,
                onProgress = onProgress,
            )
        }
    }

    private fun deleteOrphanEntry(
        destEntry: File,
        sourceDir: File,
        destDir: File,
        run: CopyRun,
    ) {
        val name = relativePathUnder(destDir, destEntry)
        val sourceEntry = File(sourceDir, name)
        if (!Files.notExists(sourceEntry.toPath(), LinkOption.NOFOLLOW_LINKS)) {
            return
        }
        deleteWhileSourceIsAvailable(destEntry, sourceDir, run)
    }

    private fun deleteWhileSourceIsAvailable(path: File, sourceDir: File, run: CopyRun) {
        if (!hasEntries { Files.newDirectoryStream(sourceDir.toPath()) }) {
            run.report(
                CopySessionReason.CouldNotDelete,
                blockingGetString(Res.string.source_missing_or_empty, sourceDir.absolutePath),
            )
            throw CopyCancelledException()
        }
        deletePath(path, run)
    }

    internal fun hasEntries(openDirectory: () -> DirectoryStream<Path>): Boolean = try {
        openDirectory().use { it.iterator().hasNext() }
    } catch (_: IOException) {
        false
    } catch (_: DirectoryIteratorException) {
        false
    }

    private fun deletePath(path: File, run: CopyRun) {
        try {
            Files.delete(path.toPath())
        } catch (e: IOException) {
            reportCouldNotDelete(run, path.absolutePath, e.localizedMessage)
        }
    }

    private fun reportCouldNotDelete(run: CopyRun, path: String, detail: String?) {
        run.report(
            CopySessionReason.CouldNotDelete,
            blockingGetString(Res.string.could_not_delete, path, detail.orEmpty()),
        )
    }

    private fun collectFolders(base: File, ignores: List<String>): List<File> {
        val folderMap = FolderMap()
        folderMap.fill(base, ignores)
        val folders = ArrayList<File>()
        val iterator = folderMap.iterator
        while (iterator.hasNext()) {
            folders.add(iterator.next())
        }
        return folders
    }

    private fun rememberSymbolicLinksFrom(store: FileStore) {
        symbolicLinks.clear()
        symbolicLinks.addAll(store.symbolicLinks)
    }

    private fun reportInitialProgress(
        total: Long,
        onProgress: (Int) -> Unit,
    ): Int {
        val percent = if (total == 0L) 100 else 0
        onProgress(percent)
        return percent
    }

    private fun reportSteppedProgress(
        processed: Long,
        total: Long,
        lastReported: Int,
        onProgress: (Int) -> Unit,
    ): Int {
        if (total <= 0L) {
            onProgress(100)
            return 100
        }
        val percent = ((100.0 * processed) / total).toInt().coerceIn(0, 100)
        if (percent % 10 == 0 && percent != lastReported) {
            onProgress(percent)
            return percent
        }
        return lastReported
    }

    @Synchronized
    private fun mustBeCopied(fileToCopy: File, destination: File, run: CopyRun): Boolean {
        mdFrom.reset()
        if (!destination.exists()) {
            return true
        }
        val lenFileToCopy = fileToCopy.length()
        val lenDestination = destination.length()
        if (lenFileToCopy != lenDestination) {
            return true
        }
        val lastModifiedSource = fileToCopy.lastModified()
        val lastModifiedDest = destination.lastModified()
        if (lastModifiedSource == lastModifiedDest) {
            return false
        }
        val tFrom = Thread {
            sbFrom.setLength(0)
            mdFrom.getChecksum(fileToCopy)?.let { sbFrom.append(it) }
        }
        val tTo = Thread {
            sbTo.setLength(0)
            mdTo.getChecksum(destination)?.let { sbTo.append(it) }
        }
        tFrom.start()
        tTo.start()
        try {
            tFrom.join()
            tTo.join()
        } catch (e: InterruptedException) {
            run.report(
                CopySessionReason.Interrupted,
                blockingGetString(Res.string.interruption_while_joining_threads),
                e,
            )
            return true
        }
        val copy = sbFrom.isEmpty() || sbFrom.toString() != sbTo.toString()
        if (!copy) copyLastModified(fileToCopy, destination, run)
        return copy
    }
}

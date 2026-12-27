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
@file:OptIn(ExperimentalPathApi::class)

package com.thomaskuenneth.monicopy.copy

import com.thomaskuenneth.monicopy.FileCopier
import com.thomaskuenneth.monicopy.FileStore
import com.thomaskuenneth.monicopy.TestIoSizes
import com.thomaskuenneth.monicopy.awaitThreadState
import com.thomaskuenneth.monicopy.generated.resources.Res
import com.thomaskuenneth.monicopy.generated.resources.not_a_directory
import com.thomaskuenneth.monicopy.generated.resources.source_missing_or_empty
import com.thomaskuenneth.monicopy.temporaryDirectoryFixture
import de.infix.testBalloon.framework.core.TestCompartment
import de.infix.testBalloon.framework.core.testSuite
import java.io.IOException
import java.nio.file.DirectoryIteratorException
import java.nio.file.DirectoryStream
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.isRegularFile
import kotlin.io.path.readBytes
import kotlin.io.path.readText
import kotlin.io.path.setLastModifiedTime
import kotlin.io.path.writeBytes
import kotlin.io.path.writeText
import kotlin.random.Random
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.jetbrains.compose.resources.getString

private const val ORPHANS_BEFORE_UNPLUGGING = 20
private const val TIMEOUT_SECONDS = 30L
private const val PRECIOUS = "precious"
private const val NEW = "new content"

val CopyEngineTests by testSuite(
    compartment = { TestCompartment.Sequential },
) {
    val copySizes = buildList {
        addAll(
            listOf(
                TestIoSizes.tiny,
                TestIoSizes.small,
                TestIoSizes.justUnder,
                TestIoSizes.exact,
                TestIoSizes.justOver,
                TestIoSizes.wellOver,
            ),
        )
        val random = Random(42)
        repeat(5) { add(random.nextInt(1, TestIoSizes.buffer * 2 + 1)) }
    }.distinct().sorted()

    temporaryDirectoryFixture().asParameterForEach {
        for (size in copySizes) {
            test("file of $size bytes is copied correctly") { directory ->
                val ws = CopyEngineWorkspace(directory)
                val content = ByteArray(size).also { SecureRandom().nextBytes(it) }
                val sourceFile = ws.source.resolve("payload.bin").also { it.writeBytes(content) }

                ws.copy()

                val copied = ws.dest.resolve("payload.bin")
                assertTrue(copied.isRegularFile())
                assertEquals(size.toLong(), Files.size(copied))
                assertContentEquals(content, copied.readBytes())
                assertContentEquals(content, sourceFile.readBytes())
            }
        }

        test("nested source tree is recreated under destination") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val nested = ws.source.resolve("a").resolve("b").resolve("c").also { it.createDirectories() }
            val content = byteArrayOf(7, 8, 9)
            nested.resolve("deep.bin").writeBytes(content)

            ws.copy()

            val copied = ws.dest.resolve("a").resolve("b").resolve("c").resolve("deep.bin")
            assertTrue(copied.isRegularFile())
            assertContentEquals(content, copied.readBytes())
        }

        test("ignored source directories are not copied") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("kept.txt").writeBytes(byteArrayOf(1))
            val ignored = ws.source.resolve("ignored").also { it.createDirectories() }
            ignored.resolve("secret.txt").writeBytes(byteArrayOf(2))

            ws.copy(
                ignores = listOf(ignored.toFile().absolutePath),
            )

            assertTrue(ws.dest.resolve("kept.txt").isRegularFile())
            assertFalse(ws.dest.resolve("ignored").resolve("secret.txt").exists())
        }

        test("orphaned destination files are deleted without touching the source") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val keepContent = byteArrayOf(1, 2, 3, 4)
            val sourceKeep = ws.source.resolve("keep.txt").also { it.writeBytes(keepContent) }
            ws.dest.resolve("keep.txt").writeBytes(keepContent)
            val orphan = ws.dest.resolve("orphan.txt").also { it.writeBytes(byteArrayOf(9, 9, 9)) }
            val sourceOnly = ws.source.resolve("only-in-source.txt").also { it.writeBytes(byteArrayOf(7)) }

            ws.deleteOrphans()

            assertFalse(orphan.exists())
            assertTrue(ws.dest.resolve("keep.txt").isRegularFile())
            assertContentEquals(keepContent, sourceKeep.readBytes())
            assertTrue(sourceOnly.isRegularFile())
            assertContentEquals(byteArrayOf(7), sourceOnly.readBytes())
            assertFalse(ws.dest.resolve("only-in-source.txt").exists())
        }

        test("empty orphaned destination directories are pruned") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("keep.txt").writeBytes(byteArrayOf(1))
            ws.dest.resolve("keep.txt").writeBytes(byteArrayOf(1))
            val orphanDir = ws.dest.resolve("empty-orphan").also { it.createDirectories() }
            orphanDir.resolve("nested").createDirectories()

            ws.deleteOrphans()

            assertFalse(ws.dest.resolve("empty-orphan").exists())
            assertTrue(ws.dest.resolve("keep.txt").isRegularFile())
            assertTrue(ws.source.resolve("keep.txt").isRegularFile())
        }

        test("no orphans are deleted when the source is missing") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val backup = ws.dest.resolve("backup.txt").also { it.writeBytes(byteArrayOf(9)) }
            Files.delete(ws.source)

            ws.deleteOrphans()

            assertTrue(backup.isRegularFile())
            val message = getString(Res.string.source_missing_or_empty, ws.source.toFile().absolutePath)
            assertEquals(listOf(CopySessionReason.CouldNotDelete to message), ws.issues)
        }

        test("an empty destination directory is kept when the source is missing") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val emptyDir = ws.dest.resolve("empty").also { it.createDirectories() }
            Files.delete(ws.source)

            ws.deleteOrphans()

            assertTrue(emptyDir.exists())
        }

        test("a run that is already cancelled deletes nothing") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("keep.txt").writeBytes(byteArrayOf(1))
            val orphan = ws.dest.resolve("orphan.txt").also { it.writeBytes(byteArrayOf(9)) }
            ws.run.cancel()

            ws.deleteOrphans()

            assertTrue(orphan.isRegularFile())
        }

        test("no orphans are deleted when the source is empty") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val backup = ws.dest.resolve("backup.txt").also { it.writeBytes(byteArrayOf(9)) }

            ws.deleteOrphans()

            assertTrue(backup.isRegularFile())
        }

        test("deleting orphans stops when the source disappears on the way") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("keep.txt").writeBytes(byteArrayOf(1))
            repeat(ORPHANS_BEFORE_UNPLUGGING) { ws.dest.resolve("orphan-$it.txt").writeBytes(byteArrayOf(9)) }
            ws.deleteOrphans(onProgress = { percent ->
                if (percent > 0 && ws.source.exists()) {
                    Files.move(ws.source, ws.root.resolve("unplugged"))
                }
            })

            val remaining = ws.dest.toFile().list().orEmpty().size
            assertTrue(remaining in 1..<ORPHANS_BEFORE_UNPLUGGING, "$remaining files are left")
        }

        test("a source that fails while it is read counts as having no entries") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val failing = object : DirectoryStream<Path> {
                override fun iterator(): MutableIterator<Path> = object : MutableIterator<Path> {
                    override fun hasNext(): Boolean = throw DirectoryIteratorException(IOException("unplugged"))
                    override fun next(): Path = throw NoSuchElementException()
                    override fun remove() = throw UnsupportedOperationException()
                }

                override fun close() = Unit
            }

            assertFalse(ws.engine.hasEntries { failing })
        }

        test("a file is kept when its source directory cannot be read") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val locked = ws.source.resolve("locked").also { it.createDirectories() }
            locked.resolve("file.txt").writeBytes(byteArrayOf(1))
            val backup = ws.dest.resolve("locked").also { it.createDirectories() }.resolve("file.txt")
            backup.writeBytes(byteArrayOf(1))
            val isLocked = locked.toFile().setExecutable(false)
            try {
                if (isLocked && !Files.exists(locked.resolve("file.txt"))) {
                    ws.deleteOrphans()
                    assertTrue(backup.isRegularFile())
                }
            } finally {
                locked.toFile().setExecutable(true)
            }
        }

        test("destination root is not deleted when it becomes empty") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("only-in-source.txt").writeBytes(byteArrayOf(1))
            ws.dest.resolve("orphan.txt").writeBytes(byteArrayOf(9))
            val orphanDir = ws.dest.resolve("empty-orphan").also { it.createDirectories() }
            orphanDir.resolve("nested").createDirectories()

            ws.deleteOrphans()

            assertTrue(ws.dest.exists())
            assertTrue(Files.isDirectory(ws.dest))
            assertFalse(ws.dest.resolve("orphan.txt").exists())
            assertFalse(ws.dest.resolve("empty-orphan").exists())
        }

        test("ignored destination directories are not scanned for orphans") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("keep.txt").writeBytes(byteArrayOf(1))
            ws.dest.resolve("keep.txt").writeBytes(byteArrayOf(1))
            val ignored = ws.dest.resolve("ignored").also { it.createDirectories() }
            ignored.resolve("orphan.txt").writeBytes(byteArrayOf(9))

            ws.deleteOrphans(
                ignores = listOf(ignored.toFile().absolutePath),
            )

            assertTrue(ignored.resolve("orphan.txt").isRegularFile())
            assertTrue(ws.dest.resolve("keep.txt").isRegularFile())
        }

        test("orphaned destination symbolic links are deleted") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("keep.txt").writeBytes(byteArrayOf(1))
            ws.dest.resolve("keep.txt").writeBytes(byteArrayOf(1))
            val target = ws.root.resolve("link-target").also { it.createDirectories() }
            target.resolve("payload.bin").writeBytes(byteArrayOf(9))
            Files.createSymbolicLink(ws.dest.resolve("orphan-link"), target)

            ws.deleteOrphans()

            assertFalse(Files.exists(ws.dest.resolve("orphan-link"), LinkOption.NOFOLLOW_LINKS))
            assertTrue(target.resolve("payload.bin").isRegularFile())
            assertTrue(ws.dest.resolve("keep.txt").isRegularFile())
        }

        test("matching destination symbolic links are kept") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val target = ws.root.resolve("link-target").also { it.createDirectories() }
            val sourceLink = Files.createSymbolicLink(ws.source.resolve("kept-link"), target)
            Files.createSymbolicLink(ws.dest.resolve("kept-link"), target)

            ws.deleteOrphans()

            val destLink = ws.dest.resolve("kept-link")
            assertTrue(Files.isSymbolicLink(destLink))
            assertEquals(Files.readSymbolicLink(sourceLink), Files.readSymbolicLink(destLink))
        }

        test("directory symbolic links are not followed when pruning orphan folders") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("keep.txt").writeBytes(byteArrayOf(1))
            ws.dest.resolve("keep.txt").writeBytes(byteArrayOf(1))
            val outside = ws.root.resolve("outside").also { it.createDirectories() }
            val outsideChild = outside.resolve("must-survive").also { it.createDirectories() }
            outsideChild.resolve("nested").createDirectories()
            Files.createSymbolicLink(ws.dest.resolve("trap"), outside)

            ws.deleteOrphans()

            assertFalse(Files.exists(ws.dest.resolve("trap"), LinkOption.NOFOLLOW_LINKS))
            assertTrue(outsideChild.exists())
            assertTrue(outsideChild.resolve("nested").exists())
        }

        test("symbolic links are remembered and preserved when enabled") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val targetDir = ws.root.resolve("link-target").also { it.createDirectories() }
            targetDir.resolve("via-link.txt").writeBytes(byteArrayOf(42, 17, 99))
            val link = Files.createSymbolicLink(ws.source.resolve("linked-dir"), targetDir)
            ws.source.resolve("regular.txt").writeBytes(byteArrayOf(1, 2, 3))

            ws.copy(
                preserveSymbolicLinks = true,
            )

            val destLink = ws.dest.resolve("linked-dir")
            assertEquals(
                listOf(link.toAbsolutePath().toString()),
                ws.engine.rememberedSymbolicLinks.map { it.absolutePath },
            )
            assertTrue(Files.isSymbolicLink(destLink))
            assertEquals(Files.readSymbolicLink(link), Files.readSymbolicLink(destLink))
            assertContentEquals(byteArrayOf(1, 2, 3), ws.dest.resolve("regular.txt").readBytes())
            assertTrue(targetDir.resolve("via-link.txt").isRegularFile())
        }

        test("symbolic links are remembered but not preserved when disabled") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val targetDir = ws.root.resolve("link-target").also { it.createDirectories() }
            targetDir.resolve("via-link.txt").writeBytes(byteArrayOf(42, 17, 99))
            val link = Files.createSymbolicLink(ws.source.resolve("linked-dir"), targetDir)
            ws.source.resolve("regular.txt").writeBytes(byteArrayOf(1, 2, 3))

            ws.copy(
                preserveSymbolicLinks = false,
            )

            assertEquals(
                listOf(link.toAbsolutePath().toString()),
                ws.engine.rememberedSymbolicLinks.map { it.absolutePath },
            )
            assertFalse(Files.exists(ws.dest.resolve("linked-dir"), LinkOption.NOFOLLOW_LINKS))
            assertContentEquals(byteArrayOf(1, 2, 3), ws.dest.resolve("regular.txt").readBytes())
        }

        test("relative symbolic link targets are preserved as-is") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("target.txt").writeBytes(byteArrayOf(1, 2, 3))
            val relativeTarget = Path.of("target.txt")
            val link = Files.createSymbolicLink(ws.source.resolve("alias.txt"), relativeTarget)

            ws.copy(
                preserveSymbolicLinks = true,
            )

            val destLink = ws.dest.resolve("alias.txt")
            assertTrue(Files.isSymbolicLink(destLink))
            assertEquals(relativeTarget, Files.readSymbolicLink(link))
            assertEquals(relativeTarget, Files.readSymbolicLink(destLink))
            assertContentEquals(byteArrayOf(1, 2, 3), ws.dest.resolve("target.txt").readBytes())
        }

        test("file symbolic links are preserved by the engine") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val nested = ws.source.resolve("nested").also { it.createDirectories() }
            val target = ws.root.resolve("payload.bin").also { it.writeBytes(byteArrayOf(7, 8, 9)) }
            val link = Files.createSymbolicLink(nested.resolve("alias.bin"), target)

            ws.copy(
                preserveSymbolicLinks = true,
            )

            val destLink = ws.dest.resolve("nested/alias.bin")
            assertTrue(Files.isSymbolicLink(destLink))
            assertEquals(Files.readSymbolicLink(link), Files.readSymbolicLink(destLink))
        }

        test("ignored symbolic links are not preserved to the destination") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val target = ws.root.resolve("link-target").also { it.createDirectories() }
            val ignoredLink = Files.createSymbolicLink(ws.source.resolve("ignored-link"), target)
            Files.createSymbolicLink(ws.source.resolve("kept-link"), target)
            ws.source.resolve("regular.txt").writeBytes(byteArrayOf(1))

            ws.copy(
                ignores = listOf(ignoredLink.toAbsolutePath().toString()),
                preserveSymbolicLinks = true,
            )

            assertFalse(Files.exists(ws.dest.resolve("ignored-link"), LinkOption.NOFOLLOW_LINKS))
            assertTrue(Files.isSymbolicLink(ws.dest.resolve("kept-link")))
            assertContentEquals(byteArrayOf(1), ws.dest.resolve("regular.txt").readBytes())
        }

        test("preserved symbolic link is removed by orphan deletion after source link is gone") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val target = ws.root.resolve("link-target").also { it.createDirectories() }
            val sourceLink = Files.createSymbolicLink(ws.source.resolve("linked"), target)
            ws.source.resolve("keep.txt").writeBytes(byteArrayOf(1))

            ws.copy(
                preserveSymbolicLinks = true,
            )
            assertTrue(Files.isSymbolicLink(ws.dest.resolve("linked")))

            Files.delete(sourceLink)
            ws.deleteOrphans()

            assertFalse(Files.exists(ws.dest.resolve("linked"), LinkOption.NOFOLLOW_LINKS))
            assertTrue(ws.dest.resolve("keep.txt").isRegularFile())
            assertTrue(target.exists())
        }

        test("preserves a symbolic link by replacing an existing destination file") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val target = ws.root.resolve("link-target").also { it.createDirectories() }
            val link = Files.createSymbolicLink(ws.source.resolve("linked"), target)
            ws.dest.resolve("linked").writeBytes(byteArrayOf(7, 8, 9))

            ws.copy(
                preserveSymbolicLinks = true,
            )

            val destLink = ws.dest.resolve("linked")
            assertTrue(Files.isSymbolicLink(destLink))
            assertEquals(Files.readSymbolicLink(link), Files.readSymbolicLink(destLink))
            assertFalse(Files.isRegularFile(destLink, LinkOption.NOFOLLOW_LINKS))
        }

        test("preserves symbolic links when the source contains only links") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val target = ws.root.resolve("link-target").also { it.createDirectories() }
            val dirLink = Files.createSymbolicLink(ws.source.resolve("linked-dir"), target)
            val fileLink = Files.createSymbolicLink(ws.source.resolve("alias.txt"), Path.of("missing.txt"))
            var fileCount: Long? = null
            var subfolderCount: Long? = null

            ws.copy(
                onCounts = { files, folders ->
                    fileCount = files
                    subfolderCount = folders
                },
                preserveSymbolicLinks = true,
            )

            assertEquals(0L, fileCount)
            assertEquals(0L, subfolderCount)
            assertEquals(2, ws.engine.rememberedSymbolicLinks.size)
            assertTrue(Files.isSymbolicLink(ws.dest.resolve("linked-dir")))
            assertEquals(Files.readSymbolicLink(dirLink), Files.readSymbolicLink(ws.dest.resolve("linked-dir")))
            assertTrue(Files.isSymbolicLink(ws.dest.resolve("alias.txt")))
            assertEquals(Files.readSymbolicLink(fileLink), Files.readSymbolicLink(ws.dest.resolve("alias.txt")))
            assertFalse(Files.exists(ws.dest.resolve("alias.txt")))
        }

        test("zero-byte files are copied") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("empty.bin").writeBytes(byteArrayOf())

            ws.copy()

            val copied = ws.dest.resolve("empty.bin")
            assertTrue(copied.isRegularFile())
            assertEquals(0L, Files.size(copied))
            assertContentEquals(byteArrayOf(), copied.readBytes())
        }

        test("dangling symbolic links are preserved by the engine") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val relativeTarget = Path.of("does-not-exist")
            Files.createSymbolicLink(ws.source.resolve("dangling"), relativeTarget)
            ws.source.resolve("keep.txt").writeBytes(byteArrayOf(1))

            ws.copy(
                preserveSymbolicLinks = true,
            )

            val destLink = ws.dest.resolve("dangling")
            assertTrue(Files.isSymbolicLink(destLink))
            assertEquals(relativeTarget, Files.readSymbolicLink(destLink))
            assertFalse(Files.exists(destLink))
            assertTrue(ws.dest.resolve("keep.txt").isRegularFile())
        }

        test("destination symbolic link is kept when a source entry exists even if targets differ") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val sourceTarget = ws.root.resolve("source-target").also { it.createDirectories() }
            val destTarget = ws.root.resolve("dest-target").also { it.createDirectories() }
            Files.createSymbolicLink(ws.source.resolve("shared-link"), sourceTarget)
            Files.createSymbolicLink(ws.dest.resolve("shared-link"), destTarget)

            ws.deleteOrphans()

            val destLink = ws.dest.resolve("shared-link")
            assertTrue(Files.isSymbolicLink(destLink))
            assertEquals(destTarget, Files.readSymbolicLink(destLink))
            assertTrue(sourceTarget.exists())
            assertTrue(destTarget.exists())
        }

        test("destination file is kept when a source directory exists at the same relative path") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("same-name").createDirectories()
            ws.dest.resolve("same-name").writeBytes(byteArrayOf(1, 2, 3))

            ws.deleteOrphans()

            assertTrue(ws.dest.resolve("same-name").isRegularFile())
            assertContentEquals(byteArrayOf(1, 2, 3), ws.dest.resolve("same-name").readBytes())
            assertTrue(Files.isDirectory(ws.source.resolve("same-name")))
        }

        test("cancel while paused stops deleting orphans") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.dest.resolve("orphan-a.txt").writeBytes(byteArrayOf(1))
            ws.dest.resolve("orphan-b.txt").writeBytes(byteArrayOf(2))

            ws.run.pause()
            val done = CountDownLatch(1)
            val worker = thread(name = "delete-cancel-test", isDaemon = true) {
                try {
                    ws.deleteOrphans()
                } finally {
                    done.countDown()
                }
            }

            try {
                assertTrue(awaitThreadState(worker, Thread.State.WAITING))
                ws.run.cancel()
                assertTrue(done.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
                assertTrue(ws.dest.resolve("orphan-a.txt").exists())
                assertTrue(ws.dest.resolve("orphan-b.txt").exists())
            } finally {
                ws.run.resume()
            }
        }

        test("delete orphans waits while paused and completes after resume") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("keep.txt").writeBytes(byteArrayOf(1))
            ws.dest.resolve("keep.txt").writeBytes(byteArrayOf(1))
            ws.dest.resolve("orphan-a.txt").writeBytes(byteArrayOf(9))
            ws.dest.resolve("orphan-b.txt").writeBytes(byteArrayOf(8))

            ws.run.pause()
            val done = CountDownLatch(1)
            val worker = thread(name = "delete-pause-test", isDaemon = true) {
                try {
                    ws.deleteOrphans()
                } finally {
                    done.countDown()
                }
            }

            try {
                assertTrue(awaitThreadState(worker, Thread.State.WAITING))
                assertTrue(ws.dest.resolve("orphan-a.txt").exists())
                assertTrue(ws.dest.resolve("orphan-b.txt").exists())

                ws.run.resume()
                assertTrue(done.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
                assertFalse(ws.dest.resolve("orphan-a.txt").exists())
                assertFalse(ws.dest.resolve("orphan-b.txt").exists())
                assertTrue(ws.dest.resolve("keep.txt").isRegularFile())
            } finally {
                ws.run.resume()
            }
        }

        test("a cancelled run does not finish the scan") { directory ->
            val ws = CopyEngineWorkspace(directory)
            var isScanned = false
            ws.run.cancel()

            ws.copy(onCounts = { _, _ -> isScanned = true })

            assertFalse(isScanned)
        }

        test("cancel after the scan copies nothing") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("a.bin").writeBytes(byteArrayOf(1))

            ws.copy(onProgress = { ws.run.cancel() })

            assertFalse(ws.dest.resolve("a.bin").exists())
        }

        test("cancel after the scan preserves no symbolic links") { directory ->
            val ws = CopyEngineWorkspace(directory)
            Files.createSymbolicLink(ws.source.resolve("linked"), Path.of("anywhere"))

            ws.copy(onProgress = { ws.run.cancel() })

            assertFalse(Files.exists(ws.dest.resolve("linked"), LinkOption.NOFOLLOW_LINKS))
        }

        test("an ignored source has no files and no folders") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("a.txt").writeText(NEW)
            val counts = mutableListOf<Pair<Long, Long>>()

            ws.copy(
                ignores = listOf(ws.source.toFile().absolutePath),
                onCounts = { files, folders -> counts += files to folders },
            )

            assertEquals(listOf(0L to 0L), counts)
            assertFalse(ws.dest.resolve("a.txt").exists())
        }

        val orphans = mapOf<String, (Path) -> Unit>(
            "file" to { it.writeBytes(byteArrayOf(9)) },
            "folder" to { it.createDirectories() },
            "symbolic link" to { Files.createSymbolicLink(it, Path.of("anywhere")) },
        )
        for ((kind, create) in orphans) {
            test("cancel after the scan deletes no orphaned $kind") { directory ->
                val ws = CopyEngineWorkspace(directory)
                ws.source.resolve("keep.txt").writeBytes(byteArrayOf(1))
                val orphan = ws.dest.resolve("orphan").also(create)

                ws.deleteOrphans(onProgress = { ws.run.cancel() })

                assertTrue(Files.exists(orphan, LinkOption.NOFOLLOW_LINKS))
            }
        }

        test("a file that cannot be copied is reported") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val source = ws.source.resolve("a.bin").also { it.writeBytes(byteArrayOf(1)) }
            ws.dest.resolve("a.bin").createDirectories()

            ws.copy()

            val (reason, message) = ws.issues.single()
            assertEquals(CopySessionReason.CouldNotCopy, reason)
            assertTrue(message.contains(source.toFile().absolutePath))
        }

        test("an orphan that cannot be deleted is reported") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("keep.txt").writeBytes(byteArrayOf(1))
            val orphan = ws.dest.resolve("orphan.txt").also { it.writeBytes(byteArrayOf(9)) }

            ws.deleteOrphans(onProgress = { Files.deleteIfExists(orphan) })

            val (reason, message) = ws.issues.single()
            assertEquals(CopySessionReason.CouldNotDelete, reason)
            assertTrue(message.contains(orphan.toFile().absolutePath))
        }

        test("a folder that is gone when its turn comes is reported") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("keep.txt").writeBytes(byteArrayOf(1))
            val folder = ws.dest.resolve("orphan").createDirectories()

            ws.deleteOrphans(onProgress = { Files.deleteIfExists(folder) })

            val message = getString(Res.string.not_a_directory, folder.toFile().absolutePath)
            assertEquals(listOf(CopySessionReason.NotADirectory to message), ws.issues)
        }

        test("a file in the backup that is a link is replaced, and its target stays as it is") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val target = directory.resolve("outside.txt").also { it.writeText(PRECIOUS) }
            ws.source.resolve("a.txt").writeText(NEW)
            Files.createSymbolicLink(ws.dest.resolve("a.txt"), target.toAbsolutePath())

            ws.copy()

            assertEquals(PRECIOUS, target.readText())
            assertFalse(Files.isSymbolicLink(ws.dest.resolve("a.txt")))
            assertEquals(NEW, ws.dest.resolve("a.txt").readText())
        }

        val folderContents = mapOf<String, (Path) -> Unit>(
            "file" to { it.writeText(NEW) },
            "link" to { Files.createSymbolicLink(it, Path.of(NEW)) },
            "folder" to { it.createDirectories().resolve("a.txt").writeText(NEW) },
        )
        for ((kind, create) in folderContents) {
            test("a link that became a folder with a $kind is replaced, and its target stays as it is") { directory ->
                val ws = CopyEngineWorkspace(directory)
                val target = directory.resolve("outside").createDirectories()
                target.resolve("entry").writeText(PRECIOUS)
                val link = Files.createSymbolicLink(ws.source.resolve("photos"), target.toAbsolutePath())
                ws.copy()
                assertTrue(Files.isSymbolicLink(ws.dest.resolve("photos")))
                Files.delete(link)
                ws.source.resolve("photos").createDirectories().resolve("entry").also(create)

                ws.copy()

                assertFalse(Files.isSymbolicLink(target.resolve("entry")))
                assertEquals(PRECIOUS, target.resolve("entry").readText())
                assertFalse(Files.isSymbolicLink(ws.dest.resolve("photos")))
                assertTrue(Files.exists(ws.dest.resolve("photos").resolve("entry"), LinkOption.NOFOLLOW_LINKS))
            }
        }

        test("a destination that is a link stays a link and receives the copy") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("a.txt").writeText(NEW)
            Files.createSymbolicLink(ws.source.resolve("linked"), Path.of("anywhere"))
            val link = Files.createSymbolicLink(directory.resolve("link"), ws.dest)

            ws.engine.copy(ws.source.toString(), link.toString(), emptyList(), ws.run, {}, { _, _ -> }, {}, true)

            assertTrue(Files.isSymbolicLink(link))
            assertEquals(NEW, ws.dest.resolve("a.txt").readText())
            assertTrue(Files.isSymbolicLink(ws.dest.resolve("linked")))
        }

        test("a preserved link whose target is gone is not an orphan") { directory ->
            val ws = CopyEngineWorkspace(directory)
            Files.createSymbolicLink(ws.source.resolve("linked"), directory.resolve("gone"))

            ws.copy()
            ws.deleteOrphans()

            assertTrue(Files.isSymbolicLink(ws.dest.resolve("linked")))
        }

        test("empty folders behind a link that is kept are not deleted") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val empty = directory.resolve("outside").resolve("empty").createDirectories()
            listOf(ws.source, ws.dest).forEach { Files.createSymbolicLink(it.resolve("linked"), empty.parent) }

            ws.deleteOrphans()

            assertTrue(empty.exists())
        }

        test("a time that cannot be taken over is reported") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val source = ws.source.resolve("a.txt").also { it.writeText("new") }
            val copy = ws.dest.resolve("a.txt").also { it.writeText("old") }
            copy.toFile().setLastModified(source.toFile().lastModified() - 60_000)

            ws.copy(onCopyDecision = { Files.delete(source) })

            assertEquals("new", copy.readText())
            assertEquals(listOf(CopySessionReason.CouldNotSetLastModified), ws.issues.map { it.first })
        }

        test("a copy that is shorter than its source is reported") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("a.txt").writeText(NEW)
            ws.engine.copier = object : FileCopier() {
                override fun copy(from: File, to: File): Boolean = false
            }

            ws.copy()

            assertEquals(listOf(CopySessionReason.CouldNotCopy), ws.issues.map { it.first })
        }

        test("a link that cannot be replaced keeps its target as it is and is reported") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val target = directory.resolve("outside").createDirectories()
            val names = listOf("a.txt", "b.txt")
            val folder = ws.source.resolve("photos").createDirectories()
            names.forEach { folder.resolve(it).writeText(NEW) }
            Files.createSymbolicLink(ws.dest.resolve("photos"), target.toAbsolutePath())
            assertTrue(ws.dest.toFile().setWritable(false))

            try {
                ws.copy()
            } finally {
                ws.dest.toFile().setWritable(true)
            }

            assertEquals(emptyList(), target.toFile().list()?.toList())
            assertEquals(List(names.size) { CopySessionReason.CouldNotCopy }, ws.issues.map { it.first })
        }

        for (preserveSymbolicLinks in listOf(true, false)) {
            test("a source that is a link is copied, preserving links: $preserveSymbolicLinks") { directory ->
                val ws = CopyEngineWorkspace(directory)
                ws.source.resolve("folder").createDirectories().resolve("a.txt").writeText(NEW)
                val link = Files.createSymbolicLink(directory.resolve("link"), ws.source.toAbsolutePath())
                val counts = mutableListOf<Pair<Long, Long>>()

                ws.engine.copy(
                    link.toString(), ws.dest.toString(), emptyList(), ws.run, {},
                    { files, folders -> counts += files to folders }, {}, preserveSymbolicLinks,
                )

                assertFalse(Files.isSymbolicLink(ws.dest))
                assertEquals(NEW, ws.dest.resolve("folder").resolve("a.txt").readText())
                assertEquals(listOf(1L to 1L), counts)
            }
        }

        test("orphans are deleted when the destination is a link") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("keep.txt").writeText(NEW)
            val orphan = ws.dest.resolve("folder").createDirectories().resolve("orphan.txt").also { it.writeText(NEW) }
            val link = Files.createSymbolicLink(directory.resolve("link"), ws.dest.toAbsolutePath())

            ws.engine.deleteOrphans(ws.source.toString(), link.toString(), emptyList(), ws.run) {}

            assertFalse(orphan.exists())
            assertFalse(orphan.parent.exists())
            assertTrue(Files.isSymbolicLink(link))
        }

        test("a file older than 1970 is copied with its time, and the run goes on") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val old = FileTime.from(Instant.EPOCH.minus(Duration.ofDays(1)))
            ws.source.resolve("old.txt").also { it.writeText(NEW) }.setLastModifiedTime(old)
            ws.source.resolve("other.txt").writeText(NEW)

            ws.copy()

            assertEquals(old, ws.dest.resolve("old.txt").getLastModifiedTime())
            assertTrue(ws.dest.resolve("other.txt").exists())
        }

        test("the time of an identical file older than 1970 is taken over") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val old = FileTime.from(Instant.EPOCH.minus(Duration.ofDays(1)))
            ws.source.resolve("old.txt").also { it.writeText(NEW) }.setLastModifiedTime(old)
            ws.dest.resolve("old.txt").writeText(NEW)

            ws.copy()

            assertEquals(old, ws.dest.resolve("old.txt").getLastModifiedTime())
            assertEquals(emptyList(), ws.issues)
        }

        test("a source file and its copy that both cannot be read are reported") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val source = ws.source.resolve("a.txt").also { it.writeText("new") }.toFile()
            val copy = ws.dest.resolve("a.txt").also { it.writeText("old") }.toFile()
            copy.setLastModified(source.lastModified() - 60_000)
            assertTrue(source.setReadable(false) && copy.setReadable(false))

            try {
                ws.copy()
            } finally {
                source.setReadable(true)
                copy.setReadable(true)
            }

            assertEquals(listOf(CopySessionReason.CouldNotCopy), ws.issues.map { it.first })
            assertEquals("old", copy.readText())
        }

        test("folders that cannot be read are reported") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("a.txt").writeText(NEW)
            val folders = listOf(ws.source, ws.dest).map { it.resolve("closed").createDirectories().toFile() }
            folders.forEach { assertTrue(it.setReadable(false)) }

            try {
                ws.copy()
                ws.deleteOrphans()
            } finally {
                folders.forEach { it.setReadable(true) }
            }

            assertEquals(
                listOf(CopySessionReason.CouldNotCopy, CopySessionReason.CouldNotDelete),
                ws.issues.map { it.first },
            )
            ws.issues.zip(folders).forEach { (issue, folder) ->
                assertTrue(issue.second.contains(folder.absolutePath))
            }
        }

        test("files directly in the root of a drive keep their whole names") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val file = ws.source.resolve("a.txt").also { it.writeText(NEW) }.toFile().absoluteFile
            ws.engine.fileStoreFactory = { run ->
                object : FileStore(run) {
                    override fun fill(root: File?, ignores: List<String>?): MutableList<File> = mutableListOf(file)
                }
            }

            ws.engine.copy(
                file.toPath().root.toString(), ws.dest.toString(), emptyList(), ws.run, {}, { _, _ -> }, {}, false,
            )

            val relative = file.toPath().root.relativize(file.toPath())
            assertEquals(NEW, ws.dest.resolve(relative.toString()).readText())
        }

        test("empty folders inside an ignored directory of the backup are kept") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("keep.txt").writeText(NEW)
            val ignored = ws.dest.resolve("ignored")
            val empty = ignored.resolve("empty").createDirectories()

            ws.deleteOrphans(ignores = listOf(ignored.toFile().absolutePath))

            assertTrue(empty.exists())
        }

        test("a full folder in the place of a preserved link is kept and reported") { directory ->
            val ws = CopyEngineWorkspace(directory)
            Files.createSymbolicLink(ws.source.resolve("linked"), directory.toAbsolutePath())
            val file = ws.dest.resolve("linked").createDirectories().resolve("a.txt").also { it.writeText(PRECIOUS) }

            ws.copy()

            assertEquals(PRECIOUS, file.readText())
            assertEquals(listOf(CopySessionReason.CouldNotCopy), ws.issues.map { it.first })
        }

        test("a file and a folder that changed places are kept and reported") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("was-folder").writeText(NEW)
            ws.source.resolve("was-file").createDirectories().resolve("a.txt").writeText(NEW)
            ws.dest.resolve("was-folder").createDirectories()
            ws.dest.resolve("was-file").writeText(PRECIOUS)

            ws.copy()

            assertTrue(Files.isDirectory(ws.dest.resolve("was-folder")))
            assertEquals(PRECIOUS, ws.dest.resolve("was-file").readText())
            assertEquals(List(2) { CopySessionReason.CouldNotCopy }, ws.issues.map { it.first })
        }

        test("mustBeCopied skips when size and modification time match") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val sourceFile = ws.source.resolve("same.bin").also { it.writeBytes(byteArrayOf(1, 2, 3, 4, 5)) }
            val destFile = ws.dest.resolve("same.bin").also { it.writeBytes(byteArrayOf(9, 8, 7, 6, 5)) }
            val mtime = sourceFile.toFile().lastModified()
            destFile.toFile().setLastModified(mtime)
            val checksumBefore = md5Hex(destFile)

            ws.copy()

            assertEquals(checksumBefore, md5Hex(destFile))
            assertEquals(mtime, destFile.toFile().lastModified())
        }

        test("mustBeCopied recopies when sizes differ") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("sized.bin").writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6))
            ws.dest.resolve("sized.bin").writeBytes(byteArrayOf(1, 2))

            ws.copy()

            assertContentEquals(byteArrayOf(1, 2, 3, 4, 5, 6), ws.dest.resolve("sized.bin").readBytes())
        }

        test("mustBeCopied skips content rewrite when MD5 matches despite different mtime") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val content = ByteArray(TestIoSizes.fitsComfortably).also { SecureRandom().nextBytes(it) }
            val sourceFile = ws.source.resolve("hash.bin").also { it.writeBytes(content) }
            val destFile = ws.dest.resolve("hash.bin").also { it.writeBytes(content) }
            destFile.toFile().setLastModified(sourceFile.toFile().lastModified() - 60_000)
            val checksumBefore = md5Hex(destFile)

            ws.copy()

            assertEquals(checksumBefore, md5Hex(destFile))
            assertEquals(sourceFile.toFile().lastModified(), destFile.toFile().lastModified())
        }

        test("mustBeCopied recopies when MD5 differs with same size and different mtime") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val sourceContent = ByteArray(TestIoSizes.fitsModerately) { 1 }
            val destContent = ByteArray(TestIoSizes.fitsModerately) { 2 }
            val sourceFile = ws.source.resolve("diff.bin").also { it.writeBytes(sourceContent) }
            val destFile = ws.dest.resolve("diff.bin").also { it.writeBytes(destContent) }
            destFile.toFile().setLastModified(sourceFile.toFile().lastModified() - 60_000)

            ws.copy()

            assertContentEquals(sourceContent, destFile.readBytes())
        }

        test("engine recopies from the MD5 buffer when the source fits in memory") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val sourceContent = ByteArray(TestIoSizes.fitsEasily).also { SecureRandom().nextBytes(it) }
            val destContent = ByteArray(sourceContent.size) { 0 }
            val sourceFile = ws.source.resolve("buffered.bin").also { it.writeBytes(sourceContent) }
            val destFile = ws.dest.resolve("buffered.bin").also { it.writeBytes(destContent) }
            destFile.toFile().setLastModified(sourceFile.toFile().lastModified() - 60_000)
            assertTrue(sourceContent.size <= TestIoSizes.buffer)

            ws.copy()

            assertContentEquals(sourceContent, destFile.readBytes())
            assertEquals(sourceFile.toFile().lastModified(), destFile.toFile().lastModified())
        }

        test("mustBeCopied streams a recopy when MD5 differs and source exceeds the I/O buffer") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val size = TestIoSizes.justOver
            val sourceContent = ByteArray(size).also { SecureRandom().nextBytes(it) }
            val destContent = ByteArray(size).also { SecureRandom().nextBytes(it) }
            val sourceFile = ws.source.resolve("stream-diff.bin").also { it.writeBytes(sourceContent) }
            val destFile = ws.dest.resolve("stream-diff.bin").also { it.writeBytes(destContent) }
            destFile.toFile().setLastModified(sourceFile.toFile().lastModified() - 60_000)

            ws.copy()

            assertContentEquals(sourceContent, destFile.readBytes())
            assertEquals(sourceFile.toFile().lastModified(), destFile.toFile().lastModified())
        }

        test("mustBeCopied skips rewrite when MD5 matches for a source larger than the I/O buffer") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val size = TestIoSizes.justOver
            val content = ByteArray(size).also { SecureRandom().nextBytes(it) }
            val sourceFile = ws.source.resolve("stream-same.bin").also { it.writeBytes(content) }
            val destFile = ws.dest.resolve("stream-same.bin").also { it.writeBytes(content) }
            destFile.toFile().setLastModified(sourceFile.toFile().lastModified() - 60_000)
            val checksumBefore = md5Hex(destFile)

            ws.copy()

            assertEquals(checksumBefore, md5Hex(destFile))
            assertEquals(sourceFile.toFile().lastModified(), destFile.toFile().lastModified())
        }

        test("copy waits while paused and completes after resume") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("a.bin").writeBytes(byteArrayOf(1))
            ws.source.resolve("b.bin").writeBytes(byteArrayOf(2))

            ws.run.pause()
            val done = CountDownLatch(1)
            val worker = thread(name = "copy-pause-test", isDaemon = true) {
                try {
                    ws.copy()
                } finally {
                    done.countDown()
                }
            }

            try {
                assertTrue(awaitThreadState(worker, Thread.State.WAITING))
                assertFalse(ws.dest.resolve("a.bin").exists())
                assertFalse(ws.dest.resolve("b.bin").exists())

                ws.run.resume()
                assertTrue(done.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
                assertTrue(ws.dest.resolve("a.bin").isRegularFile())
                assertTrue(ws.dest.resolve("b.bin").isRegularFile())
            } finally {
                ws.run.resume()
            }
        }

        test("cancel while paused stops copying") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.source.resolve("a.bin").writeBytes(byteArrayOf(1))
            ws.source.resolve("b.bin").writeBytes(byteArrayOf(2))

            ws.run.pause()
            val done = CountDownLatch(1)
            val worker = thread(name = "copy-cancel-test", isDaemon = true) {
                try {
                    ws.copy()
                } finally {
                    done.countDown()
                }
            }

            try {
                assertTrue(awaitThreadState(worker, Thread.State.WAITING))
                ws.run.cancel()
                assertTrue(done.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
                assertFalse(ws.dest.resolve("a.bin").exists())
                assertFalse(ws.dest.resolve("b.bin").exists())
            } finally {
                ws.run.resume()
            }
        }

        test("copy still finishes when file scan returns null") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.installNullFillStore()
            val progress = mutableListOf<Int>()
            var fileCount: Long? = null
            var subfolderCount: Long? = null

            ws.copy(
                onProgress = progress::add,
                onCounts = { files, folders ->
                    fileCount = files
                    subfolderCount = folders
                },
            )

            assertEquals(0L, fileCount)
            assertEquals(0L, subfolderCount)
            assertEquals(listOf(100), progress)
        }

        test("onCopyDecision reports copied and skipped files") { directory ->
            val ws = CopyEngineWorkspace(directory)
            val sourceFile = ws.source.resolve("same.bin").also { it.writeBytes(byteArrayOf(1, 2, 3, 4, 5)) }
            val destFile = ws.dest.resolve("same.bin").also { it.writeBytes(byteArrayOf(9, 8, 7, 6, 5)) }
            destFile.toFile().setLastModified(sourceFile.toFile().lastModified())
            ws.source.resolve("new.bin").writeBytes(byteArrayOf(7, 8, 9))

            val decisions = mutableListOf<Boolean>()
            ws.copy(
                onCopyDecision = decisions::add,
            )

            assertEquals(1, decisions.count { it })
            assertEquals(1, decisions.count { !it })
        }

        test("deleteOrphans still finishes when file scan returns null") { directory ->
            val ws = CopyEngineWorkspace(directory)
            ws.installNullFillStore()
            val progress = mutableListOf<Int>()

            ws.deleteOrphans(
                onProgress = progress::add,
            )

            assertEquals(listOf(100), progress)
        }
    }
}

private fun md5Hex(path: Path): String {
    val digest = MessageDigest.getInstance("MD5")
    digest.update(path.readBytes())
    return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
}

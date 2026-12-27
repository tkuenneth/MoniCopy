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
package com.thomaskuenneth.monicopy

import de.infix.testBalloon.framework.core.testSuite
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

val DirectoryValidationTests by testSuite {
    temporaryDirectoryFixture().asParameterForEach {
        val missingDirectoryCases = listOf(
            MissingDirectoryCase("source", hasSource = false, hasDest = true),
            MissingDirectoryCase("destination", hasSource = true, hasDest = false),
            MissingDirectoryCase("source and destination", hasSource = false, hasDest = false),
        )
        for ((missing, hasSource, hasDest) in missingDirectoryCases) {
            test("missing $missing cannot proceed and reports no issue") { directory ->
                val source = directory.createSubdirectory("source")
                val dest = directory.createSubdirectory("dest")
                assertTrue(validateDirectories(source, dest).canProceed)

                val result = validateDirectories(source.takeIf { hasSource }, dest.takeIf { hasDest })

                assertNull(result.issue)
                assertFalse(result.canProceed)
            }
        }

        test("dest nested under source is reported as Overlap") { directory ->
            val source = directory.toFile()
            val dest = directory.resolve("nested-dest").also { it.createDirectories() }.toFile()

            val result = validateDirectories(source.absolutePath, dest.absolutePath)

            assertEquals(DirectoryValidationIssue.Overlap, result.issue)
            assertFalse(result.canProceed)
        }

        test("source nested under dest is reported as Overlap") { directory ->
            val source = directory.createSubdirectory("nested-source")
            val dest = directory.toFile().absolutePath

            val result = validateDirectories(source, dest)

            assertEquals(DirectoryValidationIssue.Overlap, result.issue)
            assertFalse(result.canProceed)
        }

        test("the same directory as source and dest is reported as Overlap") { directory ->
            val source = directory.createSubdirectory("same")

            assertEquals(DirectoryValidationIssue.Overlap, validateDirectories(source, source).issue)
        }

        test("a symbolic link to a directory inside dest is reported as Overlap") { directory ->
            val dest = directory.createSubdirectory("dest")
            val nested = directory.resolve("dest").createSubdirectory("nested")
            val link = Files.createSymbolicLink(directory.resolve("link"), Path.of(nested))

            assertEquals(DirectoryValidationIssue.Overlap, validateDirectories(link.toString(), dest).issue)
        }

        test("directories whose names only start alike can proceed") { directory ->
            val source = directory.createSubdirectory("Music")
            val dest = directory.createSubdirectory("Music 2")

            assertTrue(validateDirectories(source, dest).canProceed)
            assertTrue(validateDirectories(dest, source).canProceed)
        }

        test("a file as source is reported as CannotRead") { directory ->
            val source = Files.createFile(directory.resolve("file.txt")).toString()
            val dest = directory.createSubdirectory("dest")

            assertEquals(DirectoryValidationIssue.CannotRead, validateDirectories(source, dest).issue)
        }

        test("a file as destination is reported as CannotWrite") { directory ->
            val source = directory.createSubdirectory("source")
            val dest = Files.createFile(directory.resolve("file.txt")).toString()

            assertEquals(DirectoryValidationIssue.CannotWrite, validateDirectories(source, dest).issue)
        }

        test("a source that vanishes while the directories are compared is reported as CannotRead") { directory ->
            val vanished = directory.resolve("vanished").toFile()
            val dest = directory.resolve("dest").createDirectories().toFile()

            assertEquals(DirectoryValidationIssue.CannotRead, findOverlap(vanished, dest))
        }

        test("a destination that vanishes while the directories are compared is reported as CannotWrite") { directory ->
            val source = directory.resolve("source").createDirectories().toFile()
            val vanished = directory.resolve("vanished").toFile()

            assertEquals(DirectoryValidationIssue.CannotWrite, findOverlap(source, vanished))
        }

        test("unreadable source is reported as CannotRead") { directory ->
            val missingSource = directory.resolve("missing-source").toFile().absolutePath
            val dest = directory.createSubdirectory("dest")

            val result = validateDirectories(missingSource, dest)

            assertEquals(DirectoryValidationIssue.CannotRead, result.issue)
            assertFalse(result.canProceed)
        }

        test("unwritable destination is reported as CannotWrite") { directory ->
            val source = directory.createSubdirectory("source")
            val missingDest = directory.resolve("missing-dest").toFile().absolutePath

            val result = validateDirectories(source, missingDest)

            assertEquals(DirectoryValidationIssue.CannotWrite, result.issue)
            assertFalse(result.canProceed)
        }

        test("readable source and writable destination can proceed") { directory ->
            val source = directory.createSubdirectory("source")
            val dest = directory.createSubdirectory("dest")

            val result = validateDirectories(source, dest)

            assertNull(result.issue)
            assertTrue(result.canProceed)
        }

        test("prepareDestination creates a missing destination") { directory ->
            val dest = directory.resolve("to-create-dest")
            assertFalse(dest.exists())

            prepareDestination(dest.toString())

            assertTrue(dest.isDirectory())
        }
    }
}

private data class MissingDirectoryCase(
    val missing: String,
    val hasSource: Boolean,
    val hasDest: Boolean,
)

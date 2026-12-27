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

import com.thomaskuenneth.monicopy.InMemoryPreferences
import com.thomaskuenneth.monicopy.createSubdirectory
import com.thomaskuenneth.monicopy.temporaryDirectoryFixture
import de.infix.testBalloon.framework.core.testSuite
import java.util.prefs.Preferences
import kotlin.test.assertEquals
import kotlin.test.assertNull

val DefaultCopyRepositoryTests by testSuite {
    test("without stored settings the defaults are used") {
        assertEquals(
            CopyPreferences(histories = DirectoryRole.entries.associateWith { emptyList() }),
            DefaultCopyRepository(InMemoryPreferences()).load(),
        )
    }

    temporaryDirectoryFixture().asParameterForEach {
        test("settings of earlier versions are read") { directory ->
            val first = directory.createSubdirectory("first")
            val second = directory.createSubdirectory("second")
            val prefs = InMemoryPreferences().apply {
                put("fileFrom", first)
                put("fileTo", second)
                put("ignores", "$first\n$second")
                putBoolean("deleteOrphanedFiles", true)
                putBoolean("preserveSymbolicLinks", false)
                put("fileFromHistory", first)
                put("fileToHistory", second)
            }

            assertEquals(
                CopyPreferences(
                    sourceDir = first,
                    destDir = second,
                    ignores = listOf(first, second),
                    deleteOrphans = true,
                    preserveSymbolicLinks = false,
                    histories = mapOf(
                        DirectoryRole.Source to listOf(first),
                        DirectoryRole.Destination to listOf(second),
                    ),
                ),
                DefaultCopyRepository(prefs).load(),
            )
        }

        test("saved settings are there at the next start") { directory ->
            val first = directory.createSubdirectory("first")
            val second = directory.createSubdirectory("second")
            val saved = CopyPreferences(
                sourceDir = first,
                destDir = second,
                ignores = listOf(first, second),
                deleteOrphans = true,
                preserveSymbolicLinks = false,
                histories = mapOf(
                    DirectoryRole.Source to listOf(second, first),
                    DirectoryRole.Destination to listOf(second),
                ),
            )
            val prefs = InMemoryPreferences()
            DefaultCopyRepository(prefs).apply {
                saveSourceDir(saved.sourceDir)
                saveDestDir(saved.destDir)
                saveIgnores(saved.ignores)
                saveDeleteOrphans(saved.deleteOrphans)
                savePreserveSymbolicLinks(saved.preserveSymbolicLinks)
                saved.histories.forEach(::saveHistory)
            }

            assertEquals(saved, DefaultCopyRepository(prefs).load())
        }

        test("directories that no longer exist are left out of the recent ones") { directory ->
            val existing = directory.createSubdirectory("existing")
            val gone = directory.resolve("gone").toString()
            val repository = DefaultCopyRepository(InMemoryPreferences())
            repository.saveHistory(DirectoryRole.Source, listOf(existing, gone))

            assertEquals(listOf(existing), repository.load().histories[DirectoryRole.Source])
        }

        test("an ignored directory stays ignored while its drive is not connected") { directory ->
            val gone = directory.resolve("gone").toString()
            val repository = DefaultCopyRepository(InMemoryPreferences())
            repository.saveIgnores(listOf(gone))

            assertEquals(listOf(gone), repository.load().ignores)
        }

        test("a cleared directory stays cleared") { directory ->
            val repository = DefaultCopyRepository(InMemoryPreferences())
            repository.saveSourceDir(directory.toString())
            repository.saveDestDir(directory.toString())
            repository.saveSourceDir(null)
            repository.saveDestDir(null)

            assertNull(repository.load().sourceDir)
            assertNull(repository.load().destDir)
        }
    }

    test("more ignored directories than fit into one stored value are kept") {
        val repository = DefaultCopyRepository(InMemoryPreferences())

        repository.saveIgnores(LONGER_THAN_ONE_VALUE)

        assertEquals(LONGER_THAN_ONE_VALUE, repository.load().ignores)
    }

    test("removed ignored directories do not come back from a longer list saved before") {
        val repository = DefaultCopyRepository(InMemoryPreferences())
        repository.saveIgnores(LONGER_THAN_ONE_VALUE)

        repository.saveIgnores(LONGER_THAN_ONE_VALUE.take(1))
        assertEquals(LONGER_THAN_ONE_VALUE.take(1), repository.load().ignores)

        repository.saveIgnores(emptyList())
        assertEquals(emptyList(), repository.load().ignores)
    }
}

private val LONGER_THAN_ONE_VALUE = List(Preferences.MAX_VALUE_LENGTH / 10) { "/ignored/directory $it" }

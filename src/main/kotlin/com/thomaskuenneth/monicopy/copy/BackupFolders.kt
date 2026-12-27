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

import java.io.File
import java.nio.file.Files

internal class BackupFolders(root: File) {
    private val realFolders = hashSetOf(root)

    fun prepareFor(entry: File) {
        entry.parentFile?.let(::replaceLinks)
    }

    private fun replaceLinks(folder: File) {
        if (folder in realFolders) return
        prepareFor(folder)
        deleteIfLink(folder)
        realFolders += folder
    }
}

internal fun deleteIfLink(entry: File) {
    if (Files.isSymbolicLink(entry.toPath())) Files.delete(entry.toPath())
}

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

import java.io.File
import java.io.IOException
import java.nio.file.Files

enum class DirectoryValidationIssue {
    CannotRead, CannotWrite, Overlap,
}

data class DirectoryValidationResult(
    val issue: DirectoryValidationIssue? = null,
    val canProceed: Boolean = issue == null,
)

fun validateDirectories(sourcePath: String?, destPath: String?): DirectoryValidationResult {
    if (sourcePath == null || destPath == null) {
        return DirectoryValidationResult(canProceed = false)
    }
    val from = File(sourcePath)
    val to = File(destPath)
    val issue = when {
        !from.isDirectory || !from.canRead() -> DirectoryValidationIssue.CannotRead
        !to.isDirectory || !to.canWrite() -> DirectoryValidationIssue.CannotWrite
        else -> findOverlap(from, to)
    }
    return DirectoryValidationResult(issue)
}

internal fun findOverlap(from: File, to: File): DirectoryValidationIssue? = try {
    DirectoryValidationIssue.Overlap.takeIf { from.isSameOrInside(to) || to.isSameOrInside(from) }
} catch (_: IOException) {
    if (from.isDirectory) DirectoryValidationIssue.CannotWrite else DirectoryValidationIssue.CannotRead
}

fun prepareDestination(destPath: String) {
    File(destPath).mkdirs()
}

private fun File.isSameOrInside(other: File): Boolean =
    generateSequence(canonicalFile) { it.parentFile }.any { Files.isSameFile(it.toPath(), other.toPath()) }

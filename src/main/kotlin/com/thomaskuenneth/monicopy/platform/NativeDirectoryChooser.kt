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
package com.thomaskuenneth.monicopy.platform

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitDialogException
import io.github.vinceglb.filekit.dialogs.FileKitDialogParent
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.openDirectoryPicker
import io.github.vinceglb.filekit.path
import java.awt.KeyboardFocusManager
import java.io.File
import java.util.logging.Level
import java.util.logging.Logger
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.koin.core.annotation.Single

@Single
class NativeDirectoryChooser : DirectoryChooser {
    override suspend fun chooseDirectory(title: StringResource, initialPath: String?): String? = try {
        val window = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow
        FileKit.openDirectoryPicker(
            directory = initialPath?.takeIf { File(it).isDirectory }?.let { PlatformFile(it) },
            dialogSettings = FileKitDialogSettings(title = getString(title), parent = window?.let(FileKitDialogParent::awt)),
        )?.path
    } catch (e: FileKitDialogException) {
        LOGGER.log(Level.SEVERE, "chooseDirectory()", e)
        null
    }

    private companion object {
        val LOGGER: Logger = Logger.getLogger(NativeDirectoryChooser::class.java.name)
    }
}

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
import java.io.File
import java.nio.file.Path
import kotlin.io.path.readBytes
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

val ArtworkTests by testSuite {
    temporaryDirectoryFixture().asParameterForEach {
        test("the icon script draws the committed SVG files byte for byte") { directory ->
            runIconScript(directory, "--drawing-only")

            assertWritesCommittedFiles(directory, "artwork/app_icon.svg", ".idea/icon.svg")
        }

        if (File(INKSCAPE).exists()) {
            test("the icon script makes the committed icons from the drawing byte for byte") { directory ->
                runIconScript(directory)

                assertWritesCommittedFiles(
                    directory,
                    "src/main/composeResources/drawable/app_icon.png",
                    "artwork/MoniCopy.icns",
                    "artwork/MoniCopy.ico",
                    "src/main/composeResources/drawable/artwork_no_background.png",
                )
            }
        }
    }
}

private const val INKSCAPE = "/Applications/Inkscape.app"
private const val TOOL_DIRECTORIES = "/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin"

private fun runIconScript(directory: Path, vararg options: String) {
    val python = ProcessBuilder("python3", "-I", "artwork/render_app_icon.py", directory.toString(), *options)
        .redirectErrorStream(true)
        .apply { environment()["PATH"] = TOOL_DIRECTORIES }
        .start()
    val output = python.inputStream.bufferedReader().readText()
    assertEquals(0, python.waitFor(), output)
}

private fun assertWritesCommittedFiles(directory: Path, vararg names: String) {
    for (name in names) {
        assertContentEquals(File(name).readBytes(), directory.resolve(name).readBytes(), name)
    }
}

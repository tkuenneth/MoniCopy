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

import com.mikepenz.aboutlibraries.Libs
import com.mikepenz.aboutlibraries.util.withJson
import de.infix.testBalloon.framework.core.testSuite
import java.io.File
import kotlin.test.assertEquals

val ShippedLicenseTests by testSuite {
    val page = Libs.Builder()
        .withJson(File("src/main/composeResources/files/aboutlibraries.json").readText())
        .build()

    test("the licences page lists the ThreeTen backport code inside the Kotlin libraries with its own licence text") {
        val backport = page.libraries.filter { it.uniqueId == "org.threeten:threetenbp" }

        assertEquals(
            listOf(File("third_party/threetenbp/threetenbp_license.txt").readText()),
            backport.flatMap { it.licenses }.map { it.licenseContent },
        )
    }

    test("no licence text on the page has a blank where the copyright holder belongs") {
        val blank = Regex("<year>|<owner>|<copyright holders?>|<<var", RegexOption.IGNORE_CASE)

        val withBlanks = page.libraries.filter { library ->
            library.licenses.any { blank.containsMatchIn(it.licenseContent.orEmpty()) }
        }

        assertEquals(emptyList(), withBlanks.map { it.uniqueId })
    }
}

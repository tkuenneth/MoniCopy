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
package com.thomaskuenneth.monicopy.app

import com.thomaskuenneth.monicopy.InMemoryPreferences
import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertEquals

val DefaultWindowRepositoryTests by testSuite {
    test("a saved window is there at the next start, and unset values are cleared") {
        val prefs = InMemoryPreferences()
        assertEquals(WindowPreferences(), DefaultWindowRepository(prefs).load())
        val saved = WindowPreferences(
            x = 1f,
            y = 2f,
            width = 3f,
            height = 4f,
            placement = "Floating",
            isMinimized = true,
        )

        DefaultWindowRepository(prefs).save(saved)
        assertEquals(saved, DefaultWindowRepository(prefs).load())

        DefaultWindowRepository(prefs).save(WindowPreferences())
        assertEquals(WindowPreferences(), DefaultWindowRepository(prefs).load())
    }
}

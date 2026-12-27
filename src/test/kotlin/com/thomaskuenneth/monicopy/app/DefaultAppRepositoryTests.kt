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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

val DefaultAppRepositoryTests by testSuite {
    test("without stored settings the defaults are used") {
        val repository = DefaultAppRepository(InMemoryPreferences())

        assertEquals(ColorSchemeMode.System, repository.getColorSchemeMode())
        assertFalse(repository.getShowExtendedAboutDialog())
    }

    test("settings of earlier versions are read") {
        val prefs = InMemoryPreferences().apply {
            put("colorSchemeMode", "Dark")
            putBoolean("showExtendedAboutDialog", true)
        }

        val repository = DefaultAppRepository(prefs)

        assertEquals(ColorSchemeMode.Dark, repository.getColorSchemeMode())
        assertTrue(repository.getShowExtendedAboutDialog())
    }

    test("an unknown colour scheme falls back to System") {
        val prefs = InMemoryPreferences().apply { put("colorSchemeMode", "not-a-real-scheme") }

        assertEquals(ColorSchemeMode.System, DefaultAppRepository(prefs).getColorSchemeMode())
    }

    test("saved settings are there at the next start") {
        val prefs = InMemoryPreferences()
        DefaultAppRepository(prefs).apply {
            setColorSchemeMode(ColorSchemeMode.Light)
            setShowExtendedAboutDialog(true)
        }

        val repository = DefaultAppRepository(prefs)

        assertEquals(ColorSchemeMode.Light, repository.getColorSchemeMode())
        assertTrue(repository.getShowExtendedAboutDialog())
    }
}

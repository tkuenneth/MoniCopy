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
package com.thomaskuenneth.monicopy.ui

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import com.thomaskuenneth.monicopy.InMemoryPreferences
import com.thomaskuenneth.monicopy.app.AppViewModel
import com.thomaskuenneth.monicopy.app.ColorSchemeMode
import com.thomaskuenneth.monicopy.app.DefaultAppRepository
import com.thomaskuenneth.monicopy.app.FixedPlatformInfo
import com.thomaskuenneth.monicopy.generated.resources.Res
import com.thomaskuenneth.monicopy.generated.resources.about_copyright
import com.thomaskuenneth.monicopy.generated.resources.dark
import com.thomaskuenneth.monicopy.generated.resources.preserve_symbolic_links
import com.thomaskuenneth.monicopy.generated.resources.show_extended_about_dialog
import com.thomaskuenneth.monicopy.generated.resources.system
import de.infix.testBalloon.framework.core.TestCompartment
import de.infix.testBalloon.framework.core.testSuite
import java.util.prefs.Preferences
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.compose.resources.getString

@OptIn(ExperimentalTestApi::class)
val AppBottomSheetsTests by testSuite(compartment = { TestCompartment.RealTime }) {
    test("settings that are clicked are stored") {
        val system = getString(Res.string.system)
        val dark = getString(Res.string.dark)
        val extendedAbout = getString(Res.string.show_extended_about_dialog)
        val preserveLinks = getString(Res.string.preserve_symbolic_links)
        val preferences = InMemoryPreferences()
        val linkChanges = mutableListOf<Boolean>()

        runComposeUiTest {
            showSheets(preferences, linkChanges::add) { showSettingsSheet(true) }
            onNodeWithText(system).assertIsSelected()

            onNodeWithText(dark).performClick()
            onNodeWithText(extendedAbout).performClick()
            onNodeWithText(preserveLinks).performClick()

            onNodeWithText(dark).assertIsSelected()
            val stored = DefaultAppRepository(preferences)
            assertEquals(ColorSchemeMode.Dark, stored.getColorSchemeMode())
            assertTrue(stored.getShowExtendedAboutDialog())
            assertEquals(listOf(true), linkChanges)
        }
    }

    test("About shows the version and the copyright") {
        val copyright = getString(Res.string.about_copyright)
        val platformInfo = FixedPlatformInfo()

        runComposeUiTest {
            showSheets { showAboutSheet(true) }

            onNodeWithText("${platformInfo.appVersion} (${platformInfo.appBuildVersion})").assertIsDisplayed()
            onNodeWithText(copyright).assertIsDisplayed()
        }
    }

    test("the open source licenses list the libraries of the app") {
        runComposeUiTest {
            showSheets { showOpenSourceLicenses(true) }

            waitUntilAtLeastOneExists(hasText(FIRST_LIBRARY), TIMEOUT_MILLIS)
        }
    }
}

private const val TIMEOUT_MILLIS = 5_000L
private const val FIRST_LIBRARY = "AboutLibraries Compose Material 3 Library"

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.showSheets(
    preferences: Preferences = InMemoryPreferences(),
    onPreserveSymbolicLinksChanged: (Boolean) -> Unit = {},
    open: AppViewModel.() -> Unit,
) {
    val viewModel = AppViewModel(DefaultAppRepository(preferences), FixedPlatformInfo())
    setContent {
        val uiState by viewModel.uiState.collectAsState()
        AppBottomSheets(
            appViewModel = viewModel,
            appUiState = uiState,
            preserveSymbolicLinks = false,
            onPreserveSymbolicLinksChanged = onPreserveSymbolicLinksChanged,
        )
    }
    viewModel.open()
}

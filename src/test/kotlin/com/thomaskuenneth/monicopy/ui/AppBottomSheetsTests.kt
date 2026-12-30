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
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.unit.height
import com.thomaskuenneth.monicopy.InMemoryPreferences
import com.thomaskuenneth.monicopy.app.AppViewModel
import com.thomaskuenneth.monicopy.app.ColorSchemeMode
import com.thomaskuenneth.monicopy.app.DefaultAppRepository
import com.thomaskuenneth.monicopy.app.FixedPlatformInfo
import com.thomaskuenneth.monicopy.generated.resources.Res
import com.thomaskuenneth.monicopy.generated.resources.about_copyright
import com.thomaskuenneth.monicopy.generated.resources.close
import com.thomaskuenneth.monicopy.generated.resources.dark
import com.thomaskuenneth.monicopy.generated.resources.preserve_symbolic_links
import com.thomaskuenneth.monicopy.generated.resources.show_extended_about_dialog
import com.thomaskuenneth.monicopy.generated.resources.system
import com.thomaskuenneth.monicopy.generated.resources.title
import com.thomaskuenneth.monicopy.generated.resources.whats_new
import de.infix.testBalloon.framework.core.TestCompartment
import de.infix.testBalloon.framework.core.testSuite
import java.io.File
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
            onNodeWithText(system).assertIsOn().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))

            onNodeWithText(dark).performClick()
            onNodeWithText(extendedAbout).performClick()
            onNodeWithText(preserveLinks).performClick()

            onNodeWithText(dark).assertIsOn()
            onNodeWithText(extendedAbout).assertIsOn()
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

    test("clicking a library opens its license, and Close returns to the list") {
        val close = getString(Res.string.close)

        runComposeUiTest {
            showSheets { showOpenSourceLicenses(true) }
            waitUntilAtLeastOneExists(hasText(FIRST_LIBRARY), TIMEOUT_MILLIS)

            onNodeWithText(FIRST_LIBRARY).performClick()
            onNodeWithText(close).performClick()

            onNodeWithText(close).assertDoesNotExist()
            onNodeWithText(FIRST_LIBRARY).assertIsDisplayed()
        }
    }

    test("after an update the release notes open by themselves and dismissing them remembers the version") {
        val heading = releaseNotesHeading()
        val preferences = InMemoryPreferences()

        runComposeUiTest {
            showSheets(preferences, platformInfo = FixedPlatformInfo(appBuildVersion = NEW_VERSION.toString()))
            onNodeWithText(heading).assertIsDisplayed()
            releaseNotes().forEach { note ->
                waitUntilAtLeastOneExists(hasText(note), TIMEOUT_MILLIS)
                onNodeWithText(note).performScrollTo().assertIsDisplayed()
            }

            onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)).performSemanticsAction(SemanticsActions.Dismiss)

            waitUntilDoesNotExist(hasText(heading), TIMEOUT_MILLIS)
            assertEquals(NEW_VERSION, DefaultAppRepository(preferences).getWhatsNewLastShownInVersion())
        }
    }

    test("in a small window the last release note can be scrolled into view") {
        val last = releaseNotes().last()

        runDesktopComposeUiTest(SMALL_WINDOW_WIDTH, HEADING_ONLY_WINDOW_HEIGHT) {
            showSheets { showWhatsNew() }
            waitUntilAtLeastOneExists(hasText(last), TIMEOUT_MILLIS)
            onNodeWithText(last).assertIsNotDisplayed()

            onNodeWithText(last).performScrollTo().assertIsDisplayed()
        }
    }

    test("the heading fades when it scrolls out of the release notes") {
        val heading = releaseNotesHeading()

        runDesktopComposeUiTest(SMALL_WINDOW_WIDTH, SMALL_WINDOW_HEIGHT) {
            showSheets { showWhatsNew() }
            waitUntilAtLeastOneExists(hasText(releaseNotes().last()), TIMEOUT_MILLIS)
            val notes = onNode(hasScrollAction())
            val middleOfTheHeading = with(density) {
                (onNodeWithText(heading).getBoundsInRoot().let { it.top + it.height / 2 } - notes.getBoundsInRoot().top).toPx()
            }

            notes.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, middleOfTheHeading) }
            waitForIdle()

            val picture = notes.captureToImage().toPixelMap()
            val belowTheFade = with(density) { DefaultFadingEdgeHeight.roundToPx() }
            assertTrue(picture.contrastOfRow(0) < BARELY_VISIBLE, "The heading is cut off without a fade")
            assertTrue((0..belowTheFade).any { picture.contrastOfRow(it) > CLEARLY_VISIBLE }, "The heading is not at the edge")
        }
    }
}

private fun PixelMap.contrastOfRow(y: Int): Float {
    val brightness = (0 until width).map { x -> this[x, y].luminance() }
    return brightness.max() - brightness.min()
}

private suspend fun releaseNotesHeading(): String =
    getString(Res.string.whats_new, getString(Res.string.title), FixedPlatformInfo().appVersion)

private fun releaseNotes(): List<String> =
    File("whatsnew.md").readLines().filter { it.isNotBlank() }.map { "• ${it.removePrefix("- ")}" }

private const val NEW_VERSION = 2L
private const val SMALL_WINDOW_WIDTH = 400
private const val SMALL_WINDOW_HEIGHT = 240
private const val HEADING_ONLY_WINDOW_HEIGHT = 140
private const val BARELY_VISIBLE = 0.1f
private const val CLEARLY_VISIBLE = 0.3f
private const val TIMEOUT_MILLIS = 5_000L
private const val FIRST_LIBRARY = "AboutLibraries Compose Material 3 Library"

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.showSheets(
    preferences: Preferences = InMemoryPreferences(),
    onPreserveSymbolicLinksChanged: (Boolean) -> Unit = {},
    platformInfo: FixedPlatformInfo = FixedPlatformInfo(),
    open: AppViewModel.() -> Unit = {},
) {
    val viewModel = AppViewModel(DefaultAppRepository(preferences), platformInfo)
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

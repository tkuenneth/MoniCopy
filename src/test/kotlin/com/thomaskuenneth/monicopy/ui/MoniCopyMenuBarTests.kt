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

import androidx.compose.runtime.remember
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.window.Window
import com.thomaskuenneth.monicopy.NavigationState
import com.thomaskuenneth.monicopy.generated.resources.Res
import com.thomaskuenneth.monicopy.generated.resources.about
import com.thomaskuenneth.monicopy.generated.resources.help
import com.thomaskuenneth.monicopy.generated.resources.open_source_licenses
import com.thomaskuenneth.monicopy.generated.resources.see_whats_new
import com.thomaskuenneth.monicopy.platform.OperatingSystem
import de.infix.testBalloon.framework.core.TestCompartment
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.disable
import de.infix.testBalloon.framework.core.testSuite
import java.awt.GraphicsEnvironment
import javax.swing.JMenu
import javax.swing.SwingUtilities
import kotlin.test.assertEquals
import org.jetbrains.compose.resources.getString

@OptIn(ExperimentalTestApi::class)
val MoniCopyMenuBarTests by testSuite(
    compartment = { TestCompartment.RealTime },
    testConfig = if (GraphicsEnvironment.isHeadless()) TestConfig.disable() else TestConfig,
) {
    for ((operatingSystem, hasAbout) in listOf(OperatingSystem.MacOS to false, OperatingSystem.Windows to true)) {
        test("on $operatingSystem every entry of the Help menu does what it says") {
            val help = getString(Res.string.help)
            val about = getString(Res.string.about)
            val licenses = getString(Res.string.open_source_licenses)
            val whatsNew = getString(Res.string.see_whats_new)
            val expected = listOfNotNull(about.takeIf { hasAbout }, licenses, whatsNew)
            val opened = mutableListOf<String>()
            lateinit var window: ComposeWindow

            runComposeUiTest {
                setContent {
                    Window(onCloseRequest = {}, visible = false) {
                        window = this.window
                        MoniCopyMenuBar(
                            operatingSystem = operatingSystem,
                            navigationState = remember { NavigationState() },
                            exit = {},
                            showAbout = { opened += about },
                            showOpenSourceLicenses = { opened += licenses },
                            showWhatsNew = { opened += whatsNew },
                            showSettings = {},
                        )
                    }
                }
                waitForIdle()

                SwingUtilities.invokeAndWait {
                    val menu = window.menu(help)
                    val entries = (0 until menu.itemCount).map(menu::getItem)
                    assertEquals(expected, entries.map { it.text })
                    entries.forEach { it.doClick() }
                }

                assertEquals(expected, opened)
            }
        }
    }
}

private fun ComposeWindow.menu(text: String): JMenu =
    (0 until jMenuBar.menuCount).map(jMenuBar::getMenu).single { it.text == text }

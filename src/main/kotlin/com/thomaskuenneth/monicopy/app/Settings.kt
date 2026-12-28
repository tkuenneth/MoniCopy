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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.thomaskuenneth.monicopy.generated.resources.*
import com.thomaskuenneth.monicopy.ui.UIConstants.PREFERRED_HORIZONTAL_PADDING
import com.thomaskuenneth.monicopy.ui.UIConstants.PREFERRED_VERTICAL_PADDING
import com.thomaskuenneth.monicopy.ui.UIConstants.SMALL_VERTICAL_PADDING
import org.jetbrains.compose.resources.stringResource

@Composable
fun Settings(
    uiState: AppUiState,
    viewModel: AppViewModel,
    preserveSymbolicLinks: Boolean,
    onPreserveSymbolicLinksChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(
            horizontal = PREFERRED_HORIZONTAL_PADDING,
            vertical = PREFERRED_VERTICAL_PADDING
        ),
        verticalArrangement = Arrangement.spacedBy(PREFERRED_VERTICAL_PADDING),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(Res.string.color_scheme),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            ColorSchemeMode.entries.forEach { mode ->
                ColorSchemeButton(
                    mode = mode,
                    selected = uiState.colorSchemeMode == mode,
                    onClick = { viewModel.setColorSchemeMode(mode) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Column {
            if (uiState.showExtendedAboutDialogCheckbox) {
                SwitchWithLabel(
                    label = stringResource(Res.string.show_extended_about_dialog),
                    checked = uiState.showExtendedAboutDialog,
                    onCheckedChange = viewModel::setShowExtendedAboutDialog,
                )
            }
            SwitchWithLabel(
                label = stringResource(Res.string.preserve_symbolic_links),
                checked = preserveSymbolicLinks,
                onCheckedChange = onPreserveSymbolicLinksChanged,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ColorSchemeButton(
    mode: ColorSchemeMode,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ToggleButton(
        checked = selected,
        onCheckedChange = { onClick() },
        modifier = modifier.semantics { role = Role.RadioButton },
        shapes = when (mode) {
            ColorSchemeMode.System -> ButtonGroupDefaults.connectedLeadingButtonShapes()
            ColorSchemeMode.Light -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            ColorSchemeMode.Dark -> ButtonGroupDefaults.connectedTrailingButtonShapes()
        },
        colors = ToggleButtonDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        ),
    ) {
        Text(
            text = stringResource(
                when (mode) {
                    ColorSchemeMode.System -> Res.string.system
                    ColorSchemeMode.Light -> Res.string.light
                    ColorSchemeMode.Dark -> Res.string.dark
                },
            ),
        )
    }
}

@Composable
private fun SwitchWithLabel(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = PREFERRED_HORIZONTAL_PADDING, vertical = SMALL_VERTICAL_PADDING),
        horizontalArrangement = Arrangement.spacedBy(PREFERRED_HORIZONTAL_PADDING),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}
